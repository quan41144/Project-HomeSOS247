# Biên bản kiểm thử webhook ngân hàng thật (SePay) — Giao dịch 5.000 VND

> **Trạng thái:** `CHỜ THỰC HIỆN` — mẫu biên bản điền sau khi chạy giao dịch thật 5.000 đ theo hướng dẫn [huong_dan_test_sepay_ngrok.md](file:///D:/Rikkei/ThucTap/HomeSOS247/docs/huong_dan_test_sepay_ngrok.md). **Không tự bịa số liệu**; mọi giá trị `<...>` phải lấy từ log/DB/ngrok Traffic Inspector của lần test thật.

## 1. Thông tin môi trường

| Hạng mục | Giá trị |
|---|---|
| Ngày giờ test (UTC+7) | `<YYYY-MM-DD HH:mm:ss>` |
| Người thực hiện | `<Tên>` |
| Nhánh / commit | `feat/infra-p0` @ `<commit hash>` |
| Provider | **SePay** |
| Cổng nhận webhook công khai | `https://<domain>.ngrok-free.app/api/v1/webhooks/sepay` (ngrok → Gateway `http://localhost:8080`) |
| Ngân hàng liên kết SePay | `<MB / VCB / ACB / ...> — STK <account_no> — <account_name>` |
| Phương thức xác thực | `API Key (Authorization: Apikey ***)` / `HMAC-SHA256 (X-SePay-Signature)` |
| Tài khoản khách test (smoke) | `phone=0998887771`, `userId=<uuid>` |
| Cấu hình | `PAYMENT_VIETQR_BANK_CODE=<...>`, `PAYMENT_WEBHOOK_SIMULATION_ENABLED=false` |

## 2. Các bước thực hiện

1. Khởi động Docker Compose (`docker compose --env-file .env up -d --build payment-service`), xác nhận `homesos-payment`, `homesos-api-gateway`, `homesos-postgres` healthy.
2. Chạy ngrok trỏ cổng `8080`, đăng ký URL webhook trên SePay Dashboard (mục 4 hướng dẫn).
3. Chạy `.\infra\scripts\sepay-e2e-test.ps1` để đăng nhập, tạo mã VietQR `WALLET_TOPUP` 5.000 đ, nhận về `paymentCode`, `qrImageUrl`, `expiresAt`.
4. Quét QR (hoặc chuyển khoản thủ công) **đúng 5.000 VND** với nội dung chứa đúng `paymentCode`.
5. Quan sát webhook tới `payment-service`, kiểm tra trạng thái mã `PAID`, số dư ví, DB và log.
6. Gửi lại webhook (Resend trên SePay Dashboard) để kiểm tra chống trùng `provider_tx_id`.
7. (Bổ sung MUST) Thực hiện thêm kịch bản sai số tiền/sai nội dung → `unmatched_bank_transfers`; và kịch bản trễ hạn → `LATE_PAYMENT_REFUND`.

## 3. Kết quả giao dịch 5.000 VND

| Hạng mục | Giá trị thực tế |
|---|---|
| `payment_code` | `HS247...` |
| `amount` (VND) | `5000` |
| Thời điểm tạo mã (`created_at`) | `<...>` |
| `expires_at` (hạn 14 phút) | `<...>` |
| Thời điểm chuyển khoản ngân hàng (`transactionDate`) | `<...>` |
| Thời điểm SePay gửi webhook (ngrok Traffic Inspector) | `<...>` |
| Thời điểm `payment-service` xử lý (`processed_at`) | `<...>` |
| HTTP response trả SePay | `200` — `status=MATCHED`, `matchStatus=MATCHED` |
| `provider_tx_id` (SePay `id`) | `<...>` |
| `reference_code` ngân hàng (SePay `referenceCode`) | `<...>` |
| `content` nhận được | `<...HS247...>` |
| Trạng thái `vietqr_payment_codes.status` | `PAID`, `paid_at=<...>` |
| Trạng thái `payments.status` | `COMPLETED`, `paid_at=<...>` |
| `wallets` trước → sau | `real_balance: <before> → <after> (+5000)`, `demo_balance: <before> → <after>` |
| `wallet_transactions` mới | `transaction_type=TOPUP_VIETQR`, `pocket=REAL`, `direction=CREDIT`, `amount=5000`, `bank_transfer_id=<uuid>` |
| `unmatched_bank_transfers` | `0` dòng cho giao dịch này |

### 3.1. Payload webhook thật (đã che secret)

```json
{
  "id": "<provider_tx_id>",
  "gateway": "<tên ngân hàng>",
  "transactionDate": "<YYYY-MM-DD HH:mm:ss>",
  "accountNumber": "<account_no đã che 2-4 số cuối nếu cần>",
  "code": null,
  "content": "<nội dung CK chứa HS247...>",
  "transferType": "in",
  "description": "<mô tả>",
  "transferAmount": 5000,
  "accumulated": "<...>",
  "referenceCode": "<mã tham chiếu NH>"
}
```

> Headers đã che: `Authorization: Apikey ***` (hoặc `X-SePay-Signature: sha256=***`). `X-Internal-Token` do Gateway tự gắn, không có trong request gốc từ SePay.

### 3.2. Log `payment-service` (trích đoạn)

```text
<dán log thật: Webhook matched provider=SEPAY providerTxId=... paymentCode=... paymentId=...>
```

## 4. Kiểm tra chống trùng `provider_tx_id`

- Thao tác: gửi lại webhook (SePay → Resend) cho đúng giao dịch trên.
- Kết quả mong đợi / thực tế:
  - HTTP `200`, response `duplicate=true` (`DUPLICATE` / `DUPLICATE_PROVIDER_TX_ID`).
  - `select count(*) from bank_transfers where provider='SEPAY' and provider_tx_id='<provider_tx_id>';` = **1**.
  - `select count(*) from wallet_transactions where bank_transfer_id=(select id from bank_transfers where provider_tx_id='<...>');` = **1**.
  - `wallets.real_balance` **không tăng lần 2** (`<...>`).
- Log trích đoạn: `<...>`

## 5. Kết quả kịch bản bổ sung (MUST)

### 5.1. Chuyển khoản sai tiền / sai nội dung → `unmatched_bank_transfers`

| Hạng mục | Giá trị |
|---|---|
| `payment_code` tạo mới | `HS247...` (amount yêu cầu `5000`) |
| Số tiền chuyển thực tế | `<...>` (hoặc nội dung không chứa mã) |
| `provider_tx_id` | `<...>` |
| `bank_transfers.match_status` | `UNMATCHED` (vẫn lưu raw payload, không mất dấu) |
| `unmatched_bank_transfers.reason` | `AMOUNT_MISMATCH` / `INVALID_CONTENT` / `CODE_NOT_FOUND` |
| `unmatched_bank_transfers.status` | `PENDING` |
| Ví `real_balance` | Không thay đổi |
| HTTP trả SePay | `200` (tránh retry storm) |

### 5.2. Chuyển khoản trễ sau khi mã hết hạn → `LATE_PAYMENT_REFUND`

| Hạng mục | Giá trị |
|---|---|
| `payment_code` đã hết hạn 14 phút | `HS247...` |
| `provider_tx_id` | `<...>` |
| `bank_transfers.match_status` | `LATE_REFUND` |
| `wallet_transactions.transaction_type` | `LATE_PAYMENT_REFUND` (`REAL`, `CREDIT`, `+amount`, gắn `bank_transfer_id`) |
| `wallets.real_balance` | Tăng đúng `<amount>` |
| Doanh thu thực thu (`REAL_PAYMENT`) | **Không** thay đổi (loại trừ `LATE_PAYMENT_REFUND`) |
| `unmatched_bank_transfers` | Không tạo dòng mới |

## 6. Bằng chứng đính kèm

- [ ] Ảnh chụp QR đã tạo (hoặc link `qrImageUrl`) + thông báo chuyển khoản thành công từ app ngân hàng (đã che số dư/tài khoản nếu cần).
- [ ] Ảnh/JSON request webhook thật từ ngrok Traffic Inspector (`http://127.0.0.1:4040`), đã che API Key/chữ ký.
- [ ] Log `docker logs homesos-payment` (dòng `Webhook matched` + dòng `DUPLICATE` khi resend).
- [ ] Output snapshot DB của `infra/scripts/sepay-e2e-test.ps1` (bảng `bank_transfers`, `vietqr_payment_codes`, `payments`, `wallet_transactions`, `wallets`, `unmatched_bank_transfers`).

## 7. Kết luận

- [ ] Webhook SePay thật đã xác thực đúng (API Key/HMAC) và đi qua Gateway không cần JWT.
- [ ] Giao dịch thật 5.000 VND được ghi nhận đúng: `bank_transfers` + `vietqr_payment_codes=PAID` + `payments=COMPLETED` + `wallet_transactions=TOPUP_VIETQR` + `real_balance +5000`.
- [ ] Gửi lại webhook cùng `provider_tx_id` không cộng tiền lần 2 (`UNIQUE` chống trùng hoạt động).
- [ ] Chuyển khoản lệch/sai nội dung được lưu vào `unmatched_bank_transfers` (không mất dấu dòng tiền).
- [ ] Thanh toán trễ được hoàn `real_balance` với `LATE_PAYMENT_REFUND` và không tính doanh thu.

**Người thực hiện:** `<Tên>` — **Ngày:** `<YYYY-MM-DD>`
