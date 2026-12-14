from __future__ import annotations

from dataclasses import dataclass
import json
import os
from pathlib import Path
from typing import Literal
from urllib.parse import urlparse


EnvironmentName = Literal["development", "staging", "production"]
DataMode = Literal["local", "live"]

DEFAULT_DEV_CORS_ORIGINS = (
    "http://localhost:5173",
    "http://127.0.0.1:5173",
    "http://localhost:4173",
    "http://127.0.0.1:4173",
)
ALLOWED_ENVIRONMENTS: tuple[EnvironmentName, ...] = (
    "development",
    "staging",
    "production",
)
ALLOWED_LOG_LEVELS = {"DEBUG", "INFO", "WARNING", "ERROR", "CRITICAL"}


class ConfigError(ValueError):
    """Raised when deployment or runtime configuration is invalid or unsafe."""


def _parse_bool(raw: str | None, default: bool, name: str) -> bool:
    if raw is None or not raw.strip():
        return default
    normalized = raw.strip().lower()
    if normalized in {"1", "true", "yes", "on"}:
        return True
    if normalized in {"0", "false", "no", "off"}:
        return False
    raise ConfigError(f"{name} must be a boolean ('true' or 'false').")


def _parse_int(raw: str | None, default: int, name: str, *, minimum: int = 1) -> int:
    if raw is None or not raw.strip():
        value = default
    else:
        try:
            value = int(raw.strip())
        except ValueError as error:
            raise ConfigError(f"{name} must be an integer.") from error
    if value < minimum:
        raise ConfigError(f"{name} must be at least {minimum}.")
    return value


def _parse_float(
    raw: str | None, default: float, name: str, *, minimum: float = 0.1
) -> float:
    if raw is None or not raw.strip():
        value = default
    else:
        try:
            value = float(raw.strip())
        except ValueError as error:
            raise ConfigError(f"{name} must be a number.") from error
    if value < minimum:
        raise ConfigError(f"{name} must be at least {minimum}.")
    return value


def _parse_csv_list(raw: str | None) -> tuple[str, ...]:
    if raw is None or not raw.strip():
        return ()
    return tuple(item.strip().rstrip("/") for item in raw.split(",") if item.strip())


def _validate_cors_origins(
    origins: tuple[str, ...], env: EnvironmentName
) -> tuple[str, ...]:
    if not origins:
        if env == "development":
            return DEFAULT_DEV_CORS_ORIGINS
        raise ConfigError(
            "MARKETMIND_CORS_ORIGINS must be explicitly set in staging and production."
        )

    validated: list[str] = []
    for origin in origins:
        if origin == "*":
            raise ConfigError(
                "Wildcard '*' is not allowed in MARKETMIND_CORS_ORIGINS when credentialed auth is enabled."
            )
        parsed = urlparse(origin)
        if parsed.scheme not in {"http", "https"} or not parsed.netloc:
            raise ConfigError(f"Invalid CORS origin {origin!r}; expected http(s)://host.")
        if parsed.path not in {"", "/"} or parsed.query or parsed.fragment:
            raise ConfigError(
                f"CORS origin {origin!r} must not include a path, query, or fragment."
            )
        if env == "production" and parsed.scheme != "https":
            raise ConfigError(
                f"Production CORS origin {origin!r} must use https://."
            )
        validated.append(f"{parsed.scheme}://{parsed.netloc}")
    return tuple(dict.fromkeys(validated))


