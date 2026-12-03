from __future__ import annotations

from dataclasses import dataclass

import numpy as np
from sklearn.metrics import precision_recall_curve


WATCH_BETA = 2.0
ACTION_BETA = 0.5
ACTION_PERSISTENCE_SESSIONS = 2
ROLLING_VALIDATION_SPLITS = 3


@dataclass(frozen=True)
class RollingThresholdSelection:
    watch_threshold: float
    action_threshold: float
    evaluation_mask: np.ndarray
    watch_predictions: np.ndarray
    action_predictions: np.ndarray
    fold_thresholds: list[dict[str, float]]


def select_fbeta_threshold(
    labels: np.ndarray, probabilities: np.ndarray, beta: float
) -> float:
    labels = np.asarray(labels, dtype="int32")
    probabilities = np.asarray(probabilities, dtype="float64")
    if labels.ndim != 1 or probabilities.ndim != 1 or len(labels) != len(probabilities):
        raise ValueError("Labels and probabilities must be aligned one-dimensional arrays.")
    if len(labels) == 0 or len(np.unique(labels)) < 2:
        raise ValueError("Threshold selection requires both target classes.")
    if not np.isfinite(probabilities).all() or np.any(
        (probabilities < 0) | (probabilities > 1)
    ):
        raise ValueError("Probabilities must be finite values between zero and one.")
    if beta <= 0:
        raise ValueError("beta must be greater than zero.")

    precision, recall, thresholds = precision_recall_curve(labels, probabilities)
    if len(thresholds) == 0:
        raise ValueError("Threshold selection requires at least two probability values.")
    beta_squared = beta**2
    f_beta = (
        (1 + beta_squared) * precision[:-1] * recall[:-1]
        / (beta_squared * precision[:-1] + recall[:-1] + 1e-12)
    )
    best = np.flatnonzero(np.isclose(f_beta, f_beta.max()))
    return float(thresholds[best[-1]])


def persistent_alerts(
    probabilities: np.ndarray,
    threshold: float,
    sessions: int = ACTION_PERSISTENCE_SESSIONS,
) -> np.ndarray:
    probabilities = np.asarray(probabilities, dtype="float64")
    if probabilities.ndim != 1:
        raise ValueError("Probabilities must be a one-dimensional array.")
    if not np.isfinite(probabilities).all() or np.any(
        (probabilities < 0) | (probabilities > 1)
    ):
        raise ValueError("Probabilities must be finite values between zero and one.")
    if not 0 <= threshold <= 1:
        raise ValueError("threshold must be between zero and one.")
    if sessions < 1:
        raise ValueError("sessions must be at least one.")

    above_threshold = probabilities >= threshold
    alerts = np.zeros(len(probabilities), dtype=bool)
    for index in range(sessions - 1, len(probabilities)):
        alerts[index] = above_threshold[index - sessions + 1 : index + 1].all()
    return alerts


def alert_episode_summary(
    labels: np.ndarray, predictions: np.ndarray
) -> dict[str, int | float]:
    labels = np.asarray(labels, dtype="int32")
    predictions = np.asarray(predictions, dtype=bool)
    if labels.ndim != 1 or predictions.ndim != 1 or len(labels) != len(predictions):
        raise ValueError("Labels and predictions must be aligned one-dimensional arrays.")

    episode_count = 0
    hit_episode_count = 0
    start: int | None = None
    for index, active in enumerate(predictions):
        if active and start is None:
            start = index
        if start is not None and (not active or index == len(predictions) - 1):
            end = index - 1 if not active else index
            episode_count += 1
            hit_episode_count += int(bool(labels[start : end + 1].any()))
            start = None

    false_episode_count = episode_count - hit_episode_count
    return {
        "alert_episode_count": episode_count,
        "false_alert_episode_count": false_episode_count,
        "alert_episode_precision": (
            hit_episode_count / episode_count if episode_count else 0.0
        ),
    }


def select_rolling_thresholds(
    labels: np.ndarray,
    probabilities: np.ndarray,
    splits: int = ROLLING_VALIDATION_SPLITS,
) -> RollingThresholdSelection:
    labels = np.asarray(labels, dtype="int32")
    probabilities = np.asarray(probabilities, dtype="float64")
    if labels.ndim != 1 or probabilities.ndim != 1 or len(labels) != len(probabilities):
        raise ValueError("Labels and probabilities must be aligned one-dimensional arrays.")
    if splits < 1:
        raise ValueError("splits must be at least one.")
    if len(labels) < splits * 2 + 2:
        raise ValueError("Validation data is too small for rolling threshold selection.")

    first_evaluation_index = len(labels) // 2
    evaluation_blocks = np.array_split(
        np.arange(first_evaluation_index, len(labels)), splits
    )
    evaluation_mask = np.zeros(len(labels), dtype=bool)
    watch_predictions = np.zeros(len(labels), dtype=bool)
    action_predictions = np.zeros(len(labels), dtype=bool)
    fold_thresholds: list[dict[str, float]] = []

    for block in evaluation_blocks:
        if len(block) == 0:
            continue
        prefix_end = int(block[0])
        prefix_labels = labels[:prefix_end]
        prefix_probabilities = probabilities[:prefix_end]
        watch_threshold = select_fbeta_threshold(
            prefix_labels, prefix_probabilities, WATCH_BETA
        )
        action_threshold = max(
            watch_threshold,
            select_fbeta_threshold(
                prefix_labels, prefix_probabilities, ACTION_BETA
            ),
        )
        fold_probabilities = probabilities[block]
        evaluation_mask[block] = True
        watch_predictions[block] = fold_probabilities >= watch_threshold
        action_predictions[block] = persistent_alerts(
            fold_probabilities, action_threshold
        )
        fold_thresholds.append(
            {
                "watch_threshold": watch_threshold,
                "action_threshold": action_threshold,
            }
        )

    if not fold_thresholds:
        raise ValueError("Rolling threshold selection produced no evaluation folds.")
    watch_threshold = float(
        np.median([fold["watch_threshold"] for fold in fold_thresholds])
    )
    action_threshold = max(
        watch_threshold,
        float(np.median([fold["action_threshold"] for fold in fold_thresholds])),
    )
    return RollingThresholdSelection(
        watch_threshold=watch_threshold,
        action_threshold=action_threshold,
        evaluation_mask=evaluation_mask,
        watch_predictions=watch_predictions,
        action_predictions=action_predictions,
        fold_thresholds=fold_thresholds,
    )
