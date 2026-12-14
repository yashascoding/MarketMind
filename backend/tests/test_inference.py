import json
import shutil
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

import pandas as pd
from pydantic import ValidationError

from marketmind.api import CurrentAllocation
from marketmind.gemini import GeminiFlashClient, GeminiFlashError
from marketmind.inference import MODEL_DIR, ModelService
from marketmind.pipeline import DATA_DIR, load_aligned_prices


class TrainedModelInferenceTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.service = ModelService(
            data_mode="local",
            gemini_client=GeminiFlashClient(api_key=""),
        )

    def test_latest_prediction_uses_current_aligned_observation(self):
        result = self.service.snapshot()
        self.assertIn(result["risk_level"], {"Normal", "Elevated"})
        self.assertIn(result["risk_tier"], {"Normal", "Watch", "Action"})
        self.assertGreaterEqual(result["risk_probability"], 0.0)
        self.assertLessEqual(result["risk_probability"], 1.0)
        self.assertGreaterEqual(
            result["action_threshold"], result["risk_threshold"]
        )
        self.assertIn(result["regime"], {"Calm", "Volatile", "Bearish"})
        self.assertAlmostEqual(sum(result["regime_probabilities"].values()), 1.0)
        self.assertEqual(
            result["date"].date().isoformat(),
            self.service.market_overview()["timestamp"],
        )

    def test_loaded_artifacts_include_all_test_comparisons_and_provenance(self):
        perf = self.service.model_performance()
        comparison = perf["model_comparison"]
        self.assertEqual(set(comparison), {"LSTM", "Logistic Regression", "Random Forest"})
        for metrics in comparison.values():
            self.assertIn("confusion_matrix", metrics["test"])
            self.assertIn("brier_score", metrics["test"])
        policy = perf["alert_policy"]
        self.assertIn("watch_threshold", policy)
        self.assertIn("action_threshold", policy)
        self.assertFalse(perf["calibration"]["is_calibrated"])
        self.assertTrue(len(perf["calibration"]["bins"]) >= 2)
        self.assertFalse(perf["evaluation_provenance"]["is_independent_out_of_sample"])
        self.assertEqual(perf["prospective_evaluation"]["status"], "not_yet_collected")

    def test_risk_response_exposes_watch_action_and_provenance(self):
        response = self.service.risk_response()
        self.assertIn(response["risk_tier"], {"Normal", "Watch", "Action"})
        self.assertIn("risk_watch_threshold", response)
        self.assertIn("risk_action_threshold", response)
        self.assertIn("risk_action_confirmed", response)
        self.assertEqual(response["ai_explanation_status"], "not_configured")
        self.assertEqual(response["calibration_status"], "uncalibrated_research_score")
        self.assertEqual(
            response["evaluation_status"], "post_hoc_historical_backtest_only"
        )
        self.assertIn("model_version", response)
        self.assertIn("artifact_fingerprint", response)
        self.assertIn("data_freshness", response)

    def test_gemini_failure_does_not_hide_model_prediction(self):
        gemini = Mock(
            configured=True,
            explain_market_signal=Mock(
                side_effect=GeminiFlashError("Gemini quota exceeded.")
            ),
        )
        with patch.object(self.service, "gemini_client", gemini):
            response = self.service.risk_response()

        self.assertIn("risk_probability", response)
        self.assertEqual(response["ai_explanation_status"], "unavailable")
        self.assertEqual(
            response["ai_explanation_error"],
            "Gemini quota exceeded.",
        )

    def test_gemini_explanation_is_included_when_available(self):
        gemini = Mock(
            configured=True,
            explain_market_signal=Mock(return_value="Risk remains within the watch range."),
        )
        with patch.object(self.service, "gemini_client", gemini):
            response = self.service.risk_response()

        self.assertEqual(response["ai_explanation_status"], "ready")
        self.assertEqual(
            response["ai_explanation"],
            "Risk remains within the watch range.",
        )

    def test_recommendation_is_fully_allocated(self):
        response = self.service.portfolio_response()
        self.assertAlmostEqual(
            sum(item["suggested_pct"] for item in response["allocations"]), 100.0
        )
        self.assertIn("benchmark assumption", response["current_allocation_source"])

    def test_current_allocation_must_total_one_hundred(self):
        with self.assertRaises(ValidationError):
            CurrentAllocation(nifty50=40, gold=30, bonds=20)

    def test_incompatible_model_metadata_fails_on_init(self):
        with tempfile.TemporaryDirectory() as tmp:
            temp_model_dir = Path(tmp) / "models"
            shutil.copytree(MODEL_DIR, temp_model_dir)
            meta_path = temp_model_dir / "model_metadata.json"
            meta = json.loads(meta_path.read_text(encoding="utf-8"))
            meta["features"] = ["tampered_feature"]
            meta_path.write_text(json.dumps(meta), encoding="utf-8")

            with self.assertRaisesRegex(ValueError, "FEATURE_COLUMNS"):
                ModelService(model_dir=temp_model_dir, data_mode="local")

    def test_market_overview_fails_when_asset_is_stale_on_latest_master_date(self):
        prices = load_aligned_prices(DATA_DIR).copy()
        prices.loc[prices.index[-1], "goldbees"] = float("nan")
        with patch.object(self.service, "_load_prices", return_value=prices):
            with self.assertRaisesRegex(ValueError, "missing or stale"):
                self.service.market_overview()


if __name__ == "__main__":
    unittest.main()
