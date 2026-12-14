from __future__ import annotations

from datetime import datetime, timezone
import json
import logging
import re
from typing import Any


_BEARER_RE = re.compile(r"(Bearer\s+)[A-Za-z0-9\-._~+/]+=*", re.IGNORECASE)
_GOOGLE_API_KEY_RE = re.compile(r"AIza[0-9A-Za-z\-_]{20,}")
_JWT_RE = re.compile(r"eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}")
_SECRET_KV_RE = re.compile(
    r"((?:x-goog-api-key|api[_-]?key|authorization|token|password|secret)\s*[:=]\s*)([^\s,;\"']+)",
    re.IGNORECASE,
)

RESERVED_LOG_ATTRS = frozenset(
    {
        "args",
        "asctime",
        "created",
        "exc_info",
        "exc_text",
        "filename",
        "funcName",
        "levelname",
        "levelno",
        "lineno",
        "module",
        "msecs",
        "message",
        "msg",
        "name",
        "pathname",
        "process",
        "processName",
        "relativeCreated",
        "stack_info",
        "thread",
        "threadName",
        "taskName",
    }
)


def redact_sensitive_text(value: str) -> str:
    masked = _BEARER_RE.sub(r"\1[REDACTED]", value)
    masked = _GOOGLE_API_KEY_RE.sub("[REDACTED_API_KEY]", masked)
    masked = _JWT_RE.sub("[REDACTED_JWT]", masked)
    masked = _SECRET_KV_RE.sub(r"\1[REDACTED]", masked)
    return masked


class SensitiveDataFilter(logging.Filter):
    """Mask bearer tokens, JWTs, API keys, and credential values in log records."""

    def filter(self, record: logging.LogRecord) -> bool:
        if isinstance(record.msg, str):
            record.msg = redact_sensitive_text(record.msg)
        if record.args:
            if isinstance(record.args, dict):
                record.args = {
                    k: redact_sensitive_text(v) if isinstance(v, str) else v
                    for k, v in record.args.items()
                }
            elif isinstance(record.args, tuple):
                record.args = tuple(
                    redact_sensitive_text(v) if isinstance(v, str) else v
                    for v in record.args
                )
        return True


class JsonLogFormatter(logging.Formatter):
    """Emit single-line structured JSON logs with sensitive fields redacted."""

    def format(self, record: logging.LogRecord) -> str:
        payload: dict[str, Any] = {
            "timestamp_utc": datetime.fromtimestamp(
                record.created, tz=timezone.utc
            ).isoformat(),
            "level": record.levelname,
            "logger": record.name,
            "message": redact_sensitive_text(record.getMessage()),
        }
        for key, value in record.__dict__.items():
            if key in RESERVED_LOG_ATTRS or key.startswith("_"):
                continue
            if key.lower() in {"authorization", "token", "id_token", "api_key", "email"}:
                payload[key] = "[REDACTED]"
            elif isinstance(value, str):
                payload[key] = redact_sensitive_text(value)
            elif isinstance(value, (int, float, bool)) or value is None:
                payload[key] = value
            else:
                payload[key] = redact_sensitive_text(str(value))

        if record.exc_info:
            payload["exception_type"] = (
                record.exc_info[0].__name__ if record.exc_info[0] else "Exception"
            )
            payload["exception"] = redact_sensitive_text(
                self.formatException(record.exc_info)
            )
        return json.dumps(payload, separators=(",", ":"), ensure_ascii=True)


def configure_logging(level: str = "INFO") -> logging.Logger:
    logger = logging.getLogger("marketmind")
    logger.setLevel(getattr(logging, level.upper(), logging.INFO))
    logger.propagate = False

    if not logger.handlers:
        handler = logging.StreamHandler()
        handler.setFormatter(JsonLogFormatter())
        handler.addFilter(SensitiveDataFilter())
        logger.addHandler(handler)
    else:
        for handler in logger.handlers:
            handler.setFormatter(JsonLogFormatter())
            if not any(isinstance(f, SensitiveDataFilter) for f in handler.filters):
                handler.addFilter(SensitiveDataFilter())
    return logger
