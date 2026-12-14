from __future__ import annotations

import logging
import unittest
from unittest.mock import patch

from fastapi.testclient import TestClient
from firebase_admin import auth as firebase_auth

from marketmind.api import AppContainer, create_app
from marketmind.config import AppSettings, ConfigError
from marketmind.logging_utils import JsonLogFormatter, SensitiveDataFilter, redact_sensitive_text
from marketmind.pipeline import DATA_DIR
from marketmind.inference import MODEL_DIR, REPORT_DIR


def _test_settings(**overrides) -> AppSettings:
    base = {
        "env": "development",
        "data_mode": "local",
        "auth_enabled": True,
        "require_email_verified": False,
        "firebase_project_id": "marketmind-test",
        "firebase_credentials_path": None,
        "firebase_service_account_json": None,
        "firebase_check_revoked": False,
        "cors_origins": ("https://app.marketmind.example",),
        "trusted_hosts": (),
        "max_request_body_bytes": 1024,
        "rate_limit_requests": 50,
        "rate_limit_window_seconds": 60,
        "request_timeout_seconds": 30.0,
        "live_data_timeout_seconds": 15.0,
        "live_data_max_age_days": 30,
        "live_cache_seconds": 900,
        "gemini_timeout_seconds": 15.0,
        "log_level": "INFO",
        "model_dir": MODEL_DIR,
        "data_dir": DATA_DIR,
        "report_dir": REPORT_DIR,
        "prospective_ledger_path": None,
    }
    base.update(overrides)
    return AppSettings(**base)


class ConfigValidationTests(unittest.TestCase):
    def test_production_rejects_disabled_auth_and_wildcard_cors(self):
        with self.assertRaisesRegex(ConfigError, "MARKETMIND_AUTH_ENABLED"):
            AppSettings.from_env(
                {
                    "MARKETMIND_ENV": "production",
                    "MARKETMIND_AUTH_ENABLED": "false",
                    "FIREBASE_PROJECT_ID": "prod-proj",
                    "MARKETMIND_CORS_ORIGINS": "https://app.example.com",
                }
            )

        with self.assertRaisesRegex(ConfigError, "Wildcard"):
            AppSettings.from_env(
                {
                    "MARKETMIND_ENV": "production",
                    "FIREBASE_PROJECT_ID": "prod-proj",
                    "MARKETMIND_CORS_ORIGINS": "*",
                }
            )

        with self.assertRaisesRegex(ConfigError, "https://"):
            AppSettings.from_env(
                {
                    "MARKETMIND_ENV": "production",
                    "FIREBASE_PROJECT_ID": "prod-proj",
                    "MARKETMIND_CORS_ORIGINS": "http://app.example.com",
                }
            )

    def test_staging_requires_explicit_cors_and_firebase(self):
        with self.assertRaisesRegex(ConfigError, "Firebase configuration"):
            AppSettings.from_env(
                {
                    "MARKETMIND_ENV": "staging",
                    "MARKETMIND_CORS_ORIGINS": "https://staging.example.com",
                }
            )


class LoggingRedactionTests(unittest.TestCase):
    def test_sensitive_tokens_and_keys_are_redacted(self):
        sample = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef123456.sig123456 key=AIzaSyDummyKeyValue1234567890"
        masked = redact_sensitive_text(sample)
        self.assertNotIn("eyJhbGciOiJIUzI1NiJ9", masked)
        self.assertNotIn("AIzaSyDummyKeyValue1234567890", masked)
        self.assertIn("[REDACTED]", masked)

        formatter = JsonLogFormatter()
        record = logging.LogRecord(
            name="marketmind.test",
            level=logging.INFO,
            pathname=__file__,
            lineno=1,
            msg="Header Bearer secret-token-value",
            args=(),
            exc_info=None,
        )
        record.authorization = "Bearer top-secret"
        SensitiveDataFilter().filter(record)
        output = formatter.format(record)
        self.assertNotIn("secret-token-value", output)
        self.assertNotIn("top-secret", output)


