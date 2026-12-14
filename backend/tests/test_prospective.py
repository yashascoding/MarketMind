from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path
import tempfile
import unittest

import pandas as pd

from marketmind.pipeline import ASSET_FILES, DATA_DIR, PRICE_COLUMNS, load_aligned_prices
from marketmind.prospective import (
    evaluate_prospective_ledger,
    record_prospective_prediction,
)


class ProspectiveProtocolTests(unittest.TestCase):
    def setUp(self):
        self.tempdir = tempfile.TemporaryDirectory()
        self.ledger_path = Path(self.tempdir.name) / "prospective_ledger.jsonl"
        self.metadata = {
            "model_version": "1.2.0",
            "training_date_utc": "2026-12-09T17:29:14+00:00",
            "lstm": {
                "watch_threshold": 0.19,
                "action_threshold": 0.23,
                "action_persistence_sessions": 2,
            },
        }
        self.fingerprint = "abc123fingerprint"

    def tearDown(self):
        self.tempdir.cleanup()

    def test_empty_ledger_reports_not_yet_collected_without_fabricating_metrics(self):
        prices = load_aligned_prices(DATA_DIR)
        report = evaluate_prospective_ledger(
            ledger_path=self.ledger_path,
            prices=prices,
            metadata=self.metadata,
            artifact_fingerprint=self.fingerprint,
        )
        self.assertEqual(report["status"], "not_yet_collected")
        self.assertEqual(report["matured_observations"], 0)
        self.assertFalse(report["sufficient_sample"])
        self.assertIsNone(report["metrics"])

    def test_rejects_backdated_and_duplicate_predictions(self):
        with self.assertRaisesRegex(ValueError, "Cannot record prospective prediction"):
            record_prospective_prediction(
                ledger_path=self.ledger_path,
                signal_date="2026-11-20",
                risk_probability=0.35,
                watch_threshold=0.19,
                action_threshold=0.23,
                action_confirmed=True,
                risk_tier="Action",
                regime="Bearish",
                regime_confidence=0.82,
                artifact_fingerprint=self.fingerprint,
                model_version="1.2.0",
                recorded_at_utc=datetime(2026, 11, 21, 12, 0, tzinfo=timezone.utc),
            )

        record_prospective_prediction(
            ledger_path=self.ledger_path,
            signal_date="2026-11-10",
            risk_probability=0.35,
            watch_threshold=0.19,
            action_threshold=0.23,
            action_confirmed=True,
            risk_tier="Action",
            regime="Bearish",
            regime_confidence=0.82,
            artifact_fingerprint=self.fingerprint,
            model_version="1.2.0",
            recorded_at_utc=datetime(2026, 11, 10, 11, 0, tzinfo=timezone.utc),
        )

        with self.assertRaisesRegex(ValueError, "already has a frozen entry"):
            record_prospective_prediction(
                ledger_path=self.ledger_path,
                signal_date="2026-11-10",
                risk_probability=0.40,
                watch_threshold=0.19,
                action_threshold=0.23,
                action_confirmed=True,
                risk_tier="Action",
                regime="Bearish",
                regime_confidence=0.82,
                artifact_fingerprint=self.fingerprint,
                model_version="1.2.0",
                recorded_at_utc=datetime(2026, 11, 10, 12, 0, tzinfo=timezone.utc),
            )

    def test_evaluates_matured_and_ignores_tampered_backdated_lines(self):
        prices = load_aligned_prices(DATA_DIR)
        matured_date = prices.index[-20].date().isoformat()
        pending_date = prices.index[-2].date().isoformat()

        record_prospective_prediction(
            ledger_path=self.ledger_path,
            signal_date=matured_date,
            risk_probability=0.30,
            watch_threshold=0.19,
            action_threshold=0.23,
            action_confirmed=True,
            risk_tier="Action",
            regime="Volatile",
            regime_confidence=0.75,
            artifact_fingerprint=self.fingerprint,
            model_version="1.2.0",
            recorded_at_utc=datetime.fromisoformat(f"{matured_date}T10:30:00+00:00"),
        )
        record_prospective_prediction(
            ledger_path=self.ledger_path,
            signal_date=pending_date,
            risk_probability=0.10,
            watch_threshold=0.19,
            action_threshold=0.23,
            action_confirmed=False,
            risk_tier="Normal",
            regime="Calm",
            regime_confidence=0.90,
            artifact_fingerprint=self.fingerprint,
            model_version="1.2.0",
            recorded_at_utc=datetime.fromisoformat(f"{pending_date}T10:30:00+00:00"),
        )
        # Inject an invalid backdated record directly into JSONL to verify evaluator filters it
        with self.ledger_path.open("a", encoding="utf-8") as handle:
            handle.write(
                json.dumps(
                    {
                        "artifact_fingerprint": self.fingerprint,
                        "signal_date": prices.index[-25].date().isoformat(),
                        "recorded_at_utc": datetime(2026, 12, 12, tzinfo=timezone.utc).isoformat(),
                        "risk_probability": 0.99,
                        "watch_threshold": 0.19,
                        "action_confirmed": True,
                    }
                )
                + "\n"
            )

        report = evaluate_prospective_ledger(
            ledger_path=self.ledger_path,
            prices=prices,
            metadata=self.metadata,
            artifact_fingerprint=self.fingerprint,
        )
        self.assertEqual(report["status"], "collecting_insufficient_sample")
        self.assertEqual(report["matured_observations"], 1)
        self.assertEqual(report["pending_observations"], 1)
        self.assertEqual(report["rejected_backdated_entries"], 1)
        self.assertFalse(report["sufficient_sample"])


if __name__ == "__main__":
    unittest.main()
