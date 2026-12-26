# Spike `gemini-embedding-001` 768 chiều (L2-normalized)

- **Ngày chạy:** 26/12/2026
- **Script:** `ai-assistant-service/scripts/spike_embedding.py`
- **Model cấu hình:** `gemini-embedding-001`, `output_dimensionality=768`
- **Model chat cấu hình:** `gemini-2.5-flash` (`GEMINI_MODEL`)
- **Bảo mật:** chỉ đọc `GEMINI_API_KEY` từ biến môi trường, không ghi key vào source/log/tài liệu.

## Kết quả kiểm chứng tự động (offline mock)

Lệnh:

```bash
cd ai-assistant-service
python scripts/spike_embedding.py --mock
```

Kết quả thực tế:

```json
{
  "provider": "mock",
  "model": "gemini-embedding-001",
  "requestedDimensions": 768,
  "actualDimensions": 768,
  "l2Norm": 1.0,
  "rawNorm": 1.0,
  "attempts": 1,
  "elapsedMs": 2.63,
  "first5": [0.046087, -0.019813, -0.011493, -0.026687, 0.056778],
  "normalized": true
}
```

- Vector dài đúng **768 chiều**, chuẩn hóa L2 bằng toán học thuần Python (`math.fsum` + `math.sqrt`, không dùng numpy/ONNX), norm sau chuẩn hóa = **1.0**.
- Vector deterministic theo nội dung và khác nhau giữa các truy vấn khác nhau.

## Xử lý HTTP 429

- `embed_text_with_retry` phát hiện 429/RESOURCE_EXHAUSTED từ `code`, `status_code` hoặc thông điệp lỗi (kể cả exception bọc trong `__cause__`/`__context__`).
- Retry tối đa `GEMINI_MAX_RETRIES` (mặc định 4) với exponential backoff + jitter, ưu tiên header `Retry-After` nếu có, trần chờ 30–60 giây.
- Unit test `tests/test_gemini_client.py` mô phỏng 2 lần 429 rồi thành công: ghi nhận đúng 2 lần chờ (1s, 2s), `attempts = 3`, vector 768 chiều norm ~1; hết lượt retry thì raise lỗi; lỗi không phải 429 dừng ngay.
- Chat endpoint `/api/v1/ai/chat` khi gọi Gemini bị 429 sẽ fallback sang thông báo mock an toàn thay vì lỗi 500.

## Kết quả gọi API Gemini thật trong môi trường hiện tại

Đã chạy `AI_PROVIDER=gemini GEMINI_API_KEY=... python scripts/spike_embedding.py` với key người dùng cung cấp (qua biến môi trường, không nối vào lệnh lưu file).

- Môi trường chạy có biến `GOOGLE_GEMINI_BASE_URL` trỏ về proxy nội bộ (`http://127.0.0.1:<port>`).
- SDK `google-genai` gọi endpoint embedding qua proxy này và nhận **HTTP 404 Not Found** (`404 page not found`), không phải 429.
- Do đó chưa ghi nhận được vector live từ Google trong phiên này; lỗi 404 không thuộc diện retry của 429 nên script dừng ngay.
- Kiểm chứng còn lại: viết mock unit test cho retry 429/normalize; khi triển khai ở môi trường không đi qua proxy trên (VPS/Docker có mạng ra Google APIs), chạy lại `python scripts/spike_embedding.py` để lấy số đo latency/vector thật.
