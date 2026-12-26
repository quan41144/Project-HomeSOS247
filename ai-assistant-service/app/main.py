from __future__ import annotations

from fastapi import FastAPI

from app.config import get_settings

APP_VERSION = "0.0.1"


def create_app() -> FastAPI:
    settings = get_settings()
    application = FastAPI(
        title="HomeSOS 247 AI Assistant",
        version=APP_VERSION,
        docs_url="/docs" if settings.app_env != "production" else None,
        redoc_url=None,
    )

    @application.get("/health")
    def health() -> dict[str, str]:
        return {
            "status": "UP",
            "service": "ai-assistant-service",
            "version": APP_VERSION,
            "provider": settings.ai_provider,
        }

    return application


app = create_app()
