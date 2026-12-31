# ADR — Quyết định thiết kế lõi `payment-service` (Task 8)

- **Ngày:** 29/12/2026
- **Trạng thái:** Accepted
- **Phạm vi:** `backend/payment-service` (`payment_db`)

## ADR-1: Ví 2 túi (`real_balance`, `demo_balance`) + sổ cái append-only

- **Quyết định:** `wallets` lưu `real_balance` và `demo_balance` kiểu `BIGINT` VND, CHECK `>= 0`. Mọi biến động tiền ghi vào `wallet_transactions` append-only (trigger chặn `UPDATE`/`DELETE`/`TRUNCATE`). Mỗi dòng có `entry_group_id` gom các bút toán cùng một giao dịch logic và `counter_account` (tài khoản đối ứng kế toán kép).
- **Lý do:** đảm bảo không âm ví ở cả service và DB; truy vết đầy đủ; đối soát được `SUM(ledger) == wallet.balance` theo từng túi.
- **Hệ quả:** mọi thay đổi số dư bắt buộc đi qua `LedgerService.record`; sửa số dư thủ công trên DB sẽ bị job `ReconciliationService` phát hiện `MISMATCH`.

## ADR-2: Tiêu `demo_balance` trước rồi mới `real_balance`; hoàn ưu tiên `REAL`

- **Quyết định:** `AllocationCalculator.plan` (hàm thuần) tính `demoUsed = min(demo, amount)`, `realUsed = min(real, amount - demoUsed)`, `missingAmount`. Khi hoàn tiền một phần, ưu tiên hoàn vào túi `REAL` trước (`min(realRemaining, refundAmount)`), phần còn lại hoàn về `DEMO`; `payment_refunds.refund_destination` ghi `WALLET_REAL | WALLET_DEMO | MIXED`.
- **Lý do:** đúng đặc tả Task 8 ("tiêu demo_balance trước rồi real_balance", "payment_allocations hoàn đúng túi"); hoàn tiền một phần ưu tiên trả tiền thật cho khách là hành vi thân thiện và dễ giải thích khi khiếu nại.

## ADR-3: Đơn `VIETQR` (`ORDER_PAYMENT`) hạch toán 2 bút toán trong 1 transaction

- **Quyết định:** khi webhook khớp đơn `ORDER_PAYMENT` qua VietQR, ghi trong cùng `entry_group_id`:
  1. `TOPUP_VIETQR` CREDIT `REAL` (+amount)
  2. `REAL_PAYMENT` DEBIT `REAL` (−amount)
  Đồng thời tạo `payment_allocations` túi `REAL`.
- **Lý do:** sổ cái luôn cân bằng, `payment_allocations` luôn có `wallet_id NN`, doanh thu thực thu ghi nhận đúng từ `REAL_PAYMENT` mà không cần logic riêng cho VietQR.

## ADR-4: Chống trùng webhook bằng `UNIQUE (provider, provider_tx_id)` + inbox event

- **Quyết định:** dùng `INSERT ... ON CONFLICT DO NOTHING` vào `payment_webhook_events` (`UNIQUE(provider, event_key)`) và `bank_transfers` (`UNIQUE(provider, provider_tx_id)`) trước khi khớp. Nếu `ON CONFLICT` trả 0 → trả 200 idempotent (`duplicate=true`), không cộng tiền lần 2. Lọc `transfer_type = 'IN'`; luôn lưu `bank_transfers` (raw payload) trước; giao dịch lệch ghi `unmatched_bank_transfers`; giao dịch trễ (mã `EXPIRED`/`CANCELLED` hoặc `transfer_time > expires_at`) cộng `real_balance` với `LATE_PAYMENT_REFUND`.
- **Lý do:** webhook ngân hàng không có `Idempotency-Key`; dùng `ON CONFLICT DO NOTHING` tránh làm hỏng transaction PostgreSQL khi có request đồng thời; `transfer_time` của ngân hàng là mốc xét trễ công bằng khi webhook đến muộn vài giây.

## ADR-5: Idempotency chuẩn Stripe-style cho API nội bộ & `ADMIN_CREDIT`

- **Quyết định:** bảng `idempotency_keys` với `UNIQUE(scope, idempotency_key)`, lưu `request_hash` SHA-256, trạng thái `IN_PROGRESS → DONE`, `response_body` JSONB, TTL + job dọn hết hạn. Claim `IN_PROGRESS` trong transaction `REQUIRES_NEW`; lỗi nghiệp vụ dọn dòng `IN_PROGRESS` để retry được; trả header `Idempotent-Replayed`.
- **Lý do:** xử lý an toàn cả retry tuần tự lẫn đồng thời cùng key; phát hiện dùng lại key với payload khác (`409`).

## ADR-6: Bảo mật webhook & phân quyền

- **Quyết định:** Gateway whitelist `POST /api/v1/webhooks/**` (vẫn strip `X-User-*` và gắn `X-Internal-Token`); `payment-service` vẫn yêu cầu `X-Internal-Token` ở filter và tự verify chữ ký:
  - SePay: HMAC-SHA256 raw body (`X-SePay-Signature` hoặc `X-Signature`) hoặc API key (`Authorization: Apikey ...` / `X-Api-Key`); khi cấu hình cả hai (30/12/2026) chấp nhận nếu MỘT trong hai hợp lệ để tương thích mọi chế độ xác thực trên SePay Dashboard.
  - payOS: HMAC-SHA256 chuỗi sorted `k=v&...` của object `data`.
  - Kiểm tra `X-Timestamp` chống replay nếu có.
  - Chỉ ghi `payment_webhook_events` khi chữ ký hợp lệ (tránh attacker chiếm `event_key`).
- **Lý do:** phòng giả mạo webhook, replay và header spoofing.

## ADR-7: Outbox & đối soát vận hành (cải thiện thực tế)

- **Quyết định:** thêm `payment_outbox_events` (ghi sự kiện trong cùng transaction nghiệp vụ, publisher log + đánh dấu `PUBLISHED` làm placeholder) và `reconciliation_runs` + job đối soát định kỳ (`cron` cấu hình được) kiểm tra `SUM(ledger) == wallet balance` và `SUM(allocations) == payments.amount`.
- **Lý do:** tránh mất sự kiện khi tích hợp service khác; phát hiện sớm lệch sổ cái/số dư; có lịch sử chạy đối soát cho Admin.

## ADR-8: Chưa tích hợp nhà cung cấp webhook thật trong lần triển khai này

- **Quyết định:** cấu hình sẵn `PAYOS_CHECKSUM_KEY`, `SEPAY_HMAC_SECRET`, `SEPAY_API_KEY` (để trống mặc định) và endpoint nội bộ `POST /internal/payments/webhooks/simulate` chỉ bật khi `PAYMENT_WEBHOOK_SIMULATION_ENABLED=true`.
- **Lý do:** người dùng chưa có tài khoản payOS/SePay; giả lập đi qua cùng pipeline xử lý (`WebhookService`) để test end-to-end trước; biên bản giao dịch thật 5.000 đ vẫn là đầu ra còn treo cho tới khi có tài khoản và URL HTTPS.
