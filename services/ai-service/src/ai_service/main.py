from fastapi import FastAPI

from ai_service.api.health import router as health_router
from ai_service.api.writing import router as writing_router
from ai_service.request_id import RequestIdMiddleware
from ai_service.settings import get_settings
from ai_service.structured_logging import configure_logging


def create_app() -> FastAPI:
    settings = get_settings()
    configure_logging(settings)
    application = FastAPI(
        title="IELTS AI Service",
        version="0.2.0",
    )
    application.state.settings = settings
    application.add_middleware(RequestIdMiddleware, environment=settings.environment)
    application.include_router(health_router)
    application.include_router(writing_router)
    return application


app = create_app()
