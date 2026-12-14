from __future__ import annotations

from contextlib import asynccontextmanager
import logging
from threading import Lock
from typing import Annotated, Any

from fastapi import Depends, FastAPI, Header, HTTPException, Request, status
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.middleware.trustedhost import TrustedHostMiddleware
from fastapi.responses import JSONResponse
from pydantic import BaseModel, ConfigDict, Field, model_validator

from marketmind.auth import AuthenticatedUser, FirebaseTokenVerifier
from marketmind.config import AppSettings, ConfigError
from marketmind.inference import MODEL_DIR, ModelService, REPORT_DIR
from marketmind.live_data import LiveMarketDataError
from marketmind.logging_utils import configure_logging
from marketmind.pipeline import DATA_DIR
from marketmind.security import (
    RequestBodySizeLimitMiddleware,
    SecurityHeadersAndTelemetryMiddleware,
    SlidingWindowRateLimiter,
)

logger = logging.getLogger("marketmind.api")


class AppContainer:
    """Thread-safe container holding runtime settings, auth verifier, and model service."""

    def __init__(self, settings: AppSettings | None = None) -> None:
        self._lock = Lock()
        self.settings = settings or AppSettings.from_env()
        self.auth_verifier = FirebaseTokenVerifier(self.settings)
        self._model_service: ModelService | None = None

    def get_model_service(self) -> ModelService:
        with self._lock:
            if self._model_service is not None:
                return self._model_service
            try:
                self._model_service = ModelService(
                    model_dir=self.settings.model_dir or MODEL_DIR,
                    data_dir=self.settings.data_dir or DATA_DIR,
                    report_dir=self.settings.report_dir or REPORT_DIR,
                    data_mode=self.settings.data_mode,
                    live_timeout_seconds=self.settings.live_data_timeout_seconds,
                    live_max_age_days=self.settings.live_data_max_age_days,
                    live_cache_seconds=self.settings.live_cache_seconds,
                    gemini_timeout_seconds=self.settings.gemini_timeout_seconds,
                    prospective_ledger_path=self.settings.prospective_ledger_path,
                )
                return self._model_service
            except (FileNotFoundError, ImportError, OSError, ValueError) as error:
                logger.error(
                    "model_service_unavailable",
                    extra={"error_type": type(error).__name__},
                )
                raise HTTPException(
                    status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                    detail="Market models are unavailable.",
                ) from error

    def shutdown(self) -> None:
        self.auth_verifier.close()
        with self._lock:
            self._model_service = None


class CurrentAllocation(BaseModel):
    model_config = ConfigDict(extra="forbid")

    nifty50: Annotated[float, Field(ge=0, le=100)]
    gold: Annotated[float, Field(ge=0, le=100)]
    bonds: Annotated[float, Field(ge=0, le=100)]

    @model_validator(mode="after")
    def validate_total(self) -> "CurrentAllocation":
        if abs(self.nifty50 + self.gold + self.bonds - 100.0) > 1e-6:
            raise ValueError("Current asset weights must sum to exactly 100%.")
        return self


def get_current_user(
    request: Request,
    authorization: Annotated[str | None, Header()] = None,
) -> AuthenticatedUser:
    container: AppContainer = request.app.state.container
    user = container.auth_verifier.verify_authorization_header(authorization)
    request.state.auth_uid = user.uid
    return user


