# Hợp đồng API nội bộ `commerce-service` ↔ `payment-service` (Task 8)

- **Phiên bản:** v1 (29/12/2026)
- **Base URL nội bộ:** `http://payment-service:8083` (hoặc `http://localhost:8083` khi chạy local)
- **Xác thực bắt buộc:** header `X-Internal-Token: ${INTERNAL_SERVICE_TOKEN}`
- **Idempotency bắt buộc:** header `Idempotency-Key` (tối đa 120 ký tự) trên `POST /charge` và `POST /refund`.
  - Cùng key + cùng payload → trả lại đúng response cũ, header `Idempotent-Replayed: true`.
  - Cùng key + khác payload → `409 IDEMPOTENCY_CONFLICT`.
  - Request đồng thời cùng key → chỉ 1 giao dịch được tạo; request còn lại chờ/replay hoặc `409 IDEMPOTENCY_IN_PROGRESS` nếu quá thời gian chờ.
- **Định dạng response:** `ApiResponse<T>` chuẩn `common-lib`:
  `{ "success": boolean, "message": string, "errorCode": string|null, "data": T|null, "timestamp": ISO-8601 }`
- **Tiền tệ:** số nguyên `BIGINT` VND (không dùng số thực).

## 1. `POST /internal/payments/charge`

Tạo và (với `WALLET`) thực hiện thanh toán đơn hàng.

**Request headers:** `X-Internal-Token`, `Idempotency-Key` (bắt buộc)

**Request body:**
```json
{
  "userId": "uuid",
  "purpose": "ORDER_PAYMENT",
  "method": "WALLET | VIETQR | CASH",
  "amount": 50000,
  "orderId": "uuid",
  "orderType": "PURCHASE_ORDER | SERVICE_ORDER | DEBT_PAYMENT",
  "targetOrderId": "uuid|null",
  "note": "string|null"
}
```

- `purpose` hiện chỉ chấp nhận `ORDER_PAYMENT`; `orderId` và `orderType` bắt buộc.
- `WALLET`: tiêu `demo_balance` trước, thiếu mới tiêu `real_balance`; khóa ví bằng `SELECT ... FOR UPDATE`; ghi `wallet_transactions` append-only + `payment_allocations` theo túi.
- `VIETQR`: tạo `Payment(PENDING)` + mã VietQR hạn 14 phút (`expires_at = created_at + 14m`), trả `vietQr` trong response.
- `CASH`: tạo `Payment(PENDING, method=CASH)` (3 bước xác nhận/đối soát thuộc SHOULD Ngày 15; chưa tính doanh thu tới khi `cash_admin_reconciled_at` có giá trị).

**Response 200 (`data`):**
```json
{
  "paymentId": "uuid",
  "userId": "uuid",
  "orderId": "uuid",
  "orderType": "PURCHASE_ORDER",
  "purpose": "ORDER_PAYMENT",
  "method": "WALLET",
  "amount": 50000,
  "status": "COMPLETED | PENDING",
  "paidAt": "2026-12-29T09:00:00Z|null",
  "allocations": [
    { "pocket": "DEMO", "amount": 10000, "refundedAmount": 0 },
    { "pocket": "REAL", "amount": 40000, "refundedAmount": 0 }
  ],
  "missingAmount": null,
  "idempotencyKey": "key-goc",
  "vietQr": null
}
```

**Lỗi thường gặp:**
- `409 INSUFFICIENT_BALANCE` — `data: { missingAmount, amount, demoBalance, realBalance }` (không tạo payment, rollback toàn bộ). FE gọi `POST /api/v1/vietqr/generate` với `purpose=WALLET_TOPUP`, `amount=missingAmount`, `targetOrderId=orderId` để nạp phần thiếu, sau đó retry `charge` với **cùng `Idempotency-Key`** (hoặc key mới vì giao dịch trước đã rollback và key đã được dọn).
- `409 IDEMPOTENCY_CONFLICT` / `409 IDEMPOTENCY_IN_PROGRESS`
- `400 VALIDATION_ERROR` / `400 INVALID_CHARGE_REQUEST`

## 2. `POST /internal/payments/refund`

Hoàn tiền toàn bộ hoặc một phần theo đúng `payment_allocations` (ưu tiên hoàn túi `REAL` trước, còn lại hoàn túi `DEMO`).

**Request headers:** `X-Internal-Token`, `Idempotency-Key` (bắt buộc)

**Request body:**
```json
{
  "paymentId": "uuid",
  "amount": 20000,
  "reason": "ORDER_CANCELLED | DELIVERY_FAILED | DISPUTE_FULL | DISPUTE_PARTIAL | ADMIN_ADJUST",
  "refundedBy": "uuid|null",
  "note": "string|null"
}
```
- `amount` null = hoàn toàn bộ phần còn lại.
- Hoàn một phần nhiều lần: cộng dồn `payment_allocations.refunded_amount` và `payments.refunded_amount`; vượt quá phần còn lại → `409 REFUND_EXCEEDS_AMOUNT`.

**Response 200 (`data`):**
```json
{
  "refundId": "uuid",
  "paymentId": "uuid",
  "amount": 20000,
  "refundedRealAmount": 20000,
  "refundedDemoAmount": 0,
  "refundDestination": "WALLET_REAL | WALLET_DEMO | MIXED",
  "paymentStatus": "PARTIALLY_REFUNDED | REFUNDED",
  "paymentRefundedAmount": 20000,
  "idempotencyKey": "key-goc"
}
```

**Lỗi thường gặp:**
- `404 PAYMENT_NOT_FOUND`
- `409 PAYMENT_ALREADY_REFUNDED`, `409 PAYMENT_NOT_REFUNDABLE`, `409 REFUND_EXCEEDS_AMOUNT`
- `409 IDEMPOTENCY_CONFLICT`

## 3. `GET /internal/payments/{id}`

Trả trạng thái thanh toán, danh sách `allocations` và `refunds`. `404 PAYMENT_NOT_FOUND` nếu không tồn tại.

## 4. `GET /internal/payments/by-idempotency-key/{key}?scope=...`

- `scope`: `internal.payment.charge` | `internal.payment.refund` | `public.payment.wallet_pay` | `public.vietqr.generate` | `admin.wallet.credit`
- Trả snapshot response đã lưu khi key ở trạng thái `DONE`; `404 IDEMPOTENCY_NOT_FOUND` nếu chưa có/chưa xong.

## 5. Ghi chú tích hợp `commerce-service` (Task 9+)

- `commerce-service` không lưu số dư ví; mọi thao tác trừ/hoàn gọi sang `payment-service`.
- Sinh `Idempotency-Key` ổn định theo nghiệp vụ (ví dụ `charge:{orderId}`), lưu lại key để retry an toàn khi timeout mạng.
- Khi nhận `INSUFFICIENT_BALANCE`, dùng `data.missingAmount` để tạo VietQR nạp phần thiếu (`WALLET_TOPUP`) rồi retry charge.
- Xử lý sự kiện `payment_outbox_events` (`PAYMENT_COMPLETED`, `PAYMENT_REFUNDED`, `LATE_PAYMENT_REFUNDED`, `WALLET_ADMIN_CREDITED`) khi nối message broker/HTTP callback ở giai đoạn sau.
