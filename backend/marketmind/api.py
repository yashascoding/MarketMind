from __future__ import annotations

from functools import lru_cache
import os
from typing import Annotated

from fastapi import FastAPI, HTTPException
from fastapi.responses import JSONResponse
from pydantic import BaseModel, ConfigDict, Field, model_validator

from marketmind.inference import ModelService
from marketmind.live_data import LiveMarketDataError

app = FastAPI(
    title="MarketMind Market Risk API",
    description="Research-only model outputs trained on the local historical CSV datasets.",
    version="1.0.0",
)


@lru_cache(maxsize=1)
def get_model_service() -> ModelService:
    try:
        data_mode = os.environ.get("MARKETMIND_DATA_MODE", "live").strip().lower()
        return ModelService(data_mode=data_mode)
    except (FileNotFoundError, ImportError, OSError, ValueError) as error:
        raise HTTPException(
            status_code=503,
            detail=f"Market models are unavailable: {error}",
        ) from error


@app.exception_handler(LiveMarketDataError)
async def live_market_data_error_handler(_, error: LiveMarketDataError) -> JSONResponse:
    return JSONResponse(status_code=503, content={"detail": str(error)})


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


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok", "service": "MarketMind"}


@app.get("/data-status")
def data_status() -> dict:
    return get_model_service().data_status()


@app.get("/predict-risk")
def predict_risk() -> dict:
    return get_model_service().risk_response()


@app.get("/market-regime")
def market_regime() -> dict:
    return get_model_service().regime_response()


@app.get("/portfolio-recommendation")
@app.get("/portfolio/recommendation")
@app.get("/portfolio/recommend")
def portfolio_recommendation() -> dict:
    return get_model_service().portfolio_response()


@app.post("/portfolio-recommendation")
@app.post("/portfolio/recommendation")
def portfolio_recommendation_for_holdings(current: CurrentAllocation) -> dict:
    return get_model_service().portfolio_response(current.model_dump())


@app.get("/analytics")
def analytics() -> dict:
    return get_model_service().analytics()


@app.get("/model-performance")
def model_performance() -> dict:
    return get_model_service().model_performance()


@app.get("/market-overview")
def market_overview() -> dict:
    return get_model_service().market_overview()
