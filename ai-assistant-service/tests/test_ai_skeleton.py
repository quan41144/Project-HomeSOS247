from __future__ import annotations

import json
import math

from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app

TOKEN = "test-internal-token-value"


def _client() -> TestClient:
    settings = Settings(
        _env_file=None,
        internal_service_token=TOKEN,
        ai_provider="mock",
        app_env="test",
    )
    return TestClient(create_app(settings))


def test_health_is_public_and_exposes_models() -> None:
    with _client() as client:
        response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "UP"
    assert body["provider"] == "mock"
    assert body["chatModel"] == "gemini-2.5-flash"
    assert body["embeddingModel"] == "gemini-embedding-001"
    assert body["embeddingDimensions"] == 768


def test_chat_requires_internal_token() -> None:
    with _client() as client:
        missing = client.post("/api/v1/ai/chat", json={"message": "Xin chào"})
        wrong = client.post(
            "/api/v1/ai/chat",
            headers={"X-Internal-Token": "wrong"},
            json={"message": "Xin chào"},
        )
    assert missing.status_code == 403
    assert missing.json()["errorCode"] == "FORBIDDEN_BYPASS"
    assert wrong.status_code == 403
    assert wrong.json()["errorCode"] == "FORBIDDEN_BYPASS"


def test_chat_requires_user_identity_from_gateway() -> None:
    with _client() as client:
        response = client.post(
            "/api/v1/ai/chat",
            headers={"X-Internal-Token": TOKEN},
            json={"message": "Xin chào"},
        )
    assert response.status_code == 401
    assert response.json()["errorCode"] == "UNAUTHORIZED"


def test_chat_streams_sse_without_buffering_headers() -> None:
    with _client() as client:
        response = client.post(
            "/api/v1/ai/chat",
            headers={"X-Internal-Token": TOKEN, "X-User-Id": "customer-uuid"},
            json={"message": "Bếp nhà tôi không nóng"},
        )
    assert response.status_code == 200
    assert response.headers["content-type"].startswith("text/event-stream")
    assert response.headers["x-accel-buffering"] == "no"
    assert "no-cache" in response.headers["cache-control"]
    assert "data: [DONE]" in response.text
    data_lines = [line[len("data: "):] for line in response.text.splitlines() if line.startswith("data: ") and line != "data: [DONE]"]
    assert data_lines
    first_chunk = json.loads(data_lines[0])
    assert first_chunk["type"] == "delta"
    assert first_chunk["content"]
    combined = "".join(json.loads(line)["content"] for line in data_lines)
    assert "mock" in combined


def test_chat_rejects_invalid_payload() -> None:
    with _client() as client:
        response = client.post(
            "/api/v1/ai/chat",
            headers={"X-Internal-Token": TOKEN, "X-User-Id": "customer-uuid"},
            json={"message": ""},
        )
    assert response.status_code == 400
    assert response.json()["errorCode"] == "VALIDATION_ERROR"


def test_internal_sync_catalog_requires_token_and_accepts_items() -> None:
    with _client() as client:
        no_token = client.post("/internal/ai/sync-catalog", json={"items": [1, 2]})
        response = client.post(
            "/internal/ai/sync-catalog",
            headers={"X-Internal-Token": TOKEN},
            json={"items": [{"id": 1}, {"id": 2}, {"id": 3}]},
        )
    assert no_token.status_code == 403
    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["data"]["accepted"] == 3
    assert body["data"]["status"] == "skeleton"


def test_mock_embedding_is_normalized_768() -> None:
    from app.gemini_client import mock_embedding

    vec = mock_embedding("máy lạnh", 768)
    assert len(vec) == 768
    assert math.isclose(math.sqrt(sum(v * v for v in vec)), 1.0, rel_tol=1e-9)
    assert vec == mock_embedding("máy lạnh", 768)
