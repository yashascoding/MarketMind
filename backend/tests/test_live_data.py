from __future__ import annotations

import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import pandas as pd

from marketmind.live_data import (
    LOCAL_ONLY_ASSETS,
    YAHOO_TICKERS,
    LiveMarketDataError,
    YahooFinanceDataProvider,
)
from marketmind.pipeline import ASSET_FILES, PRICE_COLUMNS


class YahooFinanceDataProviderTests(unittest.TestCase):
    def setUp(self):
        self.temporary_directory = tempfile.TemporaryDirectory()
        self.data_dir = Path(self.temporary_directory.name)
        self.dates = pd.to_datetime(["2026-12-02", "2026-12-03"])

        for asset, filename in ASSET_FILES.items():
            column = PRICE_COLUMNS.get(asset, "Close")
            pd.DataFrame(
                {column: [100.0, 101.0]},
                index=pd.to_datetime(["2026-12-01", "2026-12-02"]),
            ).to_csv(self.data_dir / filename, index_label="date")

    def tearDown(self):
        self.temporary_directory.cleanup()

    def _provider_response(self, missing_ticker: str | None = None) -> pd.DataFrame:
        columns = {}
        for index, (asset, ticker) in enumerate(YAHOO_TICKERS.items()):
            if ticker == missing_ticker:
                continue
            columns[(ticker, "Close")] = [110.0 + index, 111.0 + index]
            columns[(ticker, "Adj Close")] = [110.0 + index, 111.0 + index]
            columns[(ticker, "Open")] = [109.0 + index, 110.0 + index]
        frame = pd.DataFrame(columns, index=self.dates)
        frame.columns = pd.MultiIndex.from_tuples(
            frame.columns, names=["Ticker", "Price"]
        )
        return frame

    def test_live_rows_are_merged_in_memory_and_cached(self):
        original_files = {
            path.name: path.read_bytes() for path in self.data_dir.glob("*.csv")
        }
        provider = YahooFinanceDataProvider(self.data_dir, cache_seconds=900)
        with patch(
            "marketmind.live_data.yf.download",
            return_value=self._provider_response(),
        ) as download:
            prices = provider.load_prices()
            provider.load_prices()

        self.assertEqual(download.call_count, 1)
        self.assertEqual(prices.index[-1].date().isoformat(), "2026-12-03")
        self.assertEqual(prices.loc[pd.Timestamp("2026-12-03"), "nifty"], 117.0)
        self.assertEqual(provider.status["mode"], "live")
        self.assertEqual(provider.status["local_only_assets"], list(LOCAL_ONLY_ASSETS))
        self.assertEqual(
            original_files,
            {path.name: path.read_bytes() for path in self.data_dir.glob("*.csv")},
        )

    def test_missing_provider_symbol_fails_instead_of_using_stale_data(self):
        provider = YahooFinanceDataProvider(self.data_dir)
        missing_ticker = YAHOO_TICKERS["nifty"]
        with patch(
            "marketmind.live_data.yf.download",
            return_value=self._provider_response(missing_ticker),
        ):
            with self.assertRaisesRegex(LiveMarketDataError, "no data for nifty"):
                provider.load_prices()


if __name__ == "__main__":
    unittest.main()
