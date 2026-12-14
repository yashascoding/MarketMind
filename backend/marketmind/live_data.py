from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path
from threading import RLock
from time import monotonic
from typing import Any, Callable

import pandas as pd
import yfinance as yf

from marketmind.pipeline import (
    ALIGNMENT_TOLERANCE_DAYS,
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
DEFAULT_LIVE_TIMEOUT_SECONDS = 15.0
DEFAULT_LIVE_MAX_AGE_DAYS = 7


class LiveMarketDataError(RuntimeError):
    """Raised when a complete, fresh live market-data refresh cannot be built."""


class YahooFinanceDataProvider:
    def __init__(
        self,
        data_dir: Path = DATA_DIR,
        cache_seconds: int = LIVE_CACHE_SECONDS,
        timeout_seconds: float = DEFAULT_LIVE_TIMEOUT_SECONDS,
        max_age_days: int = DEFAULT_LIVE_MAX_AGE_DAYS,
        now_fn: Callable[[], datetime] | None = None,
    ) -> None:
        self.data_dir = data_dir
        self.cache_seconds = max(0, int(cache_seconds))
        self.timeout_seconds = max(1.0, float(timeout_seconds))
        self.max_age_days = max(1, int(max_age_days))
        self._now_fn = now_fn or (lambda: datetime.now(timezone.utc))
        self._lock = RLock()
        self._cache_expires_at = 0.0
        self._cached_prices: pd.DataFrame | None = None
        self._status: dict[str, Any] = {
            "mode": "live",
            "provider": "Yahoo Finance daily bars",
            "state": "not_fetched",
            "freshness_status": "not_fetched",
            "is_stale": True,
            "age_days": None,
            "failure_reason": None,
            "live_assets": sorted(YAHOO_TICKERS),
            "local_only_assets": list(LOCAL_ONLY_ASSETS),
        }

    @property
    def status(self) -> dict[str, Any]:
        with self._lock:
            return dict(self._status)

    def _mark_failure(self, reason: str, *, state: str = "error") -> None:
        self._cached_prices = None
        self._cache_expires_at = 0.0
        self._status = {
            **self._status,
            "mode": "live",
            "provider": "Yahoo Finance daily bars",
            "state": state,
            "freshness_status": "stale" if state == "stale" else "unavailable",
            "is_stale": True,
            "updated_at_utc": self._now_fn().isoformat(),
            "failure_reason": reason,
        }

    def load_prices(self) -> pd.DataFrame:
        with self._lock:
            if (
                self.cache_seconds > 0
                and self._cached_prices is not None
                and monotonic() < self._cache_expires_at
            ):
                return self._cached_prices

            try:
                source_frames = {
                    asset: _read_market_csv(self.data_dir / filename)
                    for asset, filename in ASSET_FILES.items()
                }
            except (OSError, ValueError) as error:
                message = f"Could not load local historical model inputs: {error}"
                self._mark_failure(message)
                raise LiveMarketDataError(message) from error

            try:
                downloaded = yf.download(
                    list(YAHOO_TICKERS.values()),
                    period="10d",
                    auto_adjust=False,
                    progress=False,
                    threads=False,
                    group_by="ticker",
                    timeout=self.timeout_seconds,
                )
            except Exception as error:
                message = (
                    f"Yahoo Finance market-data request failed ({type(error).__name__})."
                )
                self._mark_failure(message)
                raise LiveMarketDataError(message) from error

            if downloaded is None or downloaded.empty or not isinstance(
                downloaded.columns, pd.MultiIndex
            ):
                message = "Yahoo Finance returned no usable multi-symbol daily data."
                self._mark_failure(message)
                raise LiveMarketDataError(message)

            now_utc = self._now_fn()
            reference_date = now_utc.date()
            ticker_names = set(downloaded.columns.get_level_values(0))
            asset_dates: dict[str, str] = {}
            stale_live_assets: dict[str, int] = {}

            for asset, ticker in YAHOO_TICKERS.items():
                if ticker not in ticker_names:
                    message = f"Yahoo Finance returned no data for {asset} ({ticker})."
                    self._mark_failure(message)
                    raise LiveMarketDataError(message)

                fresh = downloaded[ticker].copy()
                if isinstance(fresh.columns, pd.MultiIndex):
                    fresh.columns = fresh.columns.get_level_values(0)
                if fresh.index.tz is not None:
                    fresh.index = fresh.index.tz_localize(None)
                fresh.index = pd.to_datetime(fresh.index, errors="coerce").normalize()
                fresh = fresh.loc[~fresh.index.isna()].sort_index()
                fresh = fresh.loc[~fresh.index.duplicated(keep="last")]

                price_column = PRICE_COLUMNS.get(asset, "Close")
                if price_column not in fresh.columns:
                    message = (
                        f"Yahoo Finance response for {asset} is missing {price_column!r}."
                    )
                    self._mark_failure(message)
                    raise LiveMarketDataError(message)
                prices = pd.to_numeric(fresh[price_column], errors="coerce")
                fresh = fresh.loc[prices.notna() & (prices > 0)]
                if fresh.empty:
                    message = f"Yahoo Finance returned no valid recent prices for {asset}."
                    self._mark_failure(message)
                    raise LiveMarketDataError(message)

                latest_bar_date = fresh.index.max().date()
                age_days = (reference_date - latest_bar_date).days
                if age_days > self.max_age_days:
                    stale_live_assets[asset] = age_days

                combined = pd.concat([source_frames[asset], fresh]).sort_index()
                source_frames[asset] = combined.loc[
                    ~combined.index.duplicated(keep="last")
                ]
                asset_dates[asset] = latest_bar_date.isoformat()

            if stale_live_assets:
                details = ", ".join(
                    f"{asset} ({days}d old)"
                    for asset, days in sorted(stale_live_assets.items())
                )
                message = (
                    f"Live Yahoo Finance bars are stale beyond {self.max_age_days} days: "
                    f"{details}."
                )
                self._mark_failure(message, state="stale")
                raise LiveMarketDataError(message)

            try:
                aligned_prices = load_aligned_prices(
                    self.data_dir,
                    source_frames=source_frames,
                )
            except (FileNotFoundError, ValueError) as error:
                message = (
                    f"Could not align provider data with the model's source history: {error}"
                )
                self._mark_failure(message)
                raise LiveMarketDataError(message) from error

            master_date = aligned_prices.index[-1].date()
            master_age_days = max(0, (reference_date - master_date).days)
            if master_age_days > self.max_age_days:
                message = (
                    f"Aligned NIFTY calendar ({master_date.isoformat()}) is stale "
                    f"({master_age_days}d old; max {self.max_age_days}d)."
                )
                self._mark_failure(message, state="stale")
                raise LiveMarketDataError(message)

            lagging_aligned_live = [
                asset
                for asset in YAHOO_TICKERS
                if pd.isna(aligned_prices.iloc[-1][asset])
            ]
            if lagging_aligned_live:
                message = (
                    f"Live quotes lag the NIFTY master session ({master_date.isoformat()}) "
                    f"beyond {ALIGNMENT_TOLERANCE_DAYS} days for: "
                    f"{', '.join(sorted(lagging_aligned_live))}."
                )
                self._mark_failure(message, state="stale")
                raise LiveMarketDataError(message)

            latest_local_only = {
                asset: (
                    source_frames[asset].index.max().date().isoformat()
                    if not source_frames[asset].empty
                    else None
                )
                for asset in LOCAL_ONLY_ASSETS
            }
            stale_local_only = [
                asset
                for asset in LOCAL_ONLY_ASSETS
                if pd.isna(aligned_prices.iloc[-1][asset])
            ]
            freshness_status = (
                "degraded_local_only" if stale_local_only else "fresh"
            )

            self._status = {
                "mode": "live",
                "provider": "Yahoo Finance daily bars",
                "state": "ready",
                "freshness_status": freshness_status,
                "is_stale": False,
                "age_days": master_age_days,
                "max_age_days": self.max_age_days,
                "updated_at_utc": now_utc.isoformat(),
                "provider_as_of": max(asset_dates.values()),
                "model_as_of": master_date.isoformat(),
                "asset_as_of": asset_dates,
                "live_assets": sorted(YAHOO_TICKERS),
                "local_only_assets": list(LOCAL_ONLY_ASSETS),
                "local_only_as_of": latest_local_only,
                "stale_local_only_assets": stale_local_only,
                "failure_reason": None,
                "refresh_interval_seconds": self.cache_seconds,
                "persistence": "in-memory only; source CSV files are unchanged",
            }
            if self.cache_seconds > 0:
                self._cached_prices = aligned_prices
                self._cache_expires_at = monotonic() + self.cache_seconds
            return aligned_prices
