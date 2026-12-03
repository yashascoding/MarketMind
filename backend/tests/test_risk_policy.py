import unittest

import numpy as np

from marketmind.risk_policy import (
    alert_episode_summary,
    persistent_alerts,
    select_rolling_thresholds,
)


class RiskPolicyTests(unittest.TestCase):
    def test_action_alert_requires_consecutive_sessions(self):
        probabilities = np.array([0.8, 0.9, 0.2, 0.8, 0.85, 0.9])
        alerts = persistent_alerts(probabilities, threshold=0.75, sessions=2)
        np.testing.assert_array_equal(
            alerts, np.array([False, True, False, False, True, True])
        )

    def test_false_alerts_are_counted_as_episodes_not_active_days(self):
        labels = np.array([0, 0, 0, 1, 1, 0])
        predictions = np.array([False, True, True, False, True, True])

        summary = alert_episode_summary(labels, predictions)

        self.assertEqual(summary["alert_episode_count"], 2)
        self.assertEqual(summary["false_alert_episode_count"], 1)
        self.assertEqual(summary["alert_episode_precision"], 0.5)

    def test_rolling_thresholds_are_ordered_and_leave_warmup_unscored(self):
        labels = np.tile(np.array([0, 0, 1, 0, 1, 0]), 5)
        probabilities = np.where(labels == 1, 0.8, 0.2)
        selection = select_rolling_thresholds(labels, probabilities, splits=3)

        self.assertGreaterEqual(
            selection.action_threshold, selection.watch_threshold
        )
        self.assertEqual(len(selection.fold_thresholds), 3)
        self.assertFalse(selection.evaluation_mask[: len(labels) // 2].any())
        self.assertTrue(selection.evaluation_mask[len(labels) // 2 :].all())


if __name__ == "__main__":
    unittest.main()
