from __future__ import annotations

from dataclasses import dataclass
import json
import logging
from threading import Lock
from typing import Any
import uuid

import firebase_admin
from firebase_admin import auth as firebase_auth
from firebase_admin import credentials as firebase_credentials
from firebase_admin.exceptions import FirebaseError
from fastapi import HTTPException, status

from marketmind.config import AppSettings

logger = logging.getLogger("marketmind.auth")


@dataclass(frozen=True)
class AuthenticatedUser:
    uid: str
    email_verified: bool
    provider: str | None
    auth_time: int | None
    is_anonymous_disabled: bool = False


class AuthConfigurationError(RuntimeError):
    """Raised when Firebase Admin token verification cannot be initialized."""


def _unauthorized(detail: str, code: str) -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail={"message": detail, "code": code},
        headers={"WWW-Authenticate": 'Bearer realm="marketmind"'},
    )


def _forbidden(detail: str, code: str) -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_403_FORBIDDEN,
        detail={"message": detail, "code": code},
    )


class FirebaseTokenVerifier:
    """Verifies Firebase ID tokens using the official firebase-admin SDK."""

    def __init__(self, settings: AppSettings) -> None:
        self.settings = settings
        self._lock = Lock()
        self._app: firebase_admin.App | None = None
        self._app_name = f"marketmind-auth-{uuid.uuid4().hex[:12]}"
        self._init_error: str | None = None

    @property
    def is_ready(self) -> bool:
        if not self.settings.auth_enabled:
            return True
        return self._ensure_app() is not None

    @property
    def init_error(self) -> str | None:
        return self._init_error

    def _ensure_app(self) -> firebase_admin.App | None:
        if not self.settings.auth_enabled:
            return None
        with self._lock:
            if self._app is not None:
                return self._app
            try:
                options: dict[str, Any] = {}
                if self.settings.firebase_project_id:
                    options["projectId"] = self.settings.firebase_project_id

                cred: firebase_credentials.Base | None = None
                if self.settings.firebase_service_account_json:
                    sa_info = json.loads(self.settings.firebase_service_account_json)
                    cred = firebase_credentials.Certificate(sa_info)
                    if not options.get("projectId") and sa_info.get("project_id"):
                        options["projectId"] = sa_info["project_id"]
                elif self.settings.firebase_credentials_path:
                    cred = firebase_credentials.Certificate(
                        self.settings.firebase_credentials_path
                    )
                elif options.get("projectId"):
                    cred = None
                else:
                    cred = firebase_credentials.ApplicationDefault()

                self._app = firebase_admin.initialize_app(
                    credential=cred,
                    options=options or None,
                    name=self._app_name,
                )
                self._init_error = None
                return self._app
            except Exception as error:
                self._init_error = f"Firebase Admin initialization failed: {type(error).__name__}"
                logger.error(
                    "firebase_admin_init_failed",
                    extra={"error_type": type(error).__name__},
                )
                return None

    def close(self) -> None:
        with self._lock:
            if self._app is not None:
                try:
                    firebase_admin.delete_app(self._app)
                except ValueError:
                    pass
                self._app = None

    def verify_authorization_header(
        self, authorization: str | None
    ) -> AuthenticatedUser:
        if not self.settings.auth_enabled:
            return AuthenticatedUser(
                uid="local-dev-bypass",
                email_verified=False,
                provider="dev-bypass",
                auth_time=None,
            )

        if authorization is None or not authorization.strip():
            raise _unauthorized(
                "Authentication is required. Provide a Firebase ID bearer token.",
                "auth_missing",
            )

        parts = authorization.strip().split(None, 1)
        if len(parts) != 2 or parts[0].lower() != "bearer" or not parts[1].strip():
            raise _unauthorized(
                "Authorization header must use 'Bearer <token>' format.",
                "auth_malformed",
            )

        token = parts[1].strip()
        if len(token) > 16_384:
            raise _unauthorized("Authentication token exceeds maximum length.", "auth_malformed")

        app = self._ensure_app()
        if app is None:
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail={
                    "message": "Authentication verification is temporarily unavailable.",
                    "code": "auth_unavailable",
                },
            )

        try:
            decoded = firebase_auth.verify_id_token(
                token,
                app=app,
                check_revoked=self.settings.firebase_check_revoked,
            )
        except firebase_auth.ExpiredIdTokenError as error:
            raise _unauthorized(
                "Authentication session expired. Please sign in again.",
                "token_expired",
            ) from error
        except firebase_auth.RevokedIdTokenError as error:
            raise _unauthorized(
                "Authentication session has been revoked. Please sign in again.",
                "token_revoked",
            ) from error
        except firebase_auth.UserDisabledError as error:
            raise _forbidden(
                "This account has been disabled.",
                "account_disabled",
            ) from error
        except firebase_auth.CertificateFetchError as error:
            logger.warning("firebase_certificate_fetch_failed")
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail={
                    "message": "Authentication verification service is temporarily unavailable.",
                    "code": "auth_unavailable",
                },
            ) from error
        except firebase_auth.InvalidIdTokenError as error:
            raise _unauthorized(
                "Invalid authentication token.",
                "token_invalid",
            ) from error
        except FirebaseError as error:
            logger.warning(
                "firebase_token_verification_error",
                extra={"error_type": type(error).__name__},
            )
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail={
                    "message": "Authentication verification failed.",
                    "code": "auth_unavailable",
                },
            ) from error
        except ValueError as error:
            raise _unauthorized("Invalid authentication token.", "token_invalid") from error

        uid = str(decoded.get("uid") or decoded.get("sub") or "").strip()
        if not uid:
            raise _unauthorized("Authentication token is missing a subject.", "token_invalid")

        firebase_meta = decoded.get("firebase")
        provider = (
            firebase_meta.get("sign_in_provider")
            if isinstance(firebase_meta, dict)
            else None
        )
        if provider == "anonymous":
            raise _forbidden(
                "Anonymous accounts are not permitted on protected API routes.",
                "anonymous_forbidden",
            )

        email_verified = bool(decoded.get("email_verified", False))
        if self.settings.require_email_verified and not email_verified:
            raise _forbidden(
                "Verified email address is required to access this resource.",
                "email_unverified",
            )

        raw_auth_time = decoded.get("auth_time")
        auth_time = int(raw_auth_time) if isinstance(raw_auth_time, (int, float)) else None
        return AuthenticatedUser(
            uid=uid,
            email_verified=email_verified,
            provider=str(provider) if provider is not None else None,
            auth_time=auth_time,
        )