class ApiSecurityTests(unittest.TestCase):
    def setUp(self):
        self.settings = _test_settings()
        self.container = AppContainer(self.settings)
        self.app = create_app(container=self.container)
        self.client = TestClient(self.app)

    def tearDown(self):
        self.container.shutdown()

    def test_health_and_ready_probes_are_public_and_minimal(self):
        health = self.client.get("/health")
        self.assertEqual(health.status_code, 200)
        self.assertEqual(health.json(), {"status": "ok", "service": "MarketMind"})
        self.assertEqual(health.headers["X-Content-Type-Options"], "nosniff")
        self.assertEqual(health.headers["X-Frame-Options"], "DENY")

        with patch.object(self.container.auth_verifier, "_ensure_app", return_value=object()):
            ready = self.client.get("/ready")
        self.assertEqual(ready.status_code, 200)
        self.assertEqual(ready.json()["status"], "ready")

    def test_ready_returns_503_when_auth_not_ready(self):
        with patch.object(self.container.auth_verifier, "_ensure_app", return_value=None):
            ready = self.client.get("/health/ready")
        self.assertEqual(ready.status_code, 503)
        self.assertEqual(ready.json()["checks"]["auth"], "unavailable")

    def test_protected_routes_reject_missing_and_malformed_tokens(self):
        protected_gets = (
            "/data-status",
            "/predict-risk",
            "/market-regime",
            "/portfolio-recommendation",
            "/portfolio/recommend",
            "/analytics",
            "/model-performance",
            "/market-overview",
            "/prospective-evaluation",
        )
        for path in protected_gets:
            missing = self.client.get(path)
            self.assertEqual(missing.status_code, 401, path)
            self.assertIn("Bearer", missing.headers["WWW-Authenticate"])

            malformed = self.client.get(path, headers={"Authorization": "Basic abc123"})
            self.assertEqual(malformed.status_code, 401, path)

        post_res = self.client.post(
            "/portfolio-recommendation",
            json={"nifty50": 60, "gold": 20, "bonds": 20},
        )
        self.assertEqual(post_res.status_code, 401)

    def test_firebase_token_error_mappings(self):
        fake_app = object()
        cases = [
            (firebase_auth.ExpiredIdTokenError("expired", None), 401, "token_expired"),
            (firebase_auth.RevokedIdTokenError("revoked"), 401, "token_revoked"),
            (firebase_auth.InvalidIdTokenError("bad"), 401, "token_invalid"),
            (firebase_auth.UserDisabledError("disabled"), 403, "account_disabled"),
            (firebase_auth.CertificateFetchError("certs", None), 503, "auth_unavailable"),
        ]
        with patch.object(self.container.auth_verifier, "_ensure_app", return_value=fake_app):
            for exc, expected_status, expected_code in cases:
                with patch("marketmind.auth.firebase_auth.verify_id_token", side_effect=exc):
                    res = self.client.get(
                        "/data-status",
                        headers={"Authorization": "Bearer valid.looking.token"},
                    )
                self.assertEqual(res.status_code, expected_status)
                self.assertEqual(res.json()["detail"]["code"], expected_code)

    def test_anonymous_and_unverified_email_controls(self):
        fake_app = object()
        with patch.object(self.container.auth_verifier, "_ensure_app", return_value=fake_app):
            with patch(
                "marketmind.auth.firebase_auth.verify_id_token",
                return_value={"uid": "anon-1", "firebase": {"sign_in_provider": "anonymous"}},
            ):
                res = self.client.get(
                    "/data-status", headers={"Authorization": "Bearer tok"}
                )
                self.assertEqual(res.status_code, 403)
                self.assertEqual(res.json()["detail"]["code"], "anonymous_forbidden")

        strict_settings = _test_settings(require_email_verified=True)
        strict_container = AppContainer(strict_settings)
        strict_client = TestClient(create_app(container=strict_container))
        try:
            with patch.object(strict_container.auth_verifier, "_ensure_app", return_value=fake_app):
                with patch(
                    "marketmind.auth.firebase_auth.verify_id_token",
                    return_value={
                        "uid": "user-1",
                        "email_verified": False,
                        "firebase": {"sign_in_provider": "password"},
                    },
                ):
                    res = strict_client.get(
                        "/data-status", headers={"Authorization": "Bearer tok"}
                    )
                    self.assertEqual(res.status_code, 403)
                    self.assertEqual(res.json()["detail"]["code"], "email_unverified")
        finally:
            strict_container.shutdown()

    def test_valid_firebase_token_grants_access_and_preserves_cors(self):
        fake_app = object()
        with patch.object(self.container.auth_verifier, "_ensure_app", return_value=fake_app):
            with patch(
                "marketmind.auth.firebase_auth.verify_id_token",
                return_value={
                    "uid": "uid-verified-1",
                    "email_verified": True,
                    "firebase": {"sign_in_provider": "password"},
                },
            ):
                ok = self.client.get(
                    "/data-status",
                    headers={
                        "Authorization": "Bearer valid.firebase.jwt",
                        "Origin": "https://app.marketmind.example",
                    },
                )
                self.assertEqual(ok.status_code, 200)
                self.assertEqual(
                    ok.headers.get("access-control-allow-origin"),
                    "https://app.marketmind.example",
                )

                disallowed = self.client.get(
                    "/data-status",
                    headers={
                        "Authorization": "Bearer valid.firebase.jwt",
                        "Origin": "https://evil.example.com",
                    },
                )
                self.assertIsNone(disallowed.headers.get("access-control-allow-origin"))

    def test_oversized_payload_and_rate_limit_are_enforced(self):
        big_payload = {"nifty50": 60, "gold": 20, "bonds": 20, "pad": "x" * 2048}
        res_413 = self.client.post(
            "/portfolio-recommendation",
            json=big_payload,
            headers={"Authorization": "Bearer tok"},
        )
        self.assertEqual(res_413.status_code, 413)

        tight_container = AppContainer(_test_settings(rate_limit_requests=2))
        tight_client = TestClient(create_app(container=tight_container))
        try:
            self.assertEqual(tight_client.get("/data-status").status_code, 401)
            self.assertEqual(tight_client.get("/data-status").status_code, 401)
            limited = tight_client.get("/data-status")
            self.assertEqual(limited.status_code, 429)
            self.assertIn("Retry-After", limited.headers)
            # Health probe stays available even when API client is rate-limited
            self.assertEqual(tight_client.get("/health").status_code, 200)
        finally:
            tight_container.shutdown()


if __name__ == "__main__":
    unittest.main()
