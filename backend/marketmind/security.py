from __future__ import annotations

import asyncio
from collections import deque
import logging
import re
from threading import Lock
from time import monotonic
import uuid

from fastapi import Request
from fastapi.responses import JSONResponse
from starlette.middleware.base import BaseHTTPMiddleware
from starlette.types import ASGIApp, Message, Receive, Scope, Send

logger = logging.getLogger("marketmind.http")

_REQUEST_ID_RE = re.compile(r"^[A-Za-z0-9._-]{8,64}$")
PUBLIC_PROBE_PATHS = frozenset({"/health", "/ready", "/health/ready"})


class SlidingWindowRateLimiter:
    """Thread-safe bounded in-memory sliding-window rate limiter."""

    def __init__(
        self,
        max_requests: int = 120,
        window_seconds: int = 60,
        max_keys: int = 10_000,
    ) -> None:
        self.max_requests = max_requests
        self.window_seconds = window_seconds
        self.max_keys = max_keys
        self._lock = Lock()
        self._buckets: dict[str, deque[float]] = {}

    def check(self, key: str) -> tuple[bool, int]:
        now = monotonic()
        cutoff = now - self.window_seconds
        with self._lock:
            if key not in self._buckets and len(self._buckets) >= self.max_keys:
                stale_keys = [
                    k
                    for k, bucket in self._buckets.items()
                    if not bucket or bucket[-1] <= cutoff
                ]
                for stale in stale_keys:
                    del self._buckets[stale]
                if len(self._buckets) >= self.max_keys:
                    oldest_key = next(iter(self._buckets))
                    del self._buckets[oldest_key]

            bucket = self._buckets.setdefault(key, deque())
            while bucket and bucket[0] <= cutoff:
                bucket.popleft()
            if len(bucket) >= self.max_requests:
                retry_after = max(1, int(self.window_seconds - (now - bucket[0])) + 1)
                return False, retry_after
            bucket.append(now)
            return True, 0


class _BodyTooLargeError(Exception):
    pass


class RequestBodySizeLimitMiddleware:
    """Pure ASGI middleware enforcing a strict request body byte limit."""

    def __init__(self, app: ASGIApp, max_bytes: int = 16_384) -> None:
        self.app = app
        self.max_bytes = max_bytes

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return

        headers = {
            k.decode("latin1").lower(): v.decode("latin1")
            for k, v in scope.get("headers", ())
        }
        raw_content_length = headers.get("content-length")
        if raw_content_length is not None:
            try:
                if int(raw_content_length) > self.max_bytes:
                    response = JSONResponse(
                        status_code=413,
                        content={
                            "detail": "Request payload exceeds maximum allowed size.",
                            "code": "payload_too_large",
                        },
                    )
                    await response(scope, receive, send)
                    return
            except ValueError:
                response = JSONResponse(
                    status_code=400,
                    content={"detail": "Invalid Content-Length header."},
                )
                await response(scope, receive, send)
                return

        received_bytes = 0

        async def limited_receive() -> Message:
            nonlocal received_bytes
            message = await receive()
            if message["type"] == "http.request":
                chunk = message.get("body", b"")
                received_bytes += len(chunk)
                if received_bytes > self.max_bytes:
                    raise _BodyTooLargeError()
            return message

        try:
            await self.app(scope, limited_receive, send)
        except _BodyTooLargeError:
            response = JSONResponse(
                status_code=413,
                content={
                    "detail": "Request payload exceeds maximum allowed size.",
                    "code": "payload_too_large",
                },
            )
            await response(scope, receive, send)


def _client_key(request: Request) -> str:
    forwarded = request.headers.get("x-forwarded-for", "").split(",")[0].strip()
    host = forwarded or (request.client.host if request.client else "unknown")
    return f"ip:{host}"


class SecurityHeadersAndTelemetryMiddleware(BaseHTTPMiddleware):
    """Adds request IDs, security headers, rate limiting, and redacted access logs."""

    def __init__(
        self,
        app: ASGIApp,
        *,
        rate_limiter: SlidingWindowRateLimiter,
        is_production: bool,
        request_timeout_seconds: float = 30.0,
    ) -> None:
        super().__init__(app)
        self.rate_limiter = rate_limiter
        self.is_production = is_production
        self.request_timeout_seconds = max(1.0, float(request_timeout_seconds))

    async def dispatch(self, request: Request, call_next):
        incoming_id = (request.headers.get("x-request-id") or "").strip()
        request_id = (
            incoming_id
            if _REQUEST_ID_RE.match(incoming_id)
            else uuid.uuid4().hex
        )
        request.state.request_id = request_id
        request.state.auth_uid = None
        started = monotonic()

        if request.url.path not in PUBLIC_PROBE_PATHS and request.method != "OPTIONS":
            allowed, retry_after = self.rate_limiter.check(_client_key(request))
            if not allowed:
                response = JSONResponse(
                    status_code=429,
                    content={
                        "detail": "Rate limit exceeded. Retry later.",
                        "code": "rate_limited",
                        "request_id": request_id,
                    },
                    headers={"Retry-After": str(retry_after)},
                )
                self._apply_security_headers(response, request_id)
                return response

        try:
            response = await asyncio.wait_for(
                call_next(request), timeout=self.request_timeout_seconds
            )
        except asyncio.TimeoutError:
            duration_ms = round((monotonic() - started) * 1000.0, 2)
            logger.error(
                "http_request_timeout",
                extra={
                    "request_id": request_id,
                    "method": request.method,
                    "path": request.url.path,
                    "status_code": 504,
                    "duration_ms": duration_ms,
                    "uid": getattr(request.state, "auth_uid", None),
                },
            )
            response = JSONResponse(
                status_code=504,
                content={
                    "detail": "Request timed out.",
                    "code": "request_timeout",
                    "request_id": request_id,
                },
            )
            self._apply_security_headers(response, request_id)
            return response

        duration_ms = round((monotonic() - started) * 1000.0, 2)
        self._apply_security_headers(response, request_id)

        if request.url.path not in PUBLIC_PROBE_PATHS:
            logger.info(
                "http_request",
                extra={
                    "request_id": request_id,
                    "method": request.method,
                    "path": request.url.path,
                    "status_code": response.status_code,
                    "duration_ms": duration_ms,
                    "uid": getattr(request.state, "auth_uid", None),
                },
            )
        return response

    def _apply_security_headers(self, response, request_id: str) -> None:
        response.headers["X-Request-ID"] = request_id
        response.headers["X-Content-Type-Options"] = "nosniff"
        response.headers["X-Frame-Options"] = "DENY"
        response.headers["Referrer-Policy"] = "no-referrer"
        response.headers["Permissions-Policy"] = (
            "geolocation=(), microphone=(), camera=()"
        )
        response.headers["Cache-Control"] = "no-store"
        if self.is_production:
            response.headers["Strict-Transport-Security"] = (
                "max-age=63072000; includeSubDomains"
            )
