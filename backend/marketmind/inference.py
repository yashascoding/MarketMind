from __future__ import annotations

from datetime import datetime, timezone
import json
import math
from pathlib import Path
from typing import Any, Callable

import joblib
import numpy as np
import pandas as pd
from sklearn.calibration import calibration_curve
from tensorflow import keras

from marketmind.gemini import GeminiFlashClient, GeminiFlashError
from marketmind.live_data import (
    DEFAULT_LIVE_MAX_AGE_DAYS,
    DEFAULT_LIVE_TIMEOUT_SECONDS,
    LIVE_CACHE_SECONDS,
    LOCAL_ONLY_ASSETS,
    LiveMarketDataError,
    YAHOO_TICKERS,
    YahooFinanceDataProvider,
)
from marketmind.pipeline import (
    ASSET_FILES,
    DATA_DIR,
    FEATURE_COLUMNS,
    HMM_FEATURE_COLUMNS,
    engineer_features,
    load_aligned_prices,
)
from marketmind.portfolio import allocation_response, choose_allocation
from marketmind.prospective import (
    DEFAULT_LEDGER_PATH,
    build_protocol_spec,
    compute_artifact_fingerprint,
    evaluate_prospective_ledger,
)
from marketmind.regimes import causal_hmm_filter
from marketmind.risk_policy import persistent_alerts

ROOT = Path(__file__).resolve().parents[1]
MODEL_DIR = ROOT / "models"
REPORT_DIR = ROOT / "reports"
BASELINE_ALLOCATION = {"nifty50": 60.0, "gold": 20.0, "bonds": 20.0}
MAX_HISTORY_DAYS = 365
CALIBRATION_STATUS = "uncalibrated_research_score"
EVALUATION_STATUS = "post_hoc_historical_backtest_only"


