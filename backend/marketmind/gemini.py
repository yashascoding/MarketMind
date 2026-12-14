from __future__ import annotations

import json
import os
from threading import Lock
from time import monotonic
from typing import Any
from urllib.parse import quote

import requests

from marketmind.logging_utils import redact_sensitive_text

GEMINI_API_URL = "https://generativelanguage.googleapis.com/v1beta/models"
DEFAULT_GEMINI_MODEL = "gemini-3.8-flash"
EXPLANATION_CACHE_SECONDS = 900
DEFAULT_GEMINI_TIMEOUT_SECONDS = 15.0


class GeminiFlashError(RuntimeError):
    """Raised when Gemini cannot return a usable explanation."""


class GeminiFlashClient:
    def __init__(
        self,
        api_key: str | None = None,
        model: str | None = None,
        cache_seconds: int = EXPLANATION_CACHE_SECONDS,
        timeout_seconds: float = DEFAULT_GEMINI_TIMEOUT_SECONDS,
    ) -> None:
        self.api_key = (
            os.environ.get("GEMINI_API_KEY", "").strip()
            if api_key is None
            else api_key.strip()
        )
        self.model = (
            model or os.environ.get("GEMINI_MODEL", DEFAULT_GEMINI_MODEL)
        ).strip()
        self.cache_seconds = cache_seconds
        self.timeout_seconds = max(1.0, float(timeout_seconds))
        self._lock = Lock()
        self._cached_input: str | None = None
        self._cached_explanation: str | None = None
        self._cache_expires_at = 0.0

    @property
    def configured(self) -> bool:
        return bool(self.api_key)

    def explain_market_signal(self, signal: dict[str, Any]) -> str:
        if not self.configured:
            raise GeminiFlashError("GEMINI_API_KEY is not configured.")

        serialized_signal = json.dumps(signal, sort_keys=True, separators=(",", ":"))
        with self._lock:
            if (
                serialized_signal == self._cached_input
                and self._cached_explanation is not None
                and monotonic() < self._cache_expires_at
            ):
                return self._cached_explanation

            prompt = (
                "Explain these MarketMind risk and market-regime model outputs in "
                "plain language in at most three short sentences. Use only the "
                "provided values; do not invent market causes, make trades, or give "
                "personalized financial advice. The risk score is an uncalibrated "
                "research estimate, not a guarantee or a calibrated probability. "
                "Mention uncertainty and that this is not investment advice.\n\n"
                f"Model output JSON:\n{serialized_signal}"
            )
            url = f"{GEMINI_API_URL}/{quote(self.model, safe='')}:generateContent"
            try:
                response = requests.post(
                    url,
                    headers={
                        "Content-Type": "application/json",
                        "x-goog-api-key": self.api_key,
                    },
                    json={
                        "systemInstruction": {
                            "parts": [
                                {
                                    "text": (
                                        "You explain quantitative market-risk model "
                                        "outputs accurately and conservatively."
                                    )
                                }
                            ]
                        },
                        "contents": [
                            {"role": "user", "parts": [{"text": prompt}]}
                        ],
                        "generationConfig": {
                            "temperature": 0.2,
                            "maxOutputTokens": 180,
                        },
                    },
                    timeout=self.timeout_seconds,
                )
            except requests.RequestException as error:
                safe_reason = redact_sensitive_text(str(error))
                raise GeminiFlashError(
                    f"Gemini request failed ({type(error).__name__}): {safe_reason}"
                ) from error

            if not response.ok:
                detail = redact_sensitive_text((response.text or "")[:300].strip())
                raise GeminiFlashError(
                    f"Gemini API returned HTTP {response.status_code}"
                    + (f": {detail}" if detail else ".")
                )

            try:
                payload = response.json()
            except ValueError as error:
                raise GeminiFlashError(
                    "Gemini returned a response that was not valid JSON."
                ) from error
            if not isinstance(payload, dict):
                raise GeminiFlashError("Gemini returned an invalid response object.")

            candidates = payload.get("candidates")
            candidate = (
                candidates[0]
                if isinstance(candidates, list) and candidates
                else None
            )
            content = (
                candidate.get("content")
                if isinstance(candidate, dict)
                else None
            )
            parts = content.get("parts", []) if isinstance(content, dict) else []
            explanation = "\n".join(
                part["text"].strip()
                for part in parts
                if isinstance(part, dict)
                and isinstance(part.get("text"), str)
                and part["text"].strip()
            ).strip()
            if not explanation:
                raise GeminiFlashError(
                    "Gemini returned no explanation text."
                )

            self._cached_input = serialized_signal
            self._cached_explanation = explanation[:2000]
            self._cache_expires_at = monotonic() + self.cache_seconds
            return self._cached_explanation
