# Spike `gemini-embedding-001` 768 chiều (L2-normalized)

- **Ngày chạy:** 27/12/2026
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

## Kết quả gọi API Gemini thật (live)

Chạy trực tiếp trên máy local bằng PowerShell (đã xóa `GOOGLE_GEMINI_BASE_URL`/`GEMINI_API_BASE_URL`, gọi thẳng `https://generativelanguage.googleapis.com`):

```powershell
cd ai-assistant-service
Remove-Item Env:GOOGLE_GEMINI_BASE_URL, Env:GEMINI_API_BASE_URL -ErrorAction SilentlyContinue
$env:AI_PROVIDER = 'gemini'
$env:GEMINI_API_KEY = '<key từ Google AI Studio>'
python scripts/spike_embedding.py
```

Kết quả thực tế (`attempts=1`, không gặp 429):

```json
{
  "provider": "gemini",
  "model": "gemini-embedding-001",
  "requestedDimensions": 768,
  "actualDimensions": 768,
  "l2Norm": 1.0,
  "rawNorm": 0.592372458,
  "attempts": 1,
  "elapsedMs": 3643.22,
  "normalized": true
}
```

- Vector live dài đúng **768 chiều**, `rawNorm = 0.592372458`, sau chuẩn hóa L2 bằng `math.fsum`/`math.sqrt` đạt **1.0** (`normalized = true`).
- Gọi trực tiếp endpoint Google thành công, không cần VPS; thời gian lần gọi đầu ~**3,64 giây** (gồm bắt tay TLS và gọi `embedContent`).
- Trước khi chạy đã xác nhận `GET https://generativelanguage.googleapis.com/v1beta/models/gemini-embedding-001` trả metadata hợp lệ (`embedContent` được hỗ trợ) khi không có biến proxy nội bộ.
- Lưu ý bảo mật: chỉ truyền key qua biến môi trường của phiên terminal, không ghi vào source/log/tài liệu; key từng xuất hiện trong chat/screenshot nên được thu hồi và tạo lại sau khi hoàn tất kiểm chứng.
