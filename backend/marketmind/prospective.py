from __future__ import annotations

from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
from typing import Any

import numpy as np
import pandas as pd
from sklearn.metrics import (
    average_precision_score,
    brier_score_loss,
    precision_score,
    recall_score,
    roc_auc_score,
)

from marketmind.pipeline import (
    DATA_DIR,
    LABEL_HORIZON,
    REPORT_DIR,
    engineer_features,
    load_aligned_prices,
    make_future_risk_labels,
)
from marketmind.risk_policy import ACTION_PERSISTENCE_SESSIONS, alert_episode_summary

PROTOCOL_VERSION = "1.0.0"
MIN_PROSPECTIVE_OBSERVATIONS = 60
MIN_PROSPECTIVE_POSITIVE_EPISODES = 5
DEFAULT_LEDGER_PATH = REPORT_DIR / "prospective_ledger.jsonl"
DEFAULT_PROSPECTIVE_REPORT_PATH = REPORT_DIR / "prospective_evaluation.json"


def compute_artifact_fingerprint(model_dir: Path) -> str:
    """Compute a deterministic SHA-256 fingerprint across deployed model artifacts."""
    hasher = hashlib.sha256()
    artifact_names = (
        "model_metadata.json",
        "training_config.npz",
        "lstm_risk_model.keras",
        "feature_imputer.pkl",
        "feature_scaler.pkl",
        "hmm_regime_model.pkl",
        "baseline_models.pkl",
    )
    for name in artifact_names:
        path = model_dir / name
        if path.is_file():
            hasher.update(name.encode("utf-8"))
            hasher.update(hashlib.sha256(path.read_bytes()).digest())
    return hasher.hexdigest()


def build_protocol_spec(
    metadata: dict[str, Any], artifact_fingerprint: str
) -> dict[str, Any]:
    lstm_meta = metadata.get("lstm", {})
    return {
        "protocol_version": PROTOCOL_VERSION,
        "frozen_model_version": metadata.get("model_version"),
        "frozen_artifact_fingerprint": artifact_fingerprint,
        "frozen_training_date_utc": metadata.get("training_date_utc"),
        "watch_threshold": float(
            lstm_meta.get("watch_threshold", lstm_meta.get("decision_threshold", 0.0))
        ),
        "action_threshold": float(
            lstm_meta.get("action_threshold", lstm_meta.get("decision_threshold", 0.0))
        ),
        "action_persistence_sessions": int(
            lstm_meta.get("action_persistence_sessions", ACTION_PERSISTENCE_SESSIONS)
        ),
        "label_horizon_sessions": LABEL_HORIZON,
        "minimum_matured_observations": MIN_PROSPECTIVE_OBSERVATIONS,
        "minimum_positive_observations": MIN_PROSPECTIVE_POSITIVE_EPISODES,
        "rules": [
            "Model artifacts and thresholds are frozen by SHA-256 fingerprint before collecting forward signals; no hyperparameter or threshold updates are allowed on the prospective window.",
            "Each signal must be appended to the ledger before the 10-session target window concludes (recorded_at_utc date <= signal_date).",
            "Ledger rows are append-only per (artifact_fingerprint, signal_date); duplicate or backdated submissions are rejected from prospective scoring.",
            "Matured evaluation uses only realized NIFTY close-to-close outcomes whose full 10-session horizon has elapsed.",
        ],
    }