def _compute_calibration_summary(
    predictions_path: Path, fallback_brier: float | None = None
) -> dict[str, Any]:
    if not predictions_path.is_file():
        return {
            "is_calibrated": False,
            "calibration_method": "none_class_weighted_sigmoid",
            "brier_score": fallback_brier,
            "bins": [],
            "sample_count": 0,
            "note": "Sigmoid scores from class-weighted training are uncalibrated.",
        }

    saved = pd.read_csv(predictions_path)
    if (
        saved.empty
        or "actual_elevated_risk" not in saved.columns
        or "risk_probability" not in saved.columns
    ):
        return {
            "is_calibrated": False,
            "calibration_method": "none_class_weighted_sigmoid",
            "brier_score": fallback_brier,
            "bins": [],
            "sample_count": 0,
            "note": "Test prediction table missing calibration columns.",
        }

    labels = pd.to_numeric(saved["actual_elevated_risk"], errors="coerce")
    probs = pd.to_numeric(saved["risk_probability"], errors="coerce")
    valid = labels.notna() & probs.notna()
    y = labels.loc[valid].to_numpy(dtype="int32")
    p = np.clip(probs.loc[valid].to_numpy(dtype="float64"), 0.0, 1.0)
    brier = float(np.mean((p - y) ** 2)) if len(y) else fallback_brier

    bins: list[dict[str, float]] = []
    if len(y) >= 10 and len(np.unique(y)) > 1:
        observed, predicted = calibration_curve(
            y, p, n_bins=min(5, len(y) // 2), strategy="quantile"
        )
        bins = [
            {
                "mean_predicted_score": float(pred),
                "observed_event_rate": float(obs),
            }
            for pred, obs in zip(predicted, observed)
        ]

    return {
        "is_calibrated": False,
        "calibration_method": "none_class_weighted_sigmoid",
        "brier_score": brier,
        "bins": bins,
        "sample_count": int(len(y)),
        "note": "Class-weighted training intentionally shifts scores above base rates; treat as uncalibrated stress rankings.",
    }


class ModelService:
    def __init__(
        self,
        model_dir: Path = MODEL_DIR,
        data_dir: Path = DATA_DIR,
        report_dir: Path = REPORT_DIR,
        data_mode: str = "local",
        gemini_client: GeminiFlashClient | None = None,
        live_timeout_seconds: float = DEFAULT_LIVE_TIMEOUT_SECONDS,
        live_max_age_days: int = DEFAULT_LIVE_MAX_AGE_DAYS,
        live_cache_seconds: int = LIVE_CACHE_SECONDS,
        gemini_timeout_seconds: float = 15.0,
        prospective_ledger_path: Path | None = None,
        now_fn: Callable[[], datetime] | None = None,
    ):
        if data_mode not in {"local", "live"}:
            raise ValueError("Data mode must be either 'local' or 'live'.")
        metadata_path = model_dir / "model_metadata.json"
        required = (
            metadata_path,
            model_dir / "lstm_risk_model.keras",
            model_dir / "feature_imputer.pkl",
            model_dir / "feature_scaler.pkl",
            model_dir / "hmm_regime_model.pkl",
            model_dir / "baseline_models.pkl",
        )
        missing = [path.name for path in required if not path.is_file()]
        if missing:
            raise FileNotFoundError(
                "Trained model artifacts are missing. Run `python -m marketmind.train` first. "
                f"Missing: {', '.join(missing)}"
            )

        self.model_dir = model_dir
        self.data_dir = data_dir
        self.report_dir = report_dir
        self.data_mode = data_mode
        self.live_max_age_days = max(1, int(live_max_age_days))
        self._now_fn = now_fn or (lambda: datetime.now(timezone.utc))
        self.prospective_ledger_path = (
            prospective_ledger_path or (report_dir / DEFAULT_LEDGER_PATH.name)
        )

        self.metadata = json.loads(metadata_path.read_text(encoding="utf-8"))
        self._validate_metadata_and_artifacts(model_dir)

        self.lstm = keras.models.load_model(model_dir / "lstm_risk_model.keras")
        self.feature_imputer = joblib.load(model_dir / "feature_imputer.pkl")
        self.feature_scaler = joblib.load(model_dir / "feature_scaler.pkl")
        hmm_bundle = joblib.load(model_dir / "hmm_regime_model.pkl")
        self.hmm = hmm_bundle["model"]
        self.hmm_scaler = hmm_bundle["scaler"]
        self.state_names = {
            int(k): str(v) for k, v in hmm_bundle["state_names"].items()
        }
        self.baseline_bundle = joblib.load(model_dir / "baseline_models.pkl")

        self.sequence_length = int(self.metadata["lstm"]["sequence_length"])
        self.risk_threshold = float(
            self.metadata["lstm"].get(
                "watch_threshold", self.metadata["lstm"]["decision_threshold"]
            )
        )
        self.action_threshold = float(
            self.metadata["lstm"].get("action_threshold", self.risk_threshold)
        )
        self.action_persistence_sessions = int(
            self.metadata["lstm"].get("action_persistence_sessions", 2)
        )
        self._validate_loaded_components(hmm_bundle)

        self.artifact_fingerprint = compute_artifact_fingerprint(model_dir)
        self.live_data_provider = (
            YahooFinanceDataProvider(
                data_dir=data_dir,
                cache_seconds=live_cache_seconds,
                timeout_seconds=live_timeout_seconds,
                max_age_days=live_max_age_days,
                now_fn=self._now_fn,
            )
            if data_mode == "live"
            else None
        )
        self.gemini_client = gemini_client or GeminiFlashClient(
            timeout_seconds=gemini_timeout_seconds
        )

    def _validate_metadata_and_artifacts(self, model_dir: Path) -> None:
        if self.metadata.get("features") != FEATURE_COLUMNS:
            raise ValueError(
                "Model metadata feature schema does not match pipeline FEATURE_COLUMNS."
            )
        if self.metadata.get("hmm_features") != HMM_FEATURE_COLUMNS:
            raise ValueError(
                "Model metadata HMM feature schema does not match pipeline HMM_FEATURE_COLUMNS."
            )

        feature_columns_path = model_dir / "feature_columns.json"
        if feature_columns_path.is_file():
            fc_payload = json.loads(feature_columns_path.read_text(encoding="utf-8"))
            if fc_payload.get("lstm_features") != FEATURE_COLUMNS:
                raise ValueError("feature_columns.json LSTM features mismatch pipeline.")
            if fc_payload.get("hmm_features") != HMM_FEATURE_COLUMNS:
                raise ValueError("feature_columns.json HMM features mismatch pipeline.")

        npz_path = model_dir / "training_config.npz"
        if npz_path.is_file():
            with np.load(npz_path, allow_pickle=False) as cfg:
                if int(cfg["sequence_length"]) != int(
                    self.metadata["lstm"]["sequence_length"]
                ):
                    raise ValueError(
                        "training_config.npz sequence_length disagrees with model_metadata.json."
                    )
                if "features" in cfg and list(cfg["features"]) != FEATURE_COLUMNS:
                    raise ValueError(
                        "training_config.npz features disagree with pipeline FEATURE_COLUMNS."
                    )

    def _validate_loaded_components(self, hmm_bundle: dict[str, Any]) -> None:
        if self.sequence_length < 1:
            raise ValueError("LSTM sequence_length must be at least 1.")
        if self.action_persistence_sessions < 1:
            raise ValueError("Action alert persistence must be at least one session.")
        for label, value in (
            ("watch_threshold", self.risk_threshold),
            ("action_threshold", self.action_threshold),
        ):
            if not math.isfinite(value) or not 0.0 <= value <= 1.0:
                raise ValueError(f"Model {label} must be finite and within [0, 1].")
        if self.action_threshold < self.risk_threshold:
            raise ValueError("action_threshold must be >= watch_threshold.")

        if hmm_bundle.get("features") != HMM_FEATURE_COLUMNS:
            raise ValueError("HMM artifact features do not match HMM_FEATURE_COLUMNS.")
        if set(self.state_names.values()) != {"Calm", "Volatile", "Bearish"}:
            raise ValueError("HMM state_names must map to Calm, Volatile, and Bearish.")

        input_shape = getattr(self.lstm, "input_shape", None)
        expected_width = getattr(self.feature_scaler, "n_features_in_", None)
        if not isinstance(input_shape, tuple) or len(input_shape) != 3:
            raise ValueError("Loaded LSTM model has an unexpected input tensor rank.")
        if input_shape[1] != self.sequence_length:
            raise ValueError(
                f"LSTM input sequence length {input_shape[1]} mismatches metadata {self.sequence_length}."
            )
        if expected_width is not None and input_shape[2] != expected_width:
            raise ValueError(
                f"LSTM feature width {input_shape[2]} mismatches scaler width {expected_width}."
            )
        imputer_width = getattr(self.feature_imputer, "n_features_in_", None)
        if imputer_width is not None and imputer_width != len(FEATURE_COLUMNS):
            raise ValueError(
                f"Feature imputer expects {imputer_width} inputs, pipeline defines {len(FEATURE_COLUMNS)}."
            )

    def _load_prices(self) -> pd.DataFrame:
        if self.live_data_provider is not None:
            return self.live_data_provider.load_prices()
        return load_aligned_prices(self.data_dir)

    def _local_data_status(self, prices: pd.DataFrame) -> dict[str, Any]:
        master_date = prices.index[-1].date()
        age_days = max(0, (self._now_fn().date() - master_date).days)
        is_stale = age_days > self.live_max_age_days
        asset_as_of = {
            asset: (
                prices[asset].last_valid_index().date().isoformat()
                if prices[asset].notna().any()
                else None
            )
            for asset in ASSET_FILES
        }
        stale_assets = [
            asset
            for asset in ASSET_FILES
            if asset != "gilt_fund" and pd.isna(prices.iloc[-1][asset])
        ]
        return {
            "mode": "local",
            "provider": "local CSV history",
            "state": "ready",
            "freshness_status": "stale_local_snapshot" if is_stale else "local_snapshot",
            "is_stale": is_stale,
            "age_days": age_days,
            "max_age_days": self.live_max_age_days,
            "updated_at_utc": self._now_fn().isoformat(),
            "model_as_of": master_date.isoformat(),
            "provider_as_of": master_date.isoformat(),
            "asset_as_of": asset_as_of,
            "live_assets": sorted(YAHOO_TICKERS),
            "local_only_assets": sorted(ASSET_FILES),
            "local_only_as_of": {
                asset: asset_as_of.get(asset) for asset in LOCAL_ONLY_ASSETS
            },
            "stale_assets": stale_assets,
            "failure_reason": None,
            "persistence": "local source CSV files",
        }

    def _provenance_fields(self, market_data: dict[str, Any]) -> dict[str, Any]:
        return {
            "model_version": str(self.metadata.get("model_version", "unknown")),
            "training_date_utc": self.metadata.get("training_date_utc"),
            "artifact_fingerprint": self.artifact_fingerprint,
            "data_as_of": market_data.get("model_as_of"),
            "data_freshness": {
                "mode": market_data.get("mode"),
                "state": market_data.get("state"),
                "freshness_status": market_data.get("freshness_status"),
                "is_stale": market_data.get("is_stale"),
                "age_days": market_data.get("age_days"),
                "source_status": market_data.get("state"),
                "failure_reason": market_data.get("failure_reason"),
            },
            "calibration_status": CALIBRATION_STATUS,
            "evaluation_status": EVALUATION_STATUS,
        }

    def data_status(self) -> dict[str, Any]:
        if self.live_data_provider is not None:
            self.live_data_provider.load_prices()
            status_payload = self.live_data_provider.status
        else:
            prices = load_aligned_prices(self.data_dir)
            status_payload = self._local_data_status(prices)
        return {
            **status_payload,
            "model_version": str(self.metadata.get("model_version", "unknown")),
            "artifact_fingerprint": self.artifact_fingerprint,
        }

    def readiness_check(self) -> dict[str, Any]:
        if self.live_data_provider is not None:
            try:
                self.live_data_provider.load_prices()
                status = self.live_data_provider.status
                return {
                    "ready": True,
                    "data_mode": "live",
                    "data_state": status.get("state"),
                    "model_as_of": status.get("model_as_of"),
                    "model_version": str(self.metadata.get("model_version", "unknown")),
                }
            except LiveMarketDataError as error:
                return {
                    "ready": False,
                    "data_mode": "live",
                    "data_state": "unavailable",
                    "failure_reason": str(error),
                    "model_version": str(self.metadata.get("model_version", "unknown")),
                }

        prices = load_aligned_prices(self.data_dir)
        return {
            "ready": not prices.empty,
            "data_mode": "local",
            "data_state": "ready",
            "model_as_of": prices.index[-1].date().isoformat(),
            "model_version": str(self.metadata.get("model_version", "unknown")),
        }

    def snapshot(self) -> dict[str, Any]:
        prices = self._load_prices()
        features = engineer_features(prices)
        minimum_history = (
            self.sequence_length + self.action_persistence_sessions - 1
        )
        if len(features) < minimum_history:
            raise ValueError(
                "Not enough recent observations to evaluate the sustained risk alert."
            )

        scaled_features = self.feature_scaler.transform(
            self.feature_imputer.transform(features[FEATURE_COLUMNS])
        ).astype("float32")
        if not np.isfinite(scaled_features).all():
            raise ValueError("Preprocessed model features contain non-finite values.")

        recent_positions = list(
            range(len(features) - self.action_persistence_sessions, len(features))
        )
        recent_sequences = np.stack(
            [
                scaled_features[index - self.sequence_length + 1 : index + 1]
                for index in recent_positions
            ]
        )
        recent_probabilities = self.lstm.predict(
            recent_sequences, verbose=0
        ).reshape(-1)
        if not np.isfinite(recent_probabilities).all():
            raise ValueError("LSTM model produced non-finite risk predictions.")
        risk_probability = float(recent_probabilities[-1])
        if not 0.0 <= risk_probability <= 1.0:
            raise ValueError("LSTM risk probability is out of valid [0, 1] bounds.")

        hmm_features = features[HMM_FEATURE_COLUMNS].dropna()
        if hmm_features.empty or hmm_features.index[-1] != features.index[-1]:
            raise ValueError(
                "Latest observation is missing required HMM regime features."
            )
        hmm_input = self.hmm_scaler.transform(
            hmm_features.to_numpy(dtype="float64")
        )
        regime_probabilities = causal_hmm_filter(self.hmm, hmm_input)[-1]
        if not np.isfinite(regime_probabilities).all():
            raise ValueError("HMM filter produced non-finite regime probabilities.")
        state = int(regime_probabilities.argmax())
        regime = self.state_names[state]
        regime_confidence = float(regime_probabilities[state])
        date = features.index[-1]

        action_confirmed = bool(
            persistent_alerts(
                recent_probabilities,
                self.action_threshold,
                self.action_persistence_sessions,
            )[-1]
        )
        history, history_provenance = self._risk_history(features, scaled_features)
        risk_tier = (
            "Action"
            if action_confirmed
            else "Watch"
            if risk_probability >= self.risk_threshold
            else "Normal"
        )
        market_data = (
            self.live_data_provider.status
            if self.live_data_provider is not None
            else self._local_data_status(prices)
        )
        return {
            "date": date,
            "risk_probability": risk_probability,
            "risk_threshold": self.risk_threshold,
            "action_threshold": self.action_threshold,
            "action_confirmed": action_confirmed,
            "risk_tier": risk_tier,
            "risk_level": "Elevated" if risk_tier != "Normal" else "Normal",
            "regime": regime,
            "regime_confidence": regime_confidence,
            "regime_probabilities": {
                self.state_names[int(index)]: float(value)
                for index, value in enumerate(regime_probabilities)
            },
            "market_data": market_data,
            "history": history,
            "history_provenance": history_provenance,
        }

    def _risk_history(
        self, features: pd.DataFrame, scaled_features: np.ndarray
    ) -> tuple[list[dict[str, Any]], str]:
        path = self.report_dir / "test_predictions.csv"
        entries: dict[pd.Timestamp, tuple[float, str]] = {}
        if path.is_file():
            saved = pd.read_csv(path, parse_dates=["date"])
            for row in saved.itertuples(index=False):
                prob = float(row.risk_probability)
                if math.isfinite(prob):
                    entries[pd.Timestamp(row.date)] = (
                        prob,
                        "historical_eval_pre_refit",
                    )

        latest_feature_date = features.index[-1]
        start = latest_feature_date - pd.Timedelta(days=MAX_HISTORY_DAYS)
        last_saved = max(entries) if entries else None
        cutoff_for_live_scoring = max(start, last_saved) if last_saved else start
        new_dates = [
            (index, date)
            for index, date in enumerate(features.index)
            if (
                (last_saved is None and date >= start)
                or (last_saved is not None and date > cutoff_for_live_scoring)
            )
            and index >= self.sequence_length - 1
        ]
        if new_dates:
            sequences = np.stack(
                [
                    scaled_features[index - self.sequence_length + 1 : index + 1]
                    for index, _ in new_dates
                ]
            )
            probabilities = self.lstm.predict(sequences, verbose=0).reshape(-1)
            for (_, date), probability in zip(new_dates, probabilities):
                prob = float(probability)
                if math.isfinite(prob):
                    entries[date] = (prob, "deployment_refit_inference")

        series = [
            {
                "timestamp": int(date.replace(tzinfo=timezone.utc).timestamp() * 1000),
                "probability": probability * 100,
                "source": source,
            }
            for date, (probability, source) in sorted(entries.items())
            if date >= start
        ]
        provenance = (
            "Combines pre-refit historical test predictions through the test end date "
            "with post-refit deployment inference on subsequent sessions."
            if any(p["source"] == "historical_eval_pre_refit" for p in series)
            else "Computed from the deployed refit LSTM artifact over the trailing 365-day window."
        )
        return series, provenance

    def risk_response(self) -> dict[str, Any]:
        result = self.snapshot()
        ai_explanation = None
        ai_explanation_error = None
        if self.gemini_client.configured:
            signal = {
                "date": result["date"].date().isoformat(),
                "risk_probability_percent": round(
                    result["risk_probability"] * 100, 2
                ),
                "risk_tier": result["risk_tier"],
                "watch_threshold_percent": round(
                    result["risk_threshold"] * 100, 2
                ),
                "action_threshold_percent": round(
                    result["action_threshold"] * 100, 2
                ),
                "action_confirmed": result["action_confirmed"],
                "regime": result["regime"],
                "regime_confidence_percent": round(
                    result["regime_confidence"] * 100, 2
                ),
                "regime_probabilities": result["regime_probabilities"],
            }
            try:
                ai_explanation = self.gemini_client.explain_market_signal(signal)
            except GeminiFlashError as error:
                ai_explanation_error = str(error)

        response = {
            **self._provenance_fields(result["market_data"]),
            "risk_probability": result["risk_probability"] * 100,
            "risk_threshold": result["risk_threshold"] * 100,
            "risk_watch_threshold": result["risk_threshold"] * 100,
            "risk_action_threshold": result["action_threshold"] * 100,
            "risk_level": result["risk_level"],
            "risk_tier": result["risk_tier"],
            "risk_action_confirmed": result["action_confirmed"],
            "sequence_length": self.sequence_length,
            "action_persistence_sessions": self.action_persistence_sessions,
            "explanation": (
                f"Estimated uncalibrated risk score for a NIFTY 50 10-session future drawdown of at "
                f"least 5% or annualized realized volatility of at least 30%. "
                f"Watch threshold: {result['risk_threshold']:.1%}; action threshold: "
                f"{result['action_threshold']:.1%} for "
                f"{self.action_persistence_sessions} consecutive sessions. "
                "The class-weighted sigmoid score is not a calibrated probability; this is a research estimate, not financial advice."
            ),
            "timestamp": result["date"].date().isoformat(),
            "market_data": result["market_data"],
            "history": result["history"],
            "history_provenance": result["history_provenance"],
            "ai_explanation": ai_explanation,
            "ai_explanation_status": (
                "not_configured"
                if not self.gemini_client.configured
                else "ready"
                if ai_explanation is not None
                else "unavailable"
            ),
            "ai_explanation_error": ai_explanation_error,
            "disclaimer": "Research prototype only; uncalibrated model estimate, not personalized financial advice or a return guarantee.",
        }
        return response

    def regime_response(self) -> dict[str, Any]:
        result = self.snapshot()
        return {
            **self._provenance_fields(result["market_data"]),
            "regime": result["regime"],
            "confidence": result["regime_confidence"] * 100,
            "description": (
                f"Three-state diagonal Gaussian HMM; states mapped using training-period "
                f"NIFTY returns and volatility. Current causal filtered posterior share "
                f"is {result['regime_confidence']:.1%}."
            ),
            "timestamp": result["date"].date().isoformat(),
            "probabilities": result["regime_probabilities"],
            "transition_probabilities": self.metadata.get("hmm", {}).get(
                "transition_probabilities", {}
            ),
            "market_data": result["market_data"],
            "disclaimer": "Research prototype only; regime states summarize historical statistical clustering, not investment advice.",
        }

    def portfolio_response(
        self, current: dict[str, float] | None = None
    ) -> dict[str, Any]:
        result = self.snapshot()
        strategy, suggested, explanation = choose_allocation(
            result["risk_probability"],
            result["risk_threshold"],
            result["regime"],
            result["regime_confidence"],
            result["action_confirmed"],
        )
        source = current or BASELINE_ALLOCATION
        response = allocation_response(source, suggested, explanation, strategy)
        response.update(
            {
                **self._provenance_fields(result["market_data"]),
                "risk_probability": result["risk_probability"] * 100,
                "risk_level": result["risk_level"],
                "risk_tier": result["risk_tier"],
                "risk_action_confirmed": result["action_confirmed"],
                "risk_watch_threshold": result["risk_threshold"] * 100,
                "risk_action_threshold": result["action_threshold"] * 100,
                "regime": result["regime"],
                "regime_confidence": result["regime_confidence"] * 100,
                "timestamp": result["date"].date().isoformat(),
                "market_data": result["market_data"],
                "current_allocation_source": (
                    "user_supplied"
                    if current is not None
                    else "60/20/20 benchmark assumption; replace with actual holdings"
                ),
                "disclaimer": "Model output is a research prototype, not personalized financial advice or a guaranteed investment recommendation.",
            }
        )
        return response

    def market_overview(self) -> dict[str, Any]:
        prices = self._load_prices()
        market_data = (
            self.live_data_provider.status
            if self.live_data_provider is not None
            else self._local_data_status(prices)
        )
        master_date = prices.index[-1]
        items = []
        definitions = (
            ("nifty50", "NIFTY 50", "NIFTY", "nifty", "Indices"),
            ("gold", "Gold ETF", "GOLDBEES", "goldbees", "Commodities"),
            ("bonds", "Indian gilt ETF", "LTGILTBEES", "gilt_etf", "Bonds"),
        )
        for asset_id, name, symbol, column, category in definitions:
            if pd.isna(prices.loc[master_date, column]):
                message = (
                    f"{name} ({symbol}) is missing or stale on {master_date.date().isoformat()}."
                )
                if self.data_mode == "live":
                    raise LiveMarketDataError(message)
                raise ValueError(message)

            values = prices[column].dropna()
            if len(values) < 2:
                raise ValueError(
                    f"Not enough recent source observations for {name}."
                )
            latest_date = values.index[-1]
            latest = float(values.iloc[-1])
            previous = float(values.iloc[-2])
            if not (math.isfinite(latest) and math.isfinite(previous)) or previous <= 0:
                raise ValueError(f"Invalid price observations for {name}.")
            change = (latest / previous - 1) * 100
            items.append(
                {
                    "id": asset_id,
                    "name": name,
                    "symbol": symbol,
                    "price": latest,
                    "change_pct": change,
                    "trend": "up" if change > 0 else "down" if change < 0 else "neutral",
                    "category": category,
                    "as_of": latest_date.date().isoformat(),
                    "is_stale": latest_date != master_date,
                }
            )
        return {
            **self._provenance_fields(market_data),
            "assets": items,
            "timestamp": master_date.date().isoformat(),
            "market_data": market_data,
        }

    def prospective_evaluation(self) -> dict[str, Any]:
        prices = load_aligned_prices(self.data_dir)
        return evaluate_prospective_ledger(
            ledger_path=self.prospective_ledger_path,
            prices=prices,
            metadata=self.metadata,
            artifact_fingerprint=self.artifact_fingerprint,
        )

    def _evaluation_provenance(self, prospective_report: dict[str, Any]) -> dict[str, Any]:
        return {
            "evaluation_kind": "post_hoc_historical_backtest",
            "is_independent_out_of_sample": False,
            "prospective_evaluation_completed": bool(
                prospective_report.get("status") == "evaluated"
                and prospective_report.get("sufficient_sample")
            ),
            "prospective_status": prospective_report.get("status"),
            "prospective_matured_observations": prospective_report.get(
                "matured_observations", 0
            ),
            "reason": (
                "The two-tier F1/F0.5 policy was selected after inspecting earlier results on the "
                "2021-2026 test window, and deployed weights were subsequently refit through 2026. "
                "Collect frozen forward-only predictions before treating results as independent validation."
            ),
        }

    def analytics(self) -> dict[str, Any]:
        prediction_path = self.report_dir / "test_predictions.csv"
        backtest_path = self.report_dir / "test_backtest.csv"
        if not prediction_path.is_file() or not backtest_path.is_file():
            raise FileNotFoundError(
                "Historical evaluation files are missing; retrain the models."
            )
        predictions = pd.read_csv(prediction_path, parse_dates=["date"])
        backtest = pd.read_csv(backtest_path, parse_dates=["return_date"])
        performance = [
            {
                "timestamp": int(
                    row.return_date.replace(tzinfo=timezone.utc).timestamp() * 1000
                ),
                "portfolio_return": (float(row.portfolio_equity) - 1) * 100,
                "benchmark_return": (float(row.benchmark_equity) - 1) * 100,
            }
            for row in backtest.itertuples(index=False)
        ]
        regime_counts = predictions["regime"].value_counts(normalize=True)
        regime_segments = [
            {"regime": regime, "percentage": float(regime_counts.get(regime, 0) * 100)}
            for regime in ("Calm", "Volatile", "Bearish")
        ]
        metrics = self.metadata["backtest"]["strategy"]
        prospective_report = self.prospective_evaluation()
        return {
            "model_version": str(self.metadata.get("model_version", "unknown")),
            "training_date_utc": self.metadata.get("training_date_utc"),
            "artifact_fingerprint": self.artifact_fingerprint,
            "evaluation_status": EVALUATION_STATUS,
            "evaluation_provenance": self._evaluation_provenance(prospective_report),
            "benchmark_name": "Fixed 60/20/20 (NIFTY / Gold / Bonds)",
            "performance": performance,
            "sharpe_ratio": metrics["sharpe_ratio"],
            "max_drawdown": metrics["max_drawdown"] * 100,
            "volatility": metrics["annualized_volatility"] * 100,
            "insights": (
                f"Historical backtest ({self.metadata['date_ranges']['test_start']} to "
                f"{self.metadata['date_ranges']['test_end']}, post-hoc policy iteration): "
                f"model strategy cumulative return {metrics['cumulative_return']:.1%}, max drawdown "
                f"{metrics['max_drawdown']:.1%}, Sharpe {metrics['sharpe_ratio']:.2f} vs Fixed 60/20/20. "
                "Historical backtest results are not prospective evidence or a guarantee of future returns."
            ),
            "timestamp": self._now_fn().isoformat(),
            "data_as_of": self.metadata["date_ranges"]["test_end"],
            "regime_segments": regime_segments,
            "historical_risk": [
                {
                    "timestamp": int(
                        row.date.replace(tzinfo=timezone.utc).timestamp() * 1000
                    ),
                    "probability": float(row.risk_probability) * 100,
                    "actual_elevated_risk": int(row.actual_elevated_risk),
                }
                for row in predictions.itertuples(index=False)
            ],
            "model_performance": self.metadata["model_comparison"],
            "backtest": self.metadata["backtest"],
            "disclaimer": "Historical research backtest only; not prospective validation or personalized financial advice.",
        }

    def model_performance(self) -> dict[str, Any]:
        lstm_brier = (
            self.metadata.get("model_comparison", {})
            .get("LSTM", {})
            .get("test", {})
            .get("brier_score")
        )
        calibration = _compute_calibration_summary(
            self.report_dir / "test_predictions.csv",
            fallback_brier=lstm_brier,
        )
        prospective_report = self.prospective_evaluation()
        return {
            "model_version": self.metadata["model_version"],
            "training_date_utc": self.metadata["training_date_utc"],
            "artifact_fingerprint": self.artifact_fingerprint,
            "evaluation_status": EVALUATION_STATUS,
            "calibration_status": CALIBRATION_STATUS,
            "evaluation_provenance": self._evaluation_provenance(prospective_report),
            "prospective_evaluation": prospective_report,
            "prospective_protocol": build_protocol_spec(
                self.metadata, self.artifact_fingerprint
            ),
            "calibration": calibration,
            "date_ranges": self.metadata["date_ranges"],
            "label": self.metadata["label"],
            "features": self.metadata["features"],
            "lstm": self.metadata["lstm"],
            "alert_policy": self.metadata["alert_policy"],
            "model_comparison": self.metadata["model_comparison"],
            "hmm": self.metadata["hmm"],
            "backtest": self.metadata["backtest"],
            "warnings": self.metadata["warnings"],
        }
