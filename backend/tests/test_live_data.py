from __future__ import annotations

from datetime import datetime, timezone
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

    def _provider_response(
        self,
        missing_ticker: str | None = None,
        dates: pd.DatetimeIndex | None = None,
    ) -> pd.DataFrame:
        columns = {}
        index = self.dates if dates is None else dates
        for index_i, (asset, ticker) in enumerate(YAHOO_TICKERS.items()):
            if ticker == missing_ticker:
                continue
            columns[(ticker, "Close")] = [110.0 + index_i, 111.0 + index_i]
            columns[(ticker, "Adj Close")] = [110.0 + index_i, 111.0 + index_i]
            columns[(ticker, "Open")] = [109.0 + index_i, 110.0 + index_i]
        frame = pd.DataFrame(columns, index=index)
        frame.columns = pd.MultiIndex.from_tuples(
            frame.columns, names=["Ticker", "Price"]
        )
        return frame

    def test_live_rows_are_merged_in_memory_and_cached(self):
        original_files = {
            path.name: path.read_bytes() for path in self.data_dir.glob("*.csv")
        }
        provider = YahooFinanceDataProvider(
            self.data_dir,
            cache_seconds=900,
            max_age_days=7,
            now_fn=lambda: datetime(2026, 12, 4, 12, 0, tzinfo=timezone.utc),
        )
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
        self.assertEqual(provider.status["freshness_status"], "fresh")
        self.assertFalse(provider.status["is_stale"])
        self.assertEqual(provider.status["local_only_assets"], list(LOCAL_ONLY_ASSETS))
        self.assertEqual(
            original_files,
            {path.name: path.read_bytes() for path in self.data_dir.glob("*.csv")},
        )

    def test_missing_provider_symbol_fails_instead_of_using_stale_data(self):
        provider = YahooFinanceDataProvider(
            self.data_dir,
            now_fn=lambda: datetime(2026, 12, 4, 12, 0, tzinfo=timezone.utc),
        )
        missing_ticker = YAHOO_TICKERS["nifty"]
        with patch(
            "marketmind.live_data.yf.download",
            return_value=self._provider_response(missing_ticker),
        ):
            with self.assertRaisesRegex(LiveMarketDataError, "no data for nifty"):
                provider.load_prices()
        self.assertEqual(provider.status["state"], "error")

    def test_stale_live_bars_fail_instead_of_serving_old_data(self):
        provider = YahooFinanceDataProvider(
            self.data_dir,
            max_age_days=7,
            now_fn=lambda: datetime(2026, 12, 20, 12, 0, tzinfo=timezone.utc),
        )
        with patch(
            "marketmind.live_data.yf.download",
            return_value=self._provider_response(),
        ):
            with self.assertRaisesRegex(LiveMarketDataError, "stale beyond 7 days"):
                provider.load_prices()
        self.assertEqual(provider.status["state"], "stale")
        self.assertTrue(provider.status["is_stale"])

    def test_expired_cache_is_not_reused_when_refresh_fails(self):
        clock_now = [datetime(2026, 12, 4, 12, 0, tzinfo=timezone.utc)]
        provider = YahooFinanceDataProvider(
            self.data_dir,
            cache_seconds=0,
            max_age_days=7,
            now_fn=lambda: clock_now[0],
        )
        with patch(
            "marketmind.live_data.yf.download",
            return_value=self._provider_response(),
        ):
            provider.load_prices()

        with patch(
            "marketmind.live_data.yf.download",
            side_effect=RuntimeError("network down"),
        ):
            with self.assertRaises(LiveMarketDataError):
                provider.load_prices()
        self.assertEqual(provider.status["state"], "error")

    def test_intraday_tz_aware_timestamps_normalize_to_daily_bars(self):
        tz_dates = pd.DatetimeIndex(
            ["2026-12-02 10:15:00+05:30", "2026-12-03 14:45:00+05:30"]
        )
        provider = YahooFinanceDataProvider(
            self.data_dir,
            max_age_days=7,
            now_fn=lambda: datetime(2026, 12, 4, 12, 0, tzinfo=timezone.utc),
        )
        with patch(
            "marketmind.live_data.yf.download",
            return_value=self._provider_response(dates=tz_dates),
        ):
            prices = provider.load_prices()
        self.assertEqual(prices.index[-1], pd.Timestamp("2026-12-03"))


if __name__ == "__main__":
    unittest.main()