def record_prospective_prediction(
    *,
    ledger_path: Path,
    signal_date: str,
    risk_probability: float,
    watch_threshold: float,
    action_threshold: float,
    action_confirmed: bool,
    risk_tier: str,
    regime: str,
    regime_confidence: float,
    artifact_fingerprint: str,
    model_version: str,
    recorded_at_utc: datetime | None = None,
) -> dict[str, Any]:
    """Append a strictly forward-stamped frozen prediction to the JSONL ledger."""
    now_utc = recorded_at_utc or datetime.now(timezone.utc)
    if now_utc.tzinfo is None:
        now_utc = now_utc.replace(tzinfo=timezone.utc)

    parsed_signal_date = pd.Timestamp(signal_date).date()
    # Allow recording on the signal session date (e.g., after market close) or earlier,
    # never days later after future horizon returns are already observed.
    if now_utc.date() > parsed_signal_date:
        raise ValueError(
            f"Cannot record prospective prediction for {signal_date} on {now_utc.date().isoformat()}; "
            "prospective ledger entries must be logged on or before the signal date."
        )
    if not np.isfinite(risk_probability) or not 0.0 <= risk_probability <= 1.0:
        raise ValueError("risk_probability must be a finite value between 0 and 1.")
    if not np.isfinite(regime_confidence) or not 0.0 <= regime_confidence <= 1.0:
        raise ValueError("regime_confidence must be a finite value between 0 and 1.")

    ledger_path.parent.mkdir(parents=True, exist_ok=True)
    if ledger_path.is_file():
        for raw_line in ledger_path.read_text(encoding="utf-8").splitlines():
            if not raw_line.strip():
                continue
            existing = json.loads(raw_line)
            if (
                existing.get("artifact_fingerprint") == artifact_fingerprint
                and existing.get("signal_date") == parsed_signal_date.isoformat()
            ):
                raise ValueError(
                    f"Prospective ledger already has a frozen entry for {parsed_signal_date.isoformat()}."
                )

    entry = {
        "protocol_version": PROTOCOL_VERSION,
        "artifact_fingerprint": artifact_fingerprint,
        "model_version": model_version,
        "signal_date": parsed_signal_date.isoformat(),
        "recorded_at_utc": now_utc.isoformat(),
        "causal_forward_verified": True,
        "risk_probability": float(risk_probability),
        "watch_threshold": float(watch_threshold),
        "action_threshold": float(action_threshold),
        "action_confirmed": bool(action_confirmed),
        "risk_tier": risk_tier,
        "regime": regime,
        "regime_confidence": float(regime_confidence),
    }
    with ledger_path.open("a", encoding="utf-8") as handle:
        handle.write(json.dumps(entry, separators=(",", ":")) + "\n")
    return entry


