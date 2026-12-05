import asyncio
import re
from typing import Any
from uuid import UUID

from fastapi import FastAPI
from fastapi.testclient import TestClient

from ai_service.main import create_app
from ai_service.request_id import RequestIdMiddleware

VALID_REQUEST_ID_PATTERN = r"^[A-Za-z0-9._:-]{1,128}$"


def create_client() -> TestClient:
    return TestClient(create_app())


def test_application_is_created() -> None:
    application = create_app()

    assert isinstance(application, FastAPI)
    assert application.title == "IELTS AI Service"


def test_liveness_returns_ok() -> None:
    response = create_client().get("/health/liveness")

    assert response.status_code == 200
    assert response.json() == {"status": "UP", "service": "ai-service"}


def test_readiness_returns_ok() -> None:
    response = create_client().get("/health/readiness")

    assert response.status_code == 200
    assert response.json() == {"status": "UP", "service": "ai-service"}


def test_valid_request_id_is_preserved() -> None:
    response = create_client().get(
        "/health/liveness",
        headers={"X-Request-Id": "test-request-123"},
    )

    assert response.status_code == 200
    assert response.headers.get_list("x-request-id") == ["test-request-123"]


def test_missing_request_id_is_generated() -> None:
    response = create_client().get("/health/readiness")
    request_id = response.headers["x-request-id"]

    UUID(request_id)
    assert response.status_code == 200
    assert len(response.headers.get_list("x-request-id")) == 1


def test_invalid_request_id_is_replaced() -> None:
    response = create_client().get(
        "/health/liveness",
        headers={"X-Request-Id": "invalid request id"},
    )
    request_id = response.headers["x-request-id"]

    assert request_id != "invalid request id"
    assert re.fullmatch(VALID_REQUEST_ID_PATTERN, request_id)
    UUID(request_id)
    assert len(response.headers.get_list("x-request-id")) == 1


def test_non_http_scope_is_passed_through() -> None:
    called: dict[str, bool] = {"value": False}

    async def app(scope: dict[str, Any], receive: Any, send: Any) -> None:
        assert scope == {"type": "lifespan"}
        called["value"] = True

    async def receive() -> dict[str, Any]:
        return {"type": "lifespan.startup"}

    async def send(message: dict[str, Any]) -> None:
        raise AssertionError(f"Unexpected message: {message}")

    middleware = RequestIdMiddleware(app)
    asyncio.run(middleware({"type": "lifespan"}, receive, send))

    assert called["value"] is True


def test_valid_trace_id_is_preserved() -> None:
    trace_id = "0123456789abcdef0123456789abcdef"

    response = create_client().get(
        "/health/liveness",
        headers={"X-Trace-Id": trace_id},
    )

    assert response.status_code == 200
    assert response.headers.get_list("x-trace-id") == [trace_id]


def test_missing_trace_id_is_generated_as_32_hex_characters() -> None:
    response = create_client().get("/health/readiness")
    trace_id = response.headers["x-trace-id"]

    assert re.fullmatch(r"^[a-f0-9]{32}$", trace_id)


def test_metrics_expose_request_and_health_signals() -> None:
    client = create_client()
    client.get("/health/liveness")

    response = client.get("/metrics")

    assert response.status_code == 200
    assert "ai_service_up 1" in response.text
    assert (
        'ai_http_requests_total{method="GET",path="/health/liveness",status="200"}' in response.text
    )
    assert "ai_http_request_duration_seconds_sum" in response.text
