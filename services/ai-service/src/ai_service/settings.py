import os
from dataclasses import dataclass

_ALLOWED_ENVIRONMENTS = {"development", "test", "production"}
_ALLOWED_LOG_LEVELS = {"DEBUG", "INFO", "WARNING", "ERROR", "CRITICAL"}


@dataclass(frozen=True)
class Settings:
    environment: str
    log_level: str


def get_settings() -> Settings:
    environment = os.getenv("APP_ENV", "development").strip().lower()
    log_level = os.getenv("LOG_LEVEL", "INFO").strip().upper()

    if environment not in _ALLOWED_ENVIRONMENTS:
        raise RuntimeError("APP_ENV must be one of development, test, or production")
    if log_level not in _ALLOWED_LOG_LEVELS:
        raise RuntimeError("LOG_LEVEL must be a valid Python logging level")

    return Settings(environment=environment, log_level=log_level)