def evaluate_prospective_ledger(
    *,
    ledger_path: Path,
    prices: pd.DataFrame,
    metadata: dict[str, Any],
    artifact_fingerprint: str,
) -> dict[str, Any]:
    """Evaluate matured forward-only predictions against realized NIFTY labels without fabricating missing samples."""
    protocol = build_protocol_spec(metadata, artifact_fingerprint)
    if not ledger_path.is_file():
        return {
            "status": "not_yet_collected",
            "protocol": protocol,
            "matured_observations": 0,
            "pending_observations": 0,
            "rejected_backdated_entries": 0,
            "sufficient_sample": False,
            "metrics": None,
            "note": (
                "No frozen forward-only prediction ledger has been collected yet. "
                "Reported 2021-2026 metrics remain post-hoc historical evaluation only."
            ),
        }

    records: list[dict[str, Any]] = []
    rejected_backdated = 0
    for line in ledger_path.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        item = json.loads(line)
        if item.get("artifact_fingerprint") != artifact_fingerprint:
            continue
        try:
            sig_date = pd.Timestamp(item["signal_date"]).date()
            rec_dt = datetime.fromisoformat(item["recorded_at_utc"])
        except (KeyError, ValueError):
            rejected_backdated += 1
            continue
        if rec_dt.date() > sig_date:
            rejected_backdated += 1
            continue
        records.append(item)

    if not records:
        return {
            "status": "not_yet_collected",
            "protocol": protocol,
            "matured_observations": 0,
            "pending_observations": 0,
            "rejected_backdated_entries": rejected_backdated,
            "sufficient_sample": False,
            "metrics": None,
            "note": "No valid forward-only ledger entries match the currently deployed frozen artifact fingerprint.",
        }

    features = engineer_features(prices)
    labeled = make_future_risk_labels(prices, features)

    matured_rows: list[dict[str, Any]] = []
    pending = 0
    for item in sorted(records, key=lambda r: r["signal_date"]):
        ts = pd.Timestamp(item["signal_date"])
        if ts not in labeled.index or pd.isna(labeled.loc[ts, "elevated_risk"]):
            pending += 1
            continue
        matured_rows.append(
            {
                **item,
                "actual_elevated_risk": int(labeled.loc[ts, "elevated_risk"]),
            }
        )

    if not matured_rows:
        return {
            "status": "collecting_pending_horizon",
            "protocol": protocol,
            "matured_observations": 0,
            "pending_observations": pending,
            "rejected_backdated_entries": rejected_backdated,
            "sufficient_sample": False,
            "metrics": None,
            "note": (
                f"{pending} forward prediction(s) recorded, awaiting completion of the "
                f"{LABEL_HORIZON}-session evaluation horizon."
            ),
        }

    labels = np.array([row["actual_elevated_risk"] for row in matured_rows], dtype="int32")
    probs = np.array([float(row["risk_probability"]) for row in matured_rows], dtype="float64")
    watch_preds = np.array(
        [float(row["risk_probability"]) >= float(row["watch_threshold"]) for row in matured_rows],
        dtype=bool,
    )
    action_preds = np.array([bool(row["action_confirmed"]) for row in matured_rows], dtype=bool)
    positive_count = int(labels.sum())
    sufficient = (
        len(matured_rows) >= MIN_PROSPECTIVE_OBSERVATIONS
        and positive_count >= MIN_PROSPECTIVE_POSITIVE_EPISODES
    )

    roc_auc = (
        float(roc_auc_score(labels, probs)) if len(np.unique(labels)) > 1 else None
    )
    pr_auc = float(average_precision_score(labels, probs)) if positive_count > 0 else None

    return {
        "status": "evaluated" if sufficient else "collecting_insufficient_sample",
        "protocol": protocol,
        "window_start": matured_rows[0]["signal_date"],
        "window_end": matured_rows[-1]["signal_date"],
        "matured_observations": len(matured_rows),
        "pending_observations": pending,
        "positive_observations": positive_count,
        "rejected_backdated_entries": rejected_backdated,
        "sufficient_sample": sufficient,
        "metrics": {
            "brier_score": float(brier_score_loss(labels, probs)),
            "roc_auc": roc_auc,
            "pr_auc": pr_auc,
            "watch": {
                "precision": float(precision_score(labels, watch_preds, zero_division=0)),
                "recall": float(recall_score(labels, watch_preds, zero_division=0)),
                **alert_episode_summary(labels, watch_preds),
            },
            "action": {
                "precision": float(precision_score(labels, action_preds, zero_division=0)),
                "recall": float(recall_score(labels, action_preds, zero_division=0)),
                **alert_episode_summary(labels, action_preds),
            },
        },
        "note": (
            "Prospective sample meets minimum frozen evaluation thresholds."
            if sufficient
            else f"Preliminary prospective readout only ({len(matured_rows)}/{MIN_PROSPECTIVE_OBSERVATIONS} observations, "
            f"{positive_count}/{MIN_PROSPECTIVE_POSITIVE_EPISODES} elevated-risk events)."
        ),
    }


def run_prospective_cli(
    *,
    model_dir: Path,
    data_dir: Path = DATA_DIR,
    ledger_path: Path = DEFAULT_LEDGER_PATH,
    report_path: Path = DEFAULT_PROSPECTIVE_REPORT_PATH,
    record_current: bool = False,
) -> dict[str, Any]:
    from marketmind.inference import ModelService

    service = ModelService(model_dir=model_dir, data_dir=data_dir, data_mode="local")
    if record_current:
        snap = service.snapshot()
        record_prospective_prediction(
            ledger_path=ledger_path,
            signal_date=snap["date"].date().isoformat(),
            risk_probability=snap["risk_probability"],
            watch_threshold=snap["risk_threshold"],
            action_threshold=snap["action_threshold"],
            action_confirmed=snap["action_confirmed"],
            risk_tier=snap["risk_tier"],
            regime=snap["regime"],
            regime_confidence=snap["regime_confidence"],
            artifact_fingerprint=service.artifact_fingerprint,
            model_version=str(service.metadata.get("model_version", "unknown")),
        )
    prices = load_aligned_prices(data_dir)
    report = evaluate_prospective_ledger(
        ledger_path=ledger_path,
        prices=prices,
        metadata=service.metadata,
        artifact_fingerprint=service.artifact_fingerprint,
    )
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report