@dataclass(frozen=True)
class AppSettings:
    env: EnvironmentName
    data_mode: DataMode
    auth_enabled: bool
    require_email_verified: bool
    firebase_project_id: str | None
    firebase_credentials_path: str | None
    firebase_service_account_json: str | None
    firebase_check_revoked: bool
    cors_origins: tuple[str, ...]
    trusted_hosts: tuple[str, ...]
    max_request_body_bytes: int
    rate_limit_requests: int
    rate_limit_window_seconds: int
    request_timeout_seconds: float
    live_data_timeout_seconds: float
    live_data_max_age_days: int
    live_cache_seconds: int
    gemini_timeout_seconds: float
    log_level: str
    model_dir: Path | None
    data_dir: Path | None
    report_dir: Path | None
    prospective_ledger_path: Path | None

    @classmethod
    def from_env(cls, environ: dict[str, str] | None = None) -> "AppSettings":
        env_map = os.environ if environ is None else environ

        raw_env = env_map.get("MARKETMIND_ENV", "development").strip().lower()
        if raw_env not in ALLOWED_ENVIRONMENTS:
            raise ConfigError(
                f"MARKETMIND_ENV must be one of {', '.join(ALLOWED_ENVIRONMENTS)}."
            )
        env: EnvironmentName = raw_env  # type: ignore[assignment]

        raw_data_mode = env_map.get("MARKETMIND_DATA_MODE", "live").strip().lower()
        if raw_data_mode not in {"local", "live"}:
            raise ConfigError("MARKETMIND_DATA_MODE must be 'local' or 'live'.")
        data_mode: DataMode = raw_data_mode  # type: ignore[assignment]

        auth_enabled = _parse_bool(
            env_map.get("MARKETMIND_AUTH_ENABLED"), True, "MARKETMIND_AUTH_ENABLED"
        )
        if env in {"staging", "production"} and not auth_enabled:
            raise ConfigError(
                "MARKETMIND_AUTH_ENABLED cannot be false in staging or production."
            )

        require_email_verified = _parse_bool(
            env_map.get("MARKETMIND_REQUIRE_EMAIL_VERIFIED"),
            False,
            "MARKETMIND_REQUIRE_EMAIL_VERIFIED",
        )
        firebase_check_revoked = _parse_bool(
            env_map.get("MARKETMIND_FIREBASE_CHECK_REVOKED"),
            env in {"staging", "production"},
            "MARKETMIND_FIREBASE_CHECK_REVOKED",
        )

        firebase_project_id = (
            env_map.get("FIREBASE_PROJECT_ID")
            or env_map.get("GOOGLE_CLOUD_PROJECT")
            or ""
        ).strip() or None
        firebase_credentials_path = (
            env_map.get("GOOGLE_APPLICATION_CREDENTIALS") or ""
        ).strip() or None
        firebase_service_account_json = (
            env_map.get("FIREBASE_SERVICE_ACCOUNT_JSON") or ""
        ).strip() or None

        if firebase_credentials_path:
            cred_file = Path(firebase_credentials_path)
            if not cred_file.is_file():
                raise ConfigError(
                    "GOOGLE_APPLICATION_CREDENTIALS points to a missing file."
                )
        if firebase_service_account_json:
            try:
                parsed_sa = json.loads(firebase_service_account_json)
            except json.JSONDecodeError as error:
                raise ConfigError(
                    "FIREBASE_SERVICE_ACCOUNT_JSON must contain valid JSON."
                ) from error
            if not isinstance(parsed_sa, dict) or not parsed_sa.get("project_id"):
                raise ConfigError(
                    "FIREBASE_SERVICE_ACCOUNT_JSON must be a Firebase service account object with project_id."
                )

        if env in {"staging", "production"} and not (
            firebase_project_id
            or firebase_credentials_path
            or firebase_service_account_json
        ):
            raise ConfigError(
                "Firebase configuration is required in staging and production "
                "(set FIREBASE_PROJECT_ID, GOOGLE_APPLICATION_CREDENTIALS, or FIREBASE_SERVICE_ACCOUNT_JSON)."
            )

        cors_origins = _validate_cors_origins(
            _parse_csv_list(env_map.get("MARKETMIND_CORS_ORIGINS")), env
        )
        trusted_hosts = _parse_csv_list(env_map.get("MARKETMIND_TRUSTED_HOSTS"))
        if env == "production" and "*" in trusted_hosts:
            raise ConfigError(
                "Wildcard '*' is not allowed in MARKETMIND_TRUSTED_HOSTS in production."
            )

        log_level = env_map.get("MARKETMIND_LOG_LEVEL", "INFO").strip().upper()
        if log_level not in ALLOWED_LOG_LEVELS:
            raise ConfigError(
                f"MARKETMIND_LOG_LEVEL must be one of {', '.join(sorted(ALLOWED_LOG_LEVELS))}."
            )

        def _opt_path(key: str) -> Path | None:
            raw = (env_map.get(key) or "").strip()
            return Path(raw) if raw else None

        return cls(
            env=env,
            data_mode=data_mode,
            auth_enabled=auth_enabled,
            require_email_verified=require_email_verified,
            firebase_project_id=firebase_project_id,
            firebase_credentials_path=firebase_credentials_path,
            firebase_service_account_json=firebase_service_account_json,
            firebase_check_revoked=firebase_check_revoked,
            cors_origins=cors_origins,
            trusted_hosts=trusted_hosts,
            max_request_body_bytes=_parse_int(
                env_map.get("MARKETMIND_MAX_REQUEST_BODY_BYTES"),
                16_384,
                "MARKETMIND_MAX_REQUEST_BODY_BYTES",
                minimum=1024,
            ),
            rate_limit_requests=_parse_int(
                env_map.get("MARKETMIND_RATE_LIMIT_REQUESTS"),
                120,
                "MARKETMIND_RATE_LIMIT_REQUESTS",
                minimum=1,
            ),
            rate_limit_window_seconds=_parse_int(
                env_map.get("MARKETMIND_RATE_LIMIT_WINDOW_SECONDS"),
                60,
                "MARKETMIND_RATE_LIMIT_WINDOW_SECONDS",
                minimum=1,
            ),
            request_timeout_seconds=_parse_float(
                env_map.get("MARKETMIND_REQUEST_TIMEOUT_SECONDS"),
                30.0,
                "MARKETMIND_REQUEST_TIMEOUT_SECONDS",
                minimum=1.0,
            ),
            live_data_timeout_seconds=_parse_float(
                env_map.get("MARKETMIND_LIVE_DATA_TIMEOUT_SECONDS"),
                15.0,
                "MARKETMIND_LIVE_DATA_TIMEOUT_SECONDS",
                minimum=1.0,
            ),
            live_data_max_age_days=_parse_int(
                env_map.get("MARKETMIND_LIVE_DATA_MAX_AGE_DAYS"),
                7,
                "MARKETMIND_LIVE_DATA_MAX_AGE_DAYS",
                minimum=1,
            ),
            live_cache_seconds=_parse_int(
                env_map.get("MARKETMIND_LIVE_CACHE_SECONDS"),
                900,
                "MARKETMIND_LIVE_CACHE_SECONDS",
                minimum=0,
            ),
            gemini_timeout_seconds=_parse_float(
                env_map.get("MARKETMIND_GEMINI_TIMEOUT_SECONDS"),
                15.0,
                "MARKETMIND_GEMINI_TIMEOUT_SECONDS",
                minimum=1.0,
            ),
            log_level=log_level,
            model_dir=_opt_path("MARKETMIND_MODEL_DIR"),
            data_dir=_opt_path("MARKETMIND_DATA_DIR"),
            report_dir=_opt_path("MARKETMIND_REPORT_DIR"),
            prospective_ledger_path=_opt_path("MARKETMIND_PROSPECTIVE_LEDGER_PATH"),
        )
