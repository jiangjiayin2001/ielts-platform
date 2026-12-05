from typing import Literal

from fastapi import APIRouter, Response
from pydantic import BaseModel

from ai_service.metrics import request_metrics

router = APIRouter(tags=["health"])


class HealthResponse(BaseModel):
    status: Literal["UP"] = "UP"
    service: Literal["ai-service"] = "ai-service"


@router.get("/health/liveness", response_model=HealthResponse, summary="AI Service liveness")
def liveness() -> HealthResponse:
    return HealthResponse()


@router.get("/health/readiness", response_model=HealthResponse, summary="AI Service readiness")
def readiness() -> HealthResponse:
    return HealthResponse()


@router.get("/metrics", include_in_schema=False, response_class=Response)
def metrics() -> Response:
    return Response(content=request_metrics.render(), media_type="text/plain; version=0.0.4")
