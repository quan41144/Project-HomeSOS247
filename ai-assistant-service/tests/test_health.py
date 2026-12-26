from fastapi.testclient import TestClient

from app.main import app, create_app


def test_health_returns_up() -> None:
    with TestClient(app) as client:
        response = client.get("/health")

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "UP"
    assert body["service"] == "ai-assistant-service"
    assert body["version"] == "0.0.1"


def test_app_factory_creates_independent_instance() -> None:
    other = create_app()
    assert other is not app
