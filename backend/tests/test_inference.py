import unittest
from unittest.mock import Mock, patch

from pydantic import ValidationError

from marketmind.gemini import GeminiFlashClient, GeminiFlashError
from marketmind.api import CurrentAllocation
from marketmind.inference import ModelService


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

    def test_loaded_artifacts_include_all_test_comparisons(self):
        comparison = self.service.model_performance()["model_comparison"]
        self.assertEqual(set(comparison), {"LSTM", "Logistic Regression", "Random Forest"})
        for metrics in comparison.values():
            self.assertIn("confusion_matrix", metrics["test"])
            self.assertIn("brier_score", metrics["test"])
        policy = self.service.model_performance()["alert_policy"]
        self.assertIn("watch_threshold", policy)
        self.assertIn("action_threshold", policy)

    def test_risk_response_exposes_watch_and_sustained_action_tiers(self):
        response = self.service.risk_response()
        self.assertIn(response["risk_tier"], {"Normal", "Watch", "Action"})
        self.assertIn("risk_watch_threshold", response)
        self.assertIn("risk_action_threshold", response)
        self.assertIn("risk_action_confirmed", response)
        self.assertEqual(response["ai_explanation_status"], "not_configured")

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


if __name__ == "__main__":
    unittest.main()
