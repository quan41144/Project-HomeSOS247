# Hướng dẫn hoàn thiện đầu ra Task 8 — Test chuyển khoản VietQR 5.000 đ với SePay + ngrok

- **Ngày tạo:** 30/12/2026
- **Mục tiêu:** hoàn thiện đầu ra còn thiếu duy nhất của Task Ngày 11–12: **biên bản test webhook thật 5.000 đ** với SePay, ghi vào [bien_ban_test_webhook_5000d.md](file:///D:/Rikkei/ThucTap/HomeSOS247/docs/bien_ban_test_webhook_5000d.md).
- **Điều kiện đã có:** tài khoản SePay; mã nguồn `payment-service` đã xong (43 test xanh + smoke Docker Compose ĐẠT); Gateway đã whitelist `POST /api/v1/webhooks/**`.

> ⚠️ **Không commit secret** (`SEPAY_API_KEY`, `SEPAY_HMAC_SECRET`, `.env`) lên git. Khi chụp màn hình/ngrok/log để đưa vào biên bản phải che `Authorization: Apikey ...` và token ngrok.

---

## 1. Chuẩn bị SePay (trên Dashboard SePay)

1. Đăng nhập [SePay Dashboard](https://my.sepay.vn/) → mục **Tích hợp → Webhooks** (hoặc **Cấu hình → Webhooks**).
2. Ghi lại **API Key** của webhook (dùng cho header `Authorization: Apikey <key>`).
   - Nếu SePay cho phép chọn **Chữ ký HMAC-SHA256** (`X-SePay-Signature`), có thể dùng thay thế hoặc dùng song song — code đã hỗ trợ cả hai (mục 4).
3. Ghi lại **tài khoản ngân hàng đã liên kết SePay** (ví dụ MB `0123456789`, Vietcombank, ACB, TPBank, VietinBank, BIDV…): cần điền đúng vào `.env` để QR sinh ra trỏ đúng tài khoản nhận.
4. Chưa thêm URL webhook ngay — làm sau khi có URL ngrok ở bước 3.

---

## 2. Cập nhật `.env` (local, không commit)

Mở file `.env` ở thư mục gốc repo và điền:

```dotenv
# Tài khoản ngân hàng liên kết SePay (dùng để sinh ảnh VietQR img.vietqr.io)
PAYMENT_VIETQR_BANK_CODE=MB            # mã ngân hàng: MB, VCB, ACB, TPB, VPB, ICB, BIDV, STB, HDB...
PAYMENT_VIETQR_ACCOUNT_NO=<số tài khoản nhận>
PAYMENT_VIETQR_ACCOUNT_NAME=<TEN CHU TAI KHOAN>
PAYMENT_VIETQR_TEMPLATE=compact2

# Xác thực webhook SePay (điền 1 hoặc cả 2; code chấp nhận nếu MỘT trong hai hợp lệ)
SEPAY_API_KEY=<API Key lấy ở SePay Dashboard>
SEPAY_HMAC_SECRET=                     # để trống nếu chỉ dùng API Key; nếu SePay bật HMAC thì điền secret
PAYMENT_WEBHOOK_SIMULATION_ENABLED=false
```

Sau khi sửa `.env`, cần **rebuild lại `payment-service`** vì code `WebhookSignatureVerifier` vừa được cập nhật (hỗ trợ header `X-SePay-Signature` và chấp nhận API Key hoặc HMAC khi cấu hình cả hai):

```powershell
cd D:\Rikkei\ThucTap\HomeSOS247
# Bật Docker Desktop trước nếu chưa chạy
docker compose --env-file .env up -d --build payment-service
docker compose --env-file .env ps
```

Kiểm tra nhanh `payment-service` đã nhận secret (không in giá trị):

```powershell
docker exec homesos-payment printenv | Select-String '^(SEPAY_API_KEY|SEPAY_HMAC_SECRET|PAYMENT_VIETQR_)' | ForEach-Object { $_.Line -replace '=(.+)$','=<set>' }
```

---

## 3. Cài và chạy ngrok (tunnel HTTPS → Gateway :8080)

Máy hiện **chưa cài ngrok** và không có `winget`; cài thủ công:

1. Tải bản Windows từ <https://ngrok.com/download> (file zip), giải nén `ngrok.exe` vào ví dụ `C:\ngrok\ngrok.exe` (hoặc thêm thư mục đó vào `PATH`).
2. Tạo tài khoản miễn phí tại <https://dashboard.ngrok.com/> → copy **Authtoken**.
3. Cấu hình token và lấy **1 domain tĩnh miễn phí** (Cloud Edge → Domains → Claim/Create Domain, dạng `abc-xyz.ngrok-free.app`) để không phải sửa URL webhook mỗi lần khởi động lại:

```powershell
C:\ngrok\ngrok.exe config add-authtoken "<AUTHTOKEN>"
C:\ngrok\ngrok.exe http --domain=abc-xyz.ngrok-free.app 8080
```

- Cổng **8080 là `api-gateway`** (không trỏ thẳng 8083); Gateway sẽ tự gắn `X-Internal-Token` khi chuyển tiếp vào `payment-service` cho route public `POST /api/v1/webhooks/**`.
- Kiểm tra tunnel: mở <http://127.0.0.1:4040> (Traffic Inspector) hoặc:

```powershell
curl.exe -sS http://127.0.0.1:4040/api/tunnels
```

- URL webhook đầy đủ sẽ là:

```text
https://abc-xyz.ngrok-free.app/api/v1/webhooks/sepay
```

> Ghi chú: ngrok free có thể hiện trang cảnh báo khi mở bằng trình duyệt, nhưng webhook POST JSON từ SePay không bị ảnh hưởng. Giữ cửa sổ ngrok chạy trong suốt quá trình test.

---

## 4. Đăng ký webhook trên SePay

Trên SePay Dashboard → **Webhooks** → **Thêm webhook**:

| Trường | Giá trị |
|---|---|
| URL | `https://abc-xyz.ngrok-free.app/api/v1/webhooks/sepay` |
| Sự kiện | Tiền vào / Giao dịch ngân hàng (`transferType = in`) |
| Xác thực | API Key (`Authorization: Apikey <SEPAY_API_KEY>`) — hoặc chọn HMAC nếu có và điền `SEPAY_HMAC_SECRET` |
| Tài khoản nhận | Tài khoản ngân hàng đã liên kết (trùng `PAYMENT_VIETQR_ACCOUNT_NO`) |

> Lưu ý: nếu bấm nút **"Gửi thử/Test webhook"** của SePay, payload mẫu không chứa mã `HS247...` sẽ đi qua pipeline và được ghi nhận vào `bank_transfers` + `unmatched_bank_transfers` (`INVALID_CONTENT`), **không cộng tiền**. Điều này chứng minh endpoint hoạt động và "không mất dấu chuyển khoản lệch"; nếu muốn biên bản gọn, có thể xoá dòng test đó sau khi ghi chú, hoặc chỉ test bằng giao dịch thật.

---

## 5. Sinh QR 5.000 đ và chuyển khoản thật

### Cách nhanh (khuyến nghị) — dùng script có sẵn

Script sẽ đăng nhập tài khoản smoke, tạo mã VietQR `WALLET_TOPUP` 5.000 đ qua Gateway, in thông tin QR, chờ webhook tới khi trạng thái `PAID`, rồi in snapshot DB phục vụ biên bản:

```powershell
cd D:\Rikkei\ThucTap\HomeSOS247
.\infra\scripts\sepay-e2e-test.ps1
```

- Mặc định dùng tài khoản smoke `0998887771 / SmokePass@2026!` (đã xác minh email trong lần smoke trước). Nếu đổi tài khoản: `-Phone ... -Password ...`.
- Script in ra `paymentCode`, `transferContent`, `qrImageUrl`, `expiresAt` (14 phút).
- Mở `qrImageUrl` (ảnh QR VietQR) trên điện thoại/trình duyệt, **quét QR bằng app ngân hàng** (hoặc chuyển khoản thủ công đúng số tài khoản + số tiền **5.000 đ** + nội dung chứa đúng `paymentCode`, ví dụ `HS247...`).
- Giữ script chạy: khi SePay gửi webhook về ngrok → Gateway → `payment-service`, script sẽ báo `PAID`, số dư `real_balance` tăng đúng 5.000 và in bảng DB.

### Cách thủ công (nếu không dùng script)

```powershell
# 1) Đăng nhập lấy token
$login = Invoke-RestMethod -Method Post -Uri 'http://localhost:8080/api/v1/auth/login' `
  -ContentType 'application/json' `
  -Headers @{'X-Device-Id'='manual-test';'X-Device-Name'='Manual';'X-Device-Platform'='DESKTOP'} `
  -Body (@{phoneNumber='0998887771';password='SmokePass@2026!'} | ConvertTo-Json -Compress)
$token = $login.data.accessToken

# 2) Tạo mã VietQR 5.000 đ
$qr = Invoke-RestMethod -Method Post -Uri 'http://localhost:8080/api/v1/vietqr/generate' `
  -ContentType 'application/json' `
  -Headers @{Authorization="Bearer $token"; 'Idempotency-Key'="manual-$(Get-Random)"} `
  -Body (@{purpose='WALLET_TOPUP';amount=5000} | ConvertTo-Json -Compress)
$qr.data | Format-List paymentCode, transferContent, qrImageUrl, expiresAt

# 3) Theo dõi log webhook
docker logs -f homesos-payment
```

Khi SePay gọi vào, log sẽ có dòng `Webhook matched provider=SEPAY providerTxId=... paymentCode=HS247... paymentId=...` và HTTP trả `200`.

---

## 6. Kiểm tra kết quả & thu bằng chứng cho biên bản

1. **API ví sau khi nạp:**
   ```powershell
   Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/wallets/me' -Headers @{Authorization="Bearer $token"} | ConvertTo-Json -Depth 5
   ```
   → `realBalance` tăng đúng 5.000.
2. **Snapshot DB** (script đã in sẵn; hoặc chạy tay):
   ```powershell
   docker exec homesos-postgres psql -U postgres -d payment_db -c "select provider, provider_tx_id, transfer_type, amount, content, account_number, transfer_time, match_status, processed_at from bank_transfers order by created_at desc limit 3;"
   docker exec homesos-postgres psql -U postgres -d payment_db -c "select payment_code, purpose, amount, status, expires_at, paid_at from vietqr_payment_codes order by created_at desc limit 3;"
   docker exec homesos-postgres psql -U postgres -d payment_db -c "select transaction_type, pocket, direction, amount, balance_after_real, balance_after_demo, bank_transfer_id, created_at from wallet_transactions order by created_at desc limit 5;"
   ```
   Hoặc xem trực tiếp qua API Admin mới (thay cho SQL, dùng token ADMIN qua Gateway):
   ```powershell
   # Danh sách giao dịch ngân hàng (lọc provider/matchStatus) + chi tiết có rawPayload
   Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/payments/admin/bank-transfers?provider=SEPAY&matchStatus=MATCHED&page=0&size=20' -Headers @{Authorization="Bearer $adminToken"} | ConvertTo-Json -Depth 6
   Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/payments/admin/bank-transfers/<bankTransferId>' -Headers @{Authorization="Bearer $adminToken"} | ConvertTo-Json -Depth 6
   # Danh sách sự kiện webhook (lọc provider/providerTxId) + chi tiết có rawPayload
   Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/payments/admin/webhook-events?provider=SEPAY&providerTxId=<id>&page=0&size=20' -Headers @{Authorization="Bearer $adminToken"} | ConvertTo-Json -Depth 6
   Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/payments/admin/webhook-events/<eventId>' -Headers @{Authorization="Bearer $adminToken"} | ConvertTo-Json -Depth 6
   ```
3. **Traffic Inspector ngrok** (`http://127.0.0.1:4040`): mở request `POST /api/v1/webhooks/sepay` → chụp lại headers + JSON body; **che giá trị `Authorization: Apikey ...`** trước khi lưu ảnh.
4. **Chống trùng `provider_tx_id`:** trên SePay Dashboard → lịch sử webhook của giao dịch vừa rồi → **Gửi lại (Resend)**. Kiểm tra:
   - Log `payment-service` có `DUPLICATE` / không có dòng `Webhook matched` mới.
   - `select count(*) from bank_transfers where provider_tx_id='<id>';` = 1.
   - `real_balance` không tăng lần 2.
5. **Kịch bản bổ sung nên test (để biên bản đầy đủ MUST):**
   - **Sai số tiền / sai nội dung:** tạo mã 5.000 đ mới rồi chuyển 4.000 đ hoặc nội dung không có `HS247...` → kiểm tra `unmatched_bank_transfers` có bản ghi `PENDING` (`AMOUNT_MISMATCH` / `INVALID_CONTENT` / `CODE_NOT_FOUND`), `bank_transfers` vẫn lưu đủ. Nếu chuyển 4.000 đ, tiền vẫn vào tài khoản ngân hàng thật và nằm chờ Admin đối soát.
   - **Thanh toán trễ (`LATE_PAYMENT_REFUND`):** tạo mã, chờ hết 14 phút (hoặc cập nhật tạm `expires_at`/`created_at` trong DB test), chuyển 5.000 đ → webhook phải ghi `wallet_transactions` loại `LATE_PAYMENT_REFUND` vào `real_balance`, `bank_transfers.match_status = 'LATE_REFUND'`, không ghi `REAL_PAYMENT`, không tính doanh thu.
   - **Đơn hàng `ORDER_PAYMENT` qua VietQR (tuỳ chọn):** gọi `POST /api/v1/vietqr/generate` với `purpose=ORDER_PAYMENT, orderId=<uuid>, orderType=PURCHASE_ORDER, amount=5000` → khi PAID sẽ có 2 dòng `TOPUP_VIETQR` + `REAL_PAYMENT` cùng `entry_group_id`, `payment_allocations` túi `REAL`, doanh thu thực thu ghi nhận từ `REAL_PAYMENT`.
6. **Dọn dẹp sau test:** tắt ngrok, xoá webhook tạm trên SePay (nếu không dùng nữa), không để secret trong shell history/ảnh chụp.

---

## 7. Điền biên bản & cập nhật task

1. Ghi toàn bộ kết quả thật (mã giao dịch, `provider_tx_id`, thời gian, payload đã che secret, snapshot DB, kết quả resend webhook) vào [bien_ban_test_webhook_5000d.md](file:///D:/Rikkei/ThucTap/HomeSOS247/docs/bien_ban_test_webhook_5000d.md).
2. Cập nhật báo cáo [bao_cao_ra_soat_ngay11_12_payment_service.md](file:///D:/Rikkei/ThucTap/HomeSOS247/docs/bao_cao_ra_soat_ngay11_12_payment_service.md) lên **100%** sau khi biên bản có đủ bằng chứng.
3. Trong `docs/Danh_sach_task.xlsx` (sheet **Task**, dòng 9 — STT 8, `[BE] payment-service (lõi)`), điền link `docs/bien_ban_test_webhook_5000d.md` + commit hash vào cột **H9** (cột kết quả/link hiện đang trống).
4. Commit phần code bổ sung (`WebhookSignatureVerifier` + test + script + docs) rồi push `feat/infra-p0`.
