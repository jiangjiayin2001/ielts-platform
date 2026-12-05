import logging
import re
import time
from uuid import uuid4

from starlette.datastructures import Headers
from starlette.types import ASGIApp, Message, Receive, Scope, Send

from ai_service.metrics import request_metrics

REQUEST_ID_HEADER = "x-request-id"
REQUEST_ID_HEADER_BYTES = b"x-request-id"
TRACE_ID_HEADER = "x-trace-id"
TRACE_ID_HEADER_BYTES = b"x-trace-id"
VALID_REQUEST_ID = re.compile(r"^[A-Za-z0-9._:-]{1,128}$")
VALID_TRACE_ID = re.compile(r"^[A-Fa-f0-9]{16}([A-Fa-f0-9]{16})?$")

logger = logging.getLogger("ai_service.request")


class RequestIdMiddleware:
    """Validate request and trace IDs, emit structured request logs, and record metrics."""

    def __init__(self, app: ASGIApp, environment: str = "development") -> None:
        self.app = app
        self.environment = environment

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return

        started_at = time.perf_counter()
        headers = Headers(scope=scope)
        request_id = self._resolve_request_id(headers.get(REQUEST_ID_HEADER))
        trace_id = self._resolve_trace_id(headers.get(TRACE_ID_HEADER))
        method = scope.get("method", "")
        path = scope.get("path", "")
        mutable_scope = dict(scope)

        request_headers = [
            (name, value)
            for name, value in scope.get("headers", [])
            if name.lower() not in {REQUEST_ID_HEADER_BYTES, TRACE_ID_HEADER_BYTES}
        ]
        request_headers.extend(
            [
                (REQUEST_ID_HEADER_BYTES, request_id.encode("ascii")),
                (TRACE_ID_HEADER_BYTES, trace_id.encode("ascii")),
            ]
        )
        mutable_scope["headers"] = request_headers

        state = mutable_scope.setdefault("state", {})
        if not isinstance(state, dict):
            raise RuntimeError("ASGI scope state must be a dictionary")
        state["request_id"] = request_id
        state["trace_id"] = trace_id

        response_status = 500

        async def send_with_request_id(message: Message) -> None:
            nonlocal response_status
            if message["type"] == "http.response.start":
                response_status = int(message["status"])
                response_headers = [
                    (name, value)
                    for name, value in message.get("headers", [])
                    if name.lower() not in {REQUEST_ID_HEADER_BYTES, TRACE_ID_HEADER_BYTES}
                ]
                response_headers.extend(
                    [
                        (REQUEST_ID_HEADER_BYTES, request_id.encode("ascii")),
                        (TRACE_ID_HEADER_BYTES, trace_id.encode("ascii")),
                    ]
                )
                message["headers"] = response_headers
            await send(message)

        try:
            await self.app(mutable_scope, receive, send_with_request_id)
        except Exception:
            logger.exception(
                "http_request",
                extra=self._log_fields(
                    request_id, trace_id, method, path, 500, started_at, "UNHANDLED_EXCEPTION"
                ),
            )
            raise
        else:
            error_code = (
                "HTTP_5XX"
                if response_status >= 500
                else "HTTP_4XX"
                if response_status >= 400
                else None
            )
            logger.info(
                "http_request",
                extra=self._log_fields(
                    request_id, trace_id, method, path, response_status, started_at, error_code
                ),
            )
        finally:
            duration_seconds = time.perf_counter() - started_at
            request_metrics.record(method, path, response_status, duration_seconds)

    def _log_fields(
        self,
        request_id: str,
        trace_id: str,
        method: str,
        path: str,
        status: int,
        started_at: float,
        error_code: str | None,
    ) -> dict[str, object]:
        return {
            "service": "ai-service",
            "environment": self.environment,
            "request_id": request_id,
            "trace_id": trace_id,
            "method": method,
            "path": path,
            "status": status,
            "duration_ms": round((time.perf_counter() - started_at) * 1000, 3),
            "error_code": error_code,
        }

    @staticmethod
    def _resolve_request_id(candidate: str | None) -> str:
        if candidate is not None and VALID_REQUEST_ID.fullmatch(candidate):
            return candidate
        return str(uuid4())

    @staticmethod
    def _resolve_trace_id(candidate: str | None) -> str:
        if candidate is not None and VALID_TRACE_ID.fullmatch(candidate):
            return candidate.lower()
        return uuid4().hex