def create_app(
    settings: AppSettings | None = None,
    *,
    container: AppContainer | None = None,
) -> FastAPI:
    resolved_settings = (
        container.settings if container is not None else (settings or AppSettings.from_env())
    )
    app_container = container or AppContainer(resolved_settings)
    configure_logging(resolved_settings.log_level)

    @asynccontextmanager
    async def lifespan(application: FastAPI):
        if not resolved_settings.auth_enabled:
            logger.warning(
                "auth_disabled_in_development",
                extra={"env": resolved_settings.env},
            )
        else:
            app_container.auth_verifier._ensure_app()
        try:
            app_container.get_model_service()
        except HTTPException:
            # Startup still succeeds so /health and /ready report unready cleanly.
            pass
        yield
        app_container.shutdown()

    fastapi_app = FastAPI(
        title="MarketMind Market Risk API",
        description=(
            "Research-only market risk scoring, regime detection, and allocation policy service. "
            "Not personalized financial advice or a return guarantee."
        ),
        version="1.2.0",
        docs_url="/docs" if resolved_settings.env == "development" else None,
        redoc_url="/redoc" if resolved_settings.env == "development" else None,
        openapi_url="/openapi.json" if resolved_settings.env == "development" else None,
        lifespan=lifespan,
    )
    fastapi_app.state.container = app_container
    fastapi_app.state.settings = resolved_settings

    rate_limiter = SlidingWindowRateLimiter(
        max_requests=resolved_settings.rate_limit_requests,
        window_seconds=resolved_settings.rate_limit_window_seconds,
    )
    fastapi_app.add_middleware(
        SecurityHeadersAndTelemetryMiddleware,
        rate_limiter=rate_limiter,
        is_production=resolved_settings.env in {"staging", "production"},
        request_timeout_seconds=resolved_settings.request_timeout_seconds,
    )
    fastapi_app.add_middleware(
        RequestBodySizeLimitMiddleware,
        max_bytes=resolved_settings.max_request_body_bytes,
    )
    fastapi_app.add_middleware(
        CORSMiddleware,
        allow_origins=list(resolved_settings.cors_origins),
        allow_credentials=False,
        allow_methods=["GET", "POST", "OPTIONS"],
        allow_headers=["Authorization", "Content-Type", "X-Request-ID"],
        max_age=600,
    )
    if resolved_settings.trusted_hosts:
        fastapi_app.add_middleware(
            TrustedHostMiddleware,
            allowed_hosts=list(resolved_settings.trusted_hosts),
        )

    @fastapi_app.exception_handler(LiveMarketDataError)
    async def live_market_data_error_handler(
        request: Request, error: LiveMarketDataError
    ) -> JSONResponse:
        request_id = getattr(request.state, "request_id", None)
        logger.warning(
            "live_market_data_unavailable",
            extra={"request_id": request_id, "reason": str(error)},
        )
        return JSONResponse(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            content={
                "detail": str(error),
                "code": "market_data_unavailable",
                "request_id": request_id,
            },
        )

    @fastapi_app.exception_handler(FileNotFoundError)
    async def missing_artifact_error_handler(
        request: Request, error: FileNotFoundError
    ) -> JSONResponse:
        request_id = getattr(request.state, "request_id", None)
        logger.error(
            "required_artifact_missing",
            extra={"request_id": request_id, "error_type": type(error).__name__},
        )
        return JSONResponse(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            content={
                "detail": "Required model or evaluation artifact is unavailable.",
                "code": "artifact_unavailable",
                "request_id": request_id,
            },
        )

    @fastapi_app.exception_handler(ValueError)
    async def domain_value_error_handler(
        request: Request, error: ValueError
    ) -> JSONResponse:
        request_id = getattr(request.state, "request_id", None)
        logger.warning(
            "inference_validation_failed",
            extra={"request_id": request_id, "reason": str(error)},
        )
        return JSONResponse(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            content={
                "detail": str(error),
                "code": "model_input_unavailable",
                "request_id": request_id,
            },
        )

    @fastapi_app.exception_handler(RequestValidationError)
    async def validation_error_handler(
        request: Request, exc: RequestValidationError
    ) -> JSONResponse:
        request_id = getattr(request.state, "request_id", None)
        return JSONResponse(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            content={
                "detail": "Invalid request payload.",
                "errors": [
                    {"loc": list(err.get("loc", ())), "msg": err.get("msg")}
                    for err in exc.errors()
                ],
                "request_id": request_id,
            },
        )

    @fastapi_app.exception_handler(Exception)
    async def unhandled_exception_handler(
        request: Request, exc: Exception
    ) -> JSONResponse:
        request_id = getattr(request.state, "request_id", None)
        logger.exception(
            "unhandled_server_error",
            exc_info=exc,
            extra={"request_id": request_id},
        )
        return JSONResponse(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            content={
                "detail": "Internal server error.",
                "code": "internal_error",
                "request_id": request_id,
            },
        )

    @fastapi_app.get("/health", tags=["probes"])
    def health() -> dict[str, str]:
        """Liveness probe: indicates the API process is responsive without exposing internal details."""
        return {"status": "ok", "service": "MarketMind"}

    @fastapi_app.get("/ready", tags=["probes"])
    @fastapi_app.get("/health/ready", tags=["probes"])
    def readiness() -> JSONResponse:
        """Readiness probe: checks model artifact load, auth verifier, and data availability."""
        checks: dict[str, str] = {
            "auth": "ok" if app_container.auth_verifier.is_ready else "unavailable",
            "models": "unavailable",
            "data": "unavailable",
        }
        try:
            service = app_container.get_model_service()
            checks["models"] = "ok"
            data_probe = service.readiness_check()
            checks["data"] = "ok" if data_probe.get("ready") else "unavailable"
        except HTTPException:
            pass

        all_ready = all(value == "ok" for value in checks.values())
        return JSONResponse(
            status_code=status.HTTP_200_OK
            if all_ready
            else status.HTTP_503_SERVICE_UNAVAILABLE,
            content={
                "status": "ready" if all_ready else "not_ready",
                "service": "MarketMind",
                "checks": checks,
            },
        )

    @fastapi_app.get("/data-status")
    def data_status(
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().data_status()

    @fastapi_app.get("/predict-risk")
    def predict_risk(
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().risk_response()

    @fastapi_app.get("/market-regime")
    def market_regime(
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().regime_response()

    @fastapi_app.get("/portfolio-recommendation")
    @fastapi_app.get("/portfolio/recommendation")
    @fastapi_app.get("/portfolio/recommend")
    def portfolio_recommendation(
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().portfolio_response()

    @fastapi_app.post("/portfolio-recommendation")
    @fastapi_app.post("/portfolio/recommendation")
    def portfolio_recommendation_for_holdings(
        current: CurrentAllocation,
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().portfolio_response(
            current.model_dump()
        )

    @fastapi_app.get("/analytics")
    def analytics(
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().analytics()

    @fastapi_app.get("/model-performance")
    def model_performance(
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().model_performance()

    @fastapi_app.get("/market-overview")
    def market_overview(
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().market_overview()

    @fastapi_app.get("/prospective-evaluation")
    def prospective_evaluation(
        _: Annotated[AuthenticatedUser, Depends(get_current_user)],
    ) -> dict[str, Any]:
        return app_container.get_model_service().prospective_evaluation()

    return fastapi_app


try:
    app = create_app()
except ConfigError as config_error:
    raise RuntimeError(f"Invalid MarketMind API configuration: {config_error}") from config_error
