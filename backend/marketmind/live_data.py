from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path
from threading import RLock
from time import monotonic
from typing import Any

import pandas as pd
import yfinance as yf

from marketmind.pipeline import (
    ASSET_FILES,
    DATA_DIR,
    PRICE_COLUMNS,
    _read_market_csv,
    load_aligned_prices,
)

YAHOO_TICKERS = {
    "brent": "BZ=F",
    "dxy": "DX-Y.NYB",
    "gilt_etf": "LTGILTBEES.NS",
    "gold": "GC=F",
    "goldbees": "GOLDBEES.NS",
    "india_vix": "^INDIAVIX",
    "nifty": "^NSEI",
    "niftybees": "NIFTYBEES.NS",
    "sp500": "^GSPC",
    "tlt": "TLT",
    "us_10y": "^TNX",
    "us_vix": "^VIX",
    "usdinr": "INR=X",
}
LOCAL_ONLY_ASSETS = ("gilt_fund", "nse_gsec_10y")
LIVE_CACHE_SECONDS = 900


class LiveMarketDataError(RuntimeError):
    """Raised when a complete enough live market-data refresh cannot be built."""


class YahooFinanceDataProvider:
    def __init__(
        self,
        data_dir: Path = DATA_DIR,
        cache_seconds: int = LIVE_CACHE_SECONDS,
    ) -> None:
        self.data_dir = data_dir
        self.cache_seconds = cache_seconds
        self._lock = RLock()
        self._cache_expires_at = 0.0
        self._cached_prices: pd.DataFrame | None = None
        self._status: dict[str, Any] = {
            "mode": "live",
            "provider": "Yahoo Finance daily bars",
            "state": "not_fetched",
            "live_assets": sorted(YAHOO_TICKERS),
            "local_only_assets": list(LOCAL_ONLY_ASSETS),
        }

    @property
    def status(self) -> dict[str, Any]:
        with self._lock:
            return dict(self._status)

    def load_prices(self) -> pd.DataFrame:
        with self._lock:
            if (
                self._cached_prices is not None
                and monotonic() < self._cache_expires_at
            ):
                return self._cached_prices

            try:
                source_frames = {
                    asset: _read_market_csv(self.data_dir / filename)
                    for asset, filename in ASSET_FILES.items()
                }
            except (OSError, ValueError) as error:
                raise LiveMarketDataError(
                    f"Could not load local historical model inputs: {error}"
                ) from error
            try:
                downloaded = yf.download(
                    list(YAHOO_TICKERS.values()),
                    period="10d",
                    auto_adjust=False,
                    progress=False,
                    threads=False,
                    group_by="ticker",
                )
            except Exception as error:
                raise LiveMarketDataError(
                    f"Yahoo Finance market-data request failed: {error}"
                ) from error

            if downloaded.empty or not isinstance(downloaded.columns, pd.MultiIndex):
                raise LiveMarketDataError(
                    "Yahoo Finance returned no usable multi-symbol daily data."
                )

            ticker_names = set(downloaded.columns.get_level_values(0))
            asset_dates: dict[str, str] = {}
            for asset, ticker in YAHOO_TICKERS.items():
                if ticker not in ticker_names:
                    raise LiveMarketDataError(
                        f"Yahoo Finance returned no data for {asset} ({ticker})."
                    )

                fresh = downloaded[ticker].copy()
                if isinstance(fresh.columns, pd.MultiIndex):
                    fresh.columns = fresh.columns.get_level_values(0)
                if fresh.index.tz is not None:
                    fresh.index = fresh.index.tz_localize(None)
                fresh.index = pd.to_datetime(fresh.index, errors="coerce")
                fresh = fresh.loc[~fresh.index.isna()].sort_index()

                price_column = PRICE_COLUMNS.get(asset, "Close")
                if price_column not in fresh.columns:
                    raise LiveMarketDataError(
                        f"Yahoo Finance response for {asset} is missing "
                        f"{price_column!r}."
                    )
                prices = pd.to_numeric(fresh[price_column], errors="coerce")
                fresh = fresh.loc[prices.notna() & (prices > 0)]
                if fresh.empty:
                    raise LiveMarketDataError(
                        f"Yahoo Finance returned no valid recent prices for {asset}."
                    )

                combined = pd.concat([source_frames[asset], fresh]).sort_index()
                source_frames[asset] = combined.loc[
                    ~combined.index.duplicated(keep="last")
                ]
                asset_dates[asset] = fresh.index.max().date().isoformat()

            try:
                aligned_prices = load_aligned_prices(
                    self.data_dir,
                    source_frames=source_frames,
                )
            except (FileNotFoundError, ValueError) as error:
                raise LiveMarketDataError(
                    f"Could not align provider data with the model's source history: {error}"
                ) from error

            latest_local_only = {
                asset: (
                    source_frames[asset].index.max().date().isoformat()
                    if not source_frames[asset].empty
                    else None
                )
                for asset in LOCAL_ONLY_ASSETS
            }
            self._status = {
                "mode": "live",
                "provider": "Yahoo Finance daily bars",
                "state": "ready",
                "updated_at_utc": datetime.now(timezone.utc).isoformat(),
                "provider_as_of": max(asset_dates.values()),
                "model_as_of": aligned_prices.index[-1].date().isoformat(),
                "live_assets": sorted(YAHOO_TICKERS),
                "local_only_assets": list(LOCAL_ONLY_ASSETS),
                "local_only_as_of": latest_local_only,
                "refresh_interval_seconds": self.cache_seconds,
                "persistence": "in-memory only; source CSV files are unchanged",
            }
            self._cached_prices = aligned_prices
            self._cache_expires_at = monotonic() + self.cache_seconds
            return aligned_prices
