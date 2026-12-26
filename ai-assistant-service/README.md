# ai-assistant-service

Skeleton Python 3.12 / FastAPI cho Trợ lý AI (`:8090` → `ai_db` pgvector).

- `GET /health`: healthcheck cho Docker Compose / CI.
- Chạy test:

```bash
cd ai-assistant-service
pip install -r requirements.txt -r requirements-dev.txt
pytest -q
```

- Chạy local: `uvicorn app.main:app --port 8090 --workers 1`.

Các phần nghiệp vụ (seed tri thức 5 nhóm thiết bị, `POST /internal/ai/sync-catalog`, RAG Safety-First/60s, SSE, Vision, `google-genai`) sẽ được bổ sung trong Sprint AI.
