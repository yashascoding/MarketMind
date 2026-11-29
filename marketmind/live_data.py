from __future__ import annotations

import json
import os
import tempfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import pandas as pd

from marketmind.pipeline import ASSET_FILES, DATA_DIR, PRICE_COLUMNS, _read_market_csv

LIVE_TICKERS = {
    "nifty": "^NSEI",
    "india_vix": "^INDIAVIX",
    "us_vix": "^VIX",
    "sp500": "^GSPC",
    "usdinr": "INR=X",
    "dxy": "DX-Y.NYB",
    "brent": "BZ=F",
    "gold": "GC=F",
    "gilt_etf": "LTGILTBEES.NS",
    "goldbees": "GOLDBEES.NS",
    "niftybees": "NIFTYBEES.NS",
    "us_10y": "^TNX",
    "tlt": "TLT",
}
STATUS_PATH = DATA_DIR.parent / "live_data_status.json"


def _status_path(data_dir: Path) -> Path:
    return data_dir.parent / "live_data_status.json"


def read_live_status(data_dir: Path = DATA_DIR) -> dict[str, Any]:
    path = _status_path(data_dir)
    if not path.is_file():
        return {
            "source": "Yahoo Finance via yfinance",
            "status": "not_configured",
            "last_success_utc": None,
            "latest_market_date": None,
            "error": "Live data has not been fetched yet; using local historical CSV data.",
        }
    try:
        status = json.loads(path.read_text(encoding="utf-8"))
        return status if isinstance(status, dict) else {}
    except (OSError, json.JSONDecodeError):
        return {"source": "Yahoo Finance via yfinance", "status": "status_unavailable"}


def _fetch_frame(ticker: str) -> pd.DataFrame:
    import yfinance as yf

    frame = yf.download(
        ticker,
        period="5d",
        interval="1d",
        auto_adjust=False,
        progress=False,
        threads=False,
        timeout=20,
    )
    if frame is None or frame.empty:
        raise ValueError(f"No daily quote returned for {ticker}.")
    if isinstance(frame.columns, pd.MultiIndex):
        frame.columns = frame.columns.get_level_values(0)
    frame.index = pd.to_datetime(frame.index).tz_localize(None).normalize()
    frame.index.name = "Date"
    preferred = "Adj Close" if "Adj Close" in frame.columns else "Close"
    if preferred not in frame.columns or pd.to_numeric(frame[preferred], errors="coerce").dropna().empty:
        raise ValueError(f"No usable close price returned for {ticker}.")
    return frame


def _merge_source(
    path: Path, incoming: pd.DataFrame, price_column: str
) -> tuple[pd.Timestamp, int]:
    existing = _read_market_csv(path) if path.is_file() else pd.DataFrame()
    if not existing.empty:
        incoming = incoming.copy()
        # Existing yfinance exports use two CSV header rows. Preserve their
        # compatible flat columns while aligning new quote rows by field name.
        if (
            price_column not in incoming.columns
            and price_column == "Adj Close"
            and "Close" in incoming.columns
        ):
            incoming["Adj Close"] = incoming["Close"]
        combined = pd.concat([existing, incoming], axis=0, sort=False)
    else:
        combined = incoming.copy()
    combined.index = pd.to_datetime(combined.index).tz_localize(None).normalize()
    combined = combined.sort_index()
    combined = combined.loc[~combined.index.duplicated(keep="last")]
    close = pd.to_numeric(combined[price_column], errors="coerce")
    valid = close.replace([float("inf"), float("-inf")], float("nan")).dropna()
    valid = valid[valid > 0]
    if valid.empty:
        raise ValueError(f"Merged price history for {path.name} is empty.")
    combined.index.name = "Date"
    path.parent.mkdir(parents=True, exist_ok=True)
    handle, temporary_name = tempfile.mkstemp(
        prefix=f"{path.stem}_", suffix=".tmp", dir=path.parent
    )
    os.close(handle)
    try:
        combined.to_csv(temporary_name, index_label="Date")
        os.replace(temporary_name, path)
    finally:
        if os.path.exists(temporary_name):
            os.unlink(temporary_name)
    return valid.index[-1], len(incoming)


def refresh_live_data(data_dir: Path = DATA_DIR) -> dict[str, Any]:
    """Merge latest daily quotes into historical CSVs; retain cached history on source errors."""
    results: dict[str, Any] = {}
    errors: dict[str, str] = {}
    latest_dates: list[pd.Timestamp] = []
    for asset, ticker in LIVE_TICKERS.items():
        try:
            path = data_dir / ASSET_FILES[asset]
            existing = _read_market_csv(path) if path.is_file() else pd.DataFrame()
            if not existing.empty:
                last_saved = existing.index.max().date()
                # Skip repeated same-day downloads, except during local testing.
                force_refresh = os.getenv("MARKETMIND_FORCE_LIVE_REFRESH") == "1"
                if last_saved >= datetime.now().date() and not force_refresh:
                    results[asset] = {"latest_date": last_saved.isoformat(), "rows": 0, "cached": True}
                    latest_dates.append(pd.Timestamp(last_saved))
                    continue
            frame = _fetch_frame(ticker)
            price_column = PRICE_COLUMNS.get(asset, "Close")
            latest_date, rows = _merge_source(
                data_dir / ASSET_FILES[asset], frame, price_column
            )
            latest_dates.append(latest_date)
            results[asset] = {"latest_date": latest_date.date().isoformat(), "rows": rows}
        except Exception as error:  # keep other independent source updates usable
            errors[asset] = str(error)[:300]

    prior = read_live_status(data_dir)
    succeeded = bool(results)
    now = datetime.now(timezone.utc).isoformat()
    status = {
        "source": "Yahoo Finance via yfinance (daily quotes; delayed/availability varies by symbol)",
        "status": "ok" if succeeded and not errors else "partial" if succeeded else "unavailable",
        "last_attempt_utc": now,
        "last_success_utc": now if succeeded else prior.get("last_success_utc"),
        "latest_market_date": max(latest_dates).date().isoformat() if latest_dates else prior.get("latest_market_date"),
        "updated_assets": results,
        "errors": errors,
        "error": None if succeeded else "No live quote source returned usable data; local CSVs remain in use.",
    }
    path = _status_path(data_dir)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(status, indent=2), encoding="utf-8")
    return status
