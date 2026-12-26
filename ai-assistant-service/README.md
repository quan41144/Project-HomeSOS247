# ai-assistant-service

Skeleton Python 3.12 / FastAPI cho Trợ lý AI (`:8090` → `ai_db` pgvector), không dùng ONNX/NumPy.

## Endpoints

| Method | Path | Bảo vệ | Mô tả |
|---|---|---|---|
| GET | `/health` | Public (Docker/CI healthcheck) | Trạng thái + provider/model chat/embedding |
| POST | `/api/v1/ai/chat` | `X-Internal-Token` + `X-User-Id` | SSE `text/event-stream` (`X-Accel-Buffering: no`), kết thúc `data: [DONE]`; dùng Gemini 2.5 Flash nếu `AI_PROVIDER=gemini`, mặc định mock, fallback an toàn khi lỗi/429 |
| POST | `/internal/ai/sync-catalog` | `X-Internal-Token` (Gateway chặn `/internal/**` từ ngoài) | Skeleton nhận danh sách `items` để Sprint AI embed 768d + lưu pgvector |

Mọi route trừ `/health` đều kiểm tra `X-Internal-Token` bằng so sánh hằng thời gian (`hmac.compare_digest`); thiếu/sai trả `403 FORBIDDEN_BYPASS`.

## Cấu hình chính (env)

- `AI_PROVIDER=mock|gemini` (mặc định `mock`)
- `GEMINI_API_KEY` (chỉ đọc từ env, không commit)
- `GEMINI_MODEL=gemini-2.5-flash`
- `GEMINI_EMBEDDING_MODEL=gemini-embedding-001`, `GEMINI_EMBEDDING_DIMENSIONS=768`
- `GEMINI_MAX_RETRIES=4`, `GEMINI_RETRY_BASE_SECONDS=1.0`
- `INTERNAL_SERVICE_TOKEN`, `AI_DB_*`

## Chạy & kiểm thử

```bash
cd ai-assistant-service
pip install -r requirements.txt -r requirements-dev.txt
pytest -q
uvicorn app.main:app --port 8090 --workers 1

# Spike embedding 768d: mock offline hoặc live (cần GEMINI_API_KEY trong env)
python scripts/spike_embedding.py --mock
AI_PROVIDER=gemini GEMINI_API_KEY=... python scripts/spike_embedding.py
```

Kết quả spike gần nhất: `docs/spike_gemini_embedding_768d.md`.
