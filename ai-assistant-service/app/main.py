from __future__ import annotations

import hmac
from datetime import datetime, timezone
from typing import Any

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, StreamingResponse
from pydantic import BaseModel, Field

from app.ai_service import generate_reply, stream_reply_sse
from app.config import Settings, get_settings

APP_VERSION = "0.0.1"


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=4000)
    conversation_id: str | None = None


def _error(status_code: int, error_code: str, message: str) -> JSONResponse:
    return JSONResponse(
        status_code=status_code,
        content={
            "success": False,
            "message": message,
            "errorCode": error_code,
            "data": None,
            "timestamp": datetime.now(timezone.utc).isoformat(),
        },
    )


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or get_settings()
    application = FastAPI(
        title="HomeSOS 247 AI Assistant",
        version=APP_VERSION,
        docs_url="/docs" if settings.app_env != "production" else None,
        redoc_url=None,
    )

    @application.middleware("http")
    async def internal_token_guard(request: Request, call_next):
        # Healthcheck của Docker/CI không cần token; mọi route khác bắt buộc
        # X-Internal-Token do api-gateway gắn vào.
        if request.url.path == "/health":
            return await call_next(request)
        expected = settings.internal_service_token
        provided = request.headers.get("x-internal-token", "")
        if not expected or not provided or not hmac.compare_digest(provided, expected):
            return _error(403, "FORBIDDEN_BYPASS", "Missing or invalid X-Internal-Token")
        return await call_next(request)

    @application.exception_handler(RequestValidationError)
    async def validation_exception_handler(_request: Request, _exc: RequestValidationError):
        return _error(400, "VALIDATION_ERROR", "Dữ liệu đầu vào không hợp lệ")

    @application.get("/health")
    def health() -> dict[str, Any]:
        return {
            "status": "UP",
            "service": "ai-assistant-service",
            "version": APP_VERSION,
            "provider": settings.ai_provider,
            "chatModel": settings.gemini_model,
            "embeddingModel": settings.gemini_embedding_model,
            "embeddingDimensions": settings.gemini_embedding_dimensions,
        }

    @application.post("/api/v1/ai/chat", response_model=None)
    async def chat(payload: ChatRequest, request: Request):
        user_id = request.headers.get("x-user-id", "").strip()
        if not user_id:
            return _error(401, "UNAUTHORIZED", "Missing X-User-Id header from gateway")
        reply = await generate_reply(settings, payload.message, user_id)
        headers = {
            "Cache-Control": "no-cache",
            "X-Accel-Buffering": "no",
            "Connection": "keep-alive",
        }
        return StreamingResponse(
            stream_reply_sse(reply),
            media_type="text/event-stream",
            headers=headers,
        )

    @application.post("/internal/ai/sync-catalog")
    async def sync_catalog(request: Request) -> JSONResponse:
        raw_body = await request.body()
        items: list[Any] = []
        if raw_body:
            try:
                payload = await request.json()
                if isinstance(payload, dict) and isinstance(payload.get("items"), list):
                    items = payload["items"]
            except ValueError:
                return _error(400, "BAD_REQUEST", "Body JSON không hợp lệ")
        return JSONResponse(
            status_code=200,
            content={
                "success": True,
                "message": "Skeleton sync-catalog (Sprint AI sẽ embed 768d và lưu pgvector)",
                "errorCode": None,
                "data": {
                    "accepted": len(items),
                    "embedded": 0,
                    "status": "skeleton",
                },
                "timestamp": datetime.now(timezone.utc).isoformat(),
            },
        )

    return application


app = create_app()
