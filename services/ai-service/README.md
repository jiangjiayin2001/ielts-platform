# IELTS AI Service

M0-2 Python AI Service foundation.

## Scope

This service currently provides only:

- a minimal FastAPI application
- liveness and readiness health checks
- `X-Request-Id` request correlation
- Ruff, mypy, and pytest quality checks

It does not access MySQL, Redis, RocketMQ, the Java Business API, or any AI provider.

## Development

```powershell
uv sync --locked
uv run uvicorn ai_service.main:app --host 127.0.0.1 --port 8000
```

Health endpoints:

- `GET /health/liveness`
- `GET /health/readiness`

All HTTP responses return a validated or generated `X-Request-Id` header.

## Quality checks

```powershell
uv run ruff check .
uv run ruff format --check .
uv run mypy src
uv run pytest
```