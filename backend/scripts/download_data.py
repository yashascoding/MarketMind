import argparse
import json
import os

import pandas as pd
import requests
import yfinance as yf

from marketmind.pipeline import DATA_DIR, _read_market_csv

NIFTY_HISTORY_PAGE = "https://www.niftyindices.com/reports/historical-data"
NIFTY_HISTORY_URL = (
    "https://www.niftyindices.com/BackPage/getHistoricaldatatabletoString"
)
NIFTY_HISTORY_HEADERS = {
    "User-Agent": (
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
        "AppleWebKit/537.36 Chrome/131.0 Safari/537.36"
    ),
    "Referer": NIFTY_HISTORY_PAGE,
    "Origin": "https://www.niftyindices.com",
    "Content-Type": "application/json; charset=utf-8",
    "Accept": "application/json, text/javascript, */*; q=0.01",
}

TICKERS = {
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


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Download Yahoo Finance history and merge it into local source CSVs."
    )
    parser.add_argument("--start", default="1990-01-01", help="Inclusive start date.")
    parser.add_argument(
        "--end",
        default=None,
        help="Exclusive end date. Omit to download through the latest available date.",
    )
    args = parser.parse_args()
    start = pd.Timestamp(args.start)
    end = pd.Timestamp(args.end) if args.end else None
    if end is not None and end <= start:
        parser.error("--end must be later than --start.")
    args.start = start
    args.end = end
    return args


def fetch_history(ticker: str, start: pd.Timestamp, end: pd.Timestamp | None) -> pd.DataFrame:
    data = yf.download(
        ticker,
        start=start.strftime("%Y-%m-%d"),
        end=end.strftime("%Y-%m-%d") if end is not None else None,
        auto_adjust=False,
        progress=False,
        threads=False,
    )
    if data.empty:
        return data

    if isinstance(data.columns, pd.MultiIndex):
        data.columns = data.columns.get_level_values(0)
    if data.index.tz is not None:
        data.index = data.index.tz_localize(None)
    data.index.name = "date"
    data = data.loc[data.index >= start]
    if end is not None:
        data = data.loc[data.index < end]
    return data.loc[~data.index.duplicated(keep="last")].sort_index()


def fetch_nifty_history(
    start: pd.Timestamp, end: pd.Timestamp | None
) -> pd.DataFrame:
    end_exclusive = end or (pd.Timestamp.now().normalize() + pd.Timedelta(days=1))
    last_date = end_exclusive - pd.Timedelta(days=1)
    session = requests.Session()
    page_response = session.get(
        NIFTY_HISTORY_PAGE,
        headers=NIFTY_HISTORY_HEADERS,
        timeout=30,
    )
    page_response.raise_for_status()

    frames = []
    chunk_start = start.normalize()
    while chunk_start <= last_date:
        chunk_end = min(chunk_start + pd.Timedelta(days=364), last_date)
        cinfo = (
            "{'name':'Nifty 50',"
            f"'startDate':'{chunk_start.strftime('%d-%b-%Y')}',"
            f"'endDate':'{chunk_end.strftime('%d-%b-%Y')}',"
            "'indexName':'Nifty 50'}"
        )
        response = session.post(
            NIFTY_HISTORY_URL,
            json={"cinfo": cinfo},
            headers=NIFTY_HISTORY_HEADERS,
            timeout=40,
        )
        response.raise_for_status()
        try:
            payload = response.json()
            if isinstance(payload, str):
                payload = json.loads(payload)
        except (requests.exceptions.JSONDecodeError, json.JSONDecodeError) as error:
            raise ValueError(
                f"Official NIFTY history response was not valid JSON for "
                f"{chunk_start.date()} to {chunk_end.date()}."
            ) from error
        if not isinstance(payload, list) or not payload:
            raise ValueError(
                f"Official NIFTY history returned no rows for "
                f"{chunk_start.date()} to {chunk_end.date()}."
            )

        source = pd.DataFrame(payload)
        required = {"HistoricalDate", "OPEN", "HIGH", "LOW", "CLOSE"}
        if not required.issubset(source.columns):
            raise ValueError(
                f"Official NIFTY history response is missing columns: "
                f"{sorted(required.difference(source.columns))}."
            )
        frame = source[["OPEN", "HIGH", "LOW", "CLOSE"]].apply(
            pd.to_numeric, errors="coerce"
        )
        frame.columns = ["Open", "High", "Low", "Close"]
        frame.index = pd.to_datetime(
            source["HistoricalDate"],
            format="%d %b %Y",
            errors="coerce",
        )
        if frame.index.isna().any():
            raise ValueError(
                f"Official NIFTY history contains invalid dates for "
                f"{chunk_start.date()} to {chunk_end.date()}."
            )
        frame = frame.loc[
            (frame.index >= chunk_start) & (frame.index <= chunk_end)
        ]
        if frame.empty:
            raise ValueError(
                f"Official NIFTY history contained no in-range dates for "
                f"{chunk_start.date()} to {chunk_end.date()}."
            )
        if frame["Close"].isna().any():
            raise ValueError(
                f"Official NIFTY history contains invalid closes for "
                f"{chunk_start.date()} to {chunk_end.date()}."
            )
        if (frame["Close"] <= 0).any():
            raise ValueError("Official NIFTY history contains non-positive closes.")
        frame.index.name = "date"
        frames.append(frame)
        print(
            f"nifty (Nifty Indices official): fetched {len(frame)} rows for "
            f"{chunk_start.date()} to {chunk_end.date()}"
        )
        chunk_start = chunk_end + pd.Timedelta(days=1)

    history = pd.concat(frames).sort_index()
    if history.index.has_duplicates:
        raise ValueError("Official NIFTY history contains duplicate dates.")
    return history


def merge_history(name: str, ticker: str, downloaded: pd.DataFrame) -> int:
    path = DATA_DIR / f"{name}.csv"
    existing = _read_market_csv(path) if path.exists() else pd.DataFrame()
    downloaded = downloaded.rename_axis("date")

    fetched_rows = len(downloaded.index.difference(existing.index))
    if fetched_rows == 0:
        if not existing.empty:
            print(
                f"{name} ({ticker}): added 0 rows; "
                f"available {existing.index.min().date()} to {existing.index.max().date()}"
            )
        return 0

    # Existing observations take precedence where the date ranges overlap.
    combined = pd.concat([downloaded, existing])
    combined = combined.loc[~combined.index.duplicated(keep="last")].sort_index()
    combined.index.name = "date"

    temporary_path = path.with_suffix(".csv.tmp")
    combined.to_csv(temporary_path, index_label="date")
    os.replace(temporary_path, path)

    print(
        f"{name} ({ticker}): added {fetched_rows} rows; "
        f"available {combined.index.min().date()} to {combined.index.max().date()}"
    )
    return fetched_rows


def main() -> None:
    args = parse_args()
    DATA_DIR.mkdir(parents=True, exist_ok=True)

    fetched: dict[str, pd.DataFrame] = {}
    nifty_history = fetch_nifty_history(args.start, args.end)
    if nifty_history.empty:
        print("nifty (Nifty Indices official): no history returned; existing file unchanged")
    else:
        fetched["nifty"] = nifty_history

    for name, ticker in TICKERS.items():
        data = fetch_history(ticker, args.start, args.end)
        if data.empty:
            print(f"{name} ({ticker}): no history returned; existing file unchanged")
            continue
        fetched[name] = data

    for name, data in fetched.items():
        ticker = TICKERS.get(name, "Nifty Indices official")
        merge_history(name, ticker, data)


if __name__ == "__main__":
    main()
