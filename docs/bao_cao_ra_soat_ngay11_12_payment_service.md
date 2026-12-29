# Báo cáo rà soát & kế hoạch Task Ngày 11–12 — payment-service (lõi)

- **Ngày rà soát:** 29/12/2026 (cập nhật % hoàn thành, đề xuất trong task và cải thiện thực tế)
- **Task:** STT 8 (Ngày 11–12) — `[BE] payment-service (lõi): Ví 2 túi, payment_allocations, VietQR + webhook thật (chống trùng provider_tx_id), unmatched tối thiểu và Doanh thu` — MUST, 4 điểm
- **Service & DB:** `backend/payment-service` (`:8083`) → `payment_db` (PostgreSQL 17, owner `payment_user`)
- **Nhánh:** `feat/infra-p0` (sau commit `1846e14`; toàn bộ thay đổi Task 8 đang ở working tree, chưa commit)
- **Tình trạng tiến độ:** đã trễ lịch kế hoạch Ngày 11–12 (hôm nay 29/12/2026); **đã triển khai xong lõi code + test** (cập nhật cuối ngày 29/12/2026), còn treo duy nhất đầu ra biên bản webhook thật 5.000 đ do chưa có tài khoản payOS/SePay và URL HTTPS công khai.
- **Yêu cầu nộp:** Link hoặc file — API payment-service kèm concurrency test không âm ví, test chống trùng `provider_tx_id` và biên bản test webhook thật (giao dịch thật 5.000 đ)

---

## 1. Tóm tắt trạng thái hiện tại

| Phạm vi | Hiện trạng (cập nhật 29/12/2026) |
|---|---|
| Service `payment-service` | **Đã triển khai lõi đầy đủ**: 10 bảng nghiệp vụ + outbox/reconciliation (12 bảng), entity/repository, service (`WalletService`, `PaymentService`, `LedgerService`, `IdempotencyService`, `VietQrService`, `WebhookService`, `WebhookSignatureVerifier`, `RevenueService`, `UnmatchedService`, `OutboxService`, `ReconciliationService`, `AllocationCalculator`), controller public + internal. |
| Database `payment_db` | Đã có `V2__payment_core_schema.sql` (Flyway) chạy sạch trên PostgreSQL 17 (Docker Compose) và PostgreSQL 18 local; trigger append-only `wallet_transactions`, CHECK số dư `>= 0`, CHECK audit `ADMIN_CREDIT`, UNIQUE `(provider, provider_tx_id)`, UNIQUE `(scope, idempotency_key)`, index revenue. |
| Gateway routing | `api-gateway/application.yml` route sẵn `/api/v1/wallets/**`, `/api/v1/payments/**`, `/api/v1/vietqr/**`, `/api/v1/revenue/**`, `/api/v1/webhooks/**` → `payment-service`; `JwtGatewayFilterTest` có ca 401 cho các path payment/wallet/vietqr/revenue. |
| Gateway auth webhook | **Đã bổ sung**: `POST /api/v1/webhooks/**` nằm trong `PUBLIC_POST_PATHS` của `JwtGatewayFilter` (chỉ POST; GET vẫn 401), vẫn strip `X-User-*` giả mạo; `JwtGatewayFilterTest` xanh. |
| Schema/ERD `payment_db` | `docs/ERD-payment-service.drawio` hoàn chỉnh (10 bảng nghiệp vụ, Crow's Foot, DAG không vòng FK), đồng bộ với migration và mục 5 báo cáo này. |
| Webhook provider thật | Đã có cấu hình `PAYMENT_PAYOS_*` / `PAYMENT_SEPAY_*` trong `application.yml`, `.env.example`, `docker-compose.yml` (secret để trống mặc định); verify chữ ký HMAC/API key + timestamp; endpoint giả lập `POST /internal/payments/webhooks/simulate` chỉ bật khi `PAYMENT_WEBHOOK_SIMULATION_ENABLED=true`. **Chưa có tài khoản thật + URL HTTPS nên chưa test giao dịch 5.000 đ thật.** |
| Docker & smoke | **Đã chạy đầy đủ**: 6/6 container healthy (`postgres`, `payment-service`, `user-staff-service`, `commerce-service`, `ai-assistant-service`, `api-gateway`); `infra/scripts/smoke-services.sh` ĐẠT toàn bộ; Flyway V1+V2 xanh trên PostgreSQL 17. Đã sửa 2 lỗi Dockerfile: `sharing=locked` cho Gradle cache mount và đổi runtime sang `eclipse-temurin:21-jdk-alpine` (do `21-jre-alpine` bị SIGBUS). Integration test chạy trên PostgreSQL 18 local tạm (`127.0.0.1:55432`, DB `payment_test`). |
| Ước lượng hoàn thành Task 8 | **~85–90%** (ước lượng ~90% khối lượng kỹ thuật: code + schema + test + tài liệu + Docker smoke đã xong); **3/4 đầu ra nghiệm thu đã đạt, còn thiếu duy nhất:** biên bản test webhook thật 5.000 đ với payOS/SePay thật. |

### 1.1. Breakdown % hoàn thành theo hạng mục MUST

| # | Hạng mục (theo yêu cầu Task 8) | Trạng thái | % khối lượng | Ghi chú |
|---|---|---|---:|---|
| 1 | Khung `payment-service` (Spring Boot, SecurityConfig, ping public/internal, Dockerfile, `V1__baseline.sql`, 3 test ping) | Hoàn thành | 100% (~5% tổng) | Đã nối vào nghiệp vụ |
| 2 | Routing `api-gateway` + ERD/tài liệu `payment_db` | Hoàn thành | 100% (~7% tổng) | ERD 10 bảng, whitelist POST webhook + test, ADR, contract nội bộ |
| 3 | Migration `V2__payment_core_schema.sql` + entity/repository (12 bảng, trigger append-only, CHECK, index) | Hoàn thành | 100% | Chạy Flyway sạch trên PostgreSQL 17 (Docker Compose) và PostgreSQL 18 local; `ddl-auto: validate` |
| 4 | Ví 2 túi tạo lười, trừ `demo` trước rồi `real`, ledger append-only, `payment_allocations` hoàn đúng túi, `SELECT ... FOR UPDATE`, `Idempotency-Key`, `ADMIN_CREDIT` vào demo | Hoàn thành | 100% | Có concurrency test, idempotency hash/replay/409, audit `ADMIN_CREDIT` |
| 5 | VietQR (`payment_code` hạn 14p) + webhook thật payOS/SePay + chống trùng `provider_tx_id UNIQUE` + `unmatched_bank_transfers` + `LATE_PAYMENT_REFUND` + nạp phần thiếu | Hoàn thành phần code/test | 85% | Signature verify payOS/SePay, dedupe `provider_tx_id`, unmatched, late refund, simulation endpoint; **thiếu test giao dịch thật 5.000 đ** |
| 6 | API doanh thu 2 dòng (`REAL_PAYMENT − REAL_PAYMENT_REFUND`, `DEMO_CREDIT − DEMO_CREDIT_REFUND`) + API đối soát admin + API nội bộ `/internal/payments/**` | Hoàn thành | 100% | Có `/api/v1/revenue/summary`, `/api/v1/revenue/daily`, unmatched admin resolve, reconciliation, internal charge/refund/get |
| 7 | Concurrency test không âm ví + test chống trùng `provider_tx_id` + test revenue/UTC+7 + test bảo mật | Hoàn thành | 100% | **43/43 test xanh** (`payment-service`), `api-gateway:test` xanh |
| 8 | Biên bản test webhook thật 5.000 đ (che secret) | Chưa làm | 0% | Đầu ra bắt buộc; bị chặn bởi tài khoản provider + URL HTTPS công khai |
| | **Tổng ước lượng** | **Lõi hoàn thành, thiếu biên bản thật** | **~85–90%** | Nếu tính đủ đầu ra bắt buộc nghiệm thu: còn 1 mục biên bản webhook thật 5.000 đ |

> Nhận xét nhanh: toàn bộ code chạy được, schema, test concurrency/dedupe/revenue/bảo mật và tài liệu đã hoàn thành; chỉ còn đầu ra **biên bản test webhook thật 5.000 đ** phụ thuộc tài khoản payOS/SePay + URL HTTPS công khai.

---

## 2. Phần này thuộc service nào?

Task 8 thuộc **`payment-service`** (`backend/payment-service`, port `:8083`, database `payment_db`, owner role `payment_user`). Đây là **nguồn sự thật dòng tiền độc lập** (money ledger) của hệ thống:
- `commerce-service` (Task 9, Task 12/13, Task 16/17) **không tự lưu số dư ví**; mọi thao tác trừ/hoàn/cộng/đối soát gọi sang `payment-service` qua `/internal/payments/**` kèm header `Idempotency-Key`.
- `user-staff-service` chỉ sở hữu danh tính/`users.id` (UUID) và consent; `payment-service` chỉ lưu `user_id` dạng tham chiếu logic, **không tạo FK vật lý chéo DB** (4 DB cô lập).
- `api-gateway` là nơi gắn `X-User-Id`, `X-User-Role`, `X-Internal-Token`; riêng webhook ngân hàng đi qua `api-gateway` ở route public **`POST /api/v1/webhooks/{provider}`** nhưng `payment-service` phải tự xác thực chữ ký/HMAC của payOS/SePay trước khi ghi nhận.
- `client-app` (Web Admin Dashboard Ngày 29, Ví/Thanh toán Khách Ngày 21) gọi các API public `/api/v1/wallets/me`, `/api/v1/vietqr/**`, `/api/v1/payments/**`, `/api/v1/revenue/**` qua Gateway.

Ngoài phạm vi Task 8 (thuộc `commerce-service`): quản lý đơn mua/đơn dịch vụ, giữ kho `reserved_stock` 15 phút, tạo `customer_debts`/nợ phí, `disputes` và UI đối soát/CASH 3 bước (CASH là SHOULD Ngày 15; TRIGGER/LEDGER đã dự trù sẵn trong ERD để không phải sửa nền tảng sau).

---

## 3. Đề xuất thứ tự làm: Trước — Trong — Sau

### 3.1. Làm trước (chuẩn bị, ~2–3 giờ)

1. **Chốt tài khoản webhook payOS/SePay thật (P0 chặn đầu ra):** cần `provider` chọn 1 trong 2; lấy `client_id`/`api_key`/`checksum_key` (payOS) hoặc `api_key`/`secret` (SePay); đăng ký webhook URL staging HTTPS (`https://staging.homesos247.vn/api/v1/webhooks/{payos|sepay}`); chuẩn bị tài khoản nhận chuyển khoản thật + 5.000 đ quay vòng test; thêm biến môi trường vào `.env.example`, `.env`, `docker-compose.yml` (không commit secret). Nếu chưa có tài khoản webhook → chặn biên bản "test webhook thật 5.000 đ" dù code xong.
2. **Khóa ERD `payment_db`** (mục 5 + `docs/ERD-payment-service.drawio`) và chốt enum/transaction_type với `commerce-service` để tránh sửa migration sau khi Task 9 gọi sang.
3. **Thống nhất contract nội bộ** (request/response + `Idempotency-Key` + error codes) giữa `commerce-service` ↔ `payment-service`: `POST /internal/payments/charge`, `/refund`, `/topups/confirm`?; định dạng trả về `paymentId`, `status`, `allocations[]`, `missingAmount`. Ghi ở `contracts/` hoặc tài liệu ngắn để Task 9 chỉ việc gọi.
4. **Cập nhật hạ tầng nhỏ:** thêm `POST /api/v1/webhooks/**` vào `PUBLIC_POST_PATHS` của `JwtGatewayFilter` (kèm test public route + vẫn strip header `X-User-*`/`X-Internal-Token` giả), cân nhắc `limit_req` riêng cho webhook ở Nginx; thêm dependency cần thiết nếu không có (JPA/Flyway/validation đã có; webhook HMAC dùng `javax.crypto.Mac` có sẵn).

### 3.2. Làm trong 2 ngày Ngày 11–12 (thứ tự bắt buộc)

**Ngày 11 — Schema + Ví 2 túi + Ledger + Allocations + Idempotency (chiếm ~55% việc):**
1. `V2__payment_core_schema.sql` (Flyway, `ddl-auto: validate`): dựng đủ bảng MUST + bảng dự trù SHOULD theo ERD mục 5: `wallets`, `wallet_transactions` (append-only trigger chặn UPDATE/DELETE), `payments`, `payment_allocations`, `payment_refunds`, `vietqr_payment_codes`, `bank_transfers` (`provider_tx_id UNIQUE`), `unmatched_bank_transfers`, `idempotency_keys`, `payment_webhook_events` (dedupe webhook theo event key + `provider_tx_id`).
2. `WalletService`:
   - Tạo lười: `ensureWallet(userId)` (`INSERT ... ON CONFLICT (user_id) DO NOTHING` rồi `SELECT ... FOR UPDATE` khi mutate). Trả `realBalance`, `demoBalance`, `totalSpendable`.
   - `payWithWallet` (trừ `demo` trước, thiếu mới trừ `real`; ghi `wallet_transactions` append-only kèm `balance_after_real/demo`, ghi `payment_allocations` theo túi; nếu tổng số dư < amount → không ghi sổ, trả `INSUFFICIENT_BALANCE` kèm `missingAmount` để FE gọi nạp phần thiếu qua VietQR).
   - `creditDemo` (`ADMIN_CREDIT` vào `demo_balance` — chỉ ADMIN, ghi `created_by` + `note` ngay trong `wallet_transactions` và dùng `idempotency_keys` scope `admin.wallet.credit` để chống bấm đúp), `topupReal` (`TOPUP_VIETQR` vào `real_balance`), `refund` (`REAL_PAYMENT_REFUND` / `DEMO_CREDIT_REFUND` theo đúng `payment_allocations`, ghi rõ `refunded_real_amount` + `refunded_demo_amount` + `refunded_by`, hỗ trợ hoàn một phần của `disputes`), `latePaymentRefund` (`LATE_PAYMENT_REFUND` vào `real_balance`, ghi thẳng `wallet_transactions` gắn `bank_transfer_id`).
   - Mọi thao tác dùng `@Transactional` + `SELECT ... FOR UPDATE` trên row `wallets` để serialize; DB CHECK `real_balance >= 0`, `demo_balance >= 0` là chốt chặn cuối.
3. **`Idempotency-Key`** cho gọi nội bộ (`/internal/payments/**`) và thao tác admin cộng tiền (`admin.wallet.credit`): bảng `idempotency_keys` (`UNIQUE (scope, idempotency_key)`, request hash, response snapshot, trạng thái `IN_PROGRESS`/`DONE`, `expires_at`); replay cùng key + cùng payload trả lại đúng response cũ; cùng key khác payload trả 409.
4. **API ví cho khách & ADMIN:**
   - `GET /api/v1/wallets/me` (CUSTOMER: ví của mình), `GET /api/v1/wallets/me/transactions?page&size` (append-only ledger).
   - `GET /api/v1/wallets/{userId}/transactions` / `POST /api/v1/wallets/{userId}/admin-credit` (ADMIN only, `ADMIN_CREDIT` vào `demo_balance`).

**Ngày 12 — VietQR + Webhook thật + Unmatched + Doanh thu + Test + Biên bản (~45%):**
5. **VietQR động (`vietqr_payment_codes`):**
   - `POST /api/v1/vietqr/generate` (tạo mã cho đơn/nạp phần thiếu): sinh `payment_code` duy nhất dạng `HS247...`, lưu `amount`, `purpose` (`WALLET_TOPUP` | `ORDER_PAYMENT`), `expires_at = now() + 14 phút` (< 15 phút giữ kho), `status = PENDING`; trả QR payload/URL theo chuẩn VietQR (EMVCo/Napas hoặc link ảnh QR từ provider) + nội dung chuyển khoản chứa đúng `payment_code`.
   - `GET /api/v1/vietqr/{paymentCode}` để FE poll trạng thái.
   - Job `@Scheduled` quét mã quá hạn → `EXPIRED` (không xoá).
6. **Webhook thật (payOS hoặc SePay) — `POST /api/v1/webhooks/{provider}`:**
   - Xác thực chữ ký/HMAC (payOS `x-signature`/checksum key hoặc SePay HMAC/API key) — từ chối 401/403 nếu sai; lưu raw payload.
   - **Chống trùng:** lọc chỉ xử lý giao dịch tiền vào (`transfer_type = 'IN'`), insert `bank_transfers` với `UNIQUE (provider, provider_tx_id)` (MVP 1 provider tương đương `provider_tx_id UNIQUE`; ngân hàng không gửi `Idempotency-Key`); vi phạm unique → trả 200 idempotent "đã xử lý", không cộng tiền lần 2.
   - **Khớp giao dịch:** tìm `vietqr_payment_codes` theo `payment_code` trích từ nội dung chuyển khoản; kiểm tra đúng số tiền và mã còn `PENDING` chưa hết hạn:
     - Khớp `WALLET_TOPUP`: cộng `real_balance` (`TOPUP_VIETQR`), đánh dấu mã `PAID`, `bank_transfers.match_status = 'MATCHED'`.
     - Khớp `ORDER_PAYMENT`: hạch toán 2 bút toán trong cùng 1 transaction trên ví tạo lười (`TOPUP_VIETQR` CREDIT rồi `REAL_PAYMENT` DEBIT) để `payment_allocations.wallet_id NN`, sổ cái luôn cân bằng và doanh thu luôn được ghi nhận từ `REAL_PAYMENT`; đánh dấu mã `PAID` và `payments.status = 'COMPLETED'`.
     - **Thanh toán trễ** (mã đã `EXPIRED`/đơn đã hủy do quá 15 phút, xác định được `user_id`): cộng vào `real_balance` qua `wallet_transactions` (`LATE_PAYMENT_REFUND`, gắn `bank_transfer_id`), đặt `bank_transfers.match_status = 'LATE_REFUND'` (không tính doanh thu, không làm sống lại đơn đã hủy, không tạo dòng `unmatched`).
     - **Sai tiền / sai nội dung / không tìm thấy mã / trễ nhưng không tự hoàn được:** ghi vào `unmatched_bank_transfers` (`provider`, `provider_tx_id`, `amount`, `content`, `reason`, `status`, `note`) để Admin đối soát; vẫn giữ `bank_transfers` để không mất dấu dòng tiền thật → trả 200 cho provider để không retry loạn.
   - **Lưu ý idempotency kép:** `UNIQUE (provider, provider_tx_id)` là lớp chống trùng chính; thêm `payment_webhook_events(provider, event_key)` UNIQUE phòng provider gửi lặp cùng event.

7. **API thống kê 2 dòng (`GET /api/v1/revenue/summary?from=&to=`, ADMIN only):**
   - Quy đổi khoảng thời gian theo `Asia/Ho_Chi_Minh` sang UTC.
   - **Dòng 1 — Doanh thu thực thu ghi nhận khi sử dụng:** `SUM(REAL_PAYMENT, DEBIT) - SUM(REAL_PAYMENT_REFUND, CREDIT)` trong kỳ; **loại trừ** `TOPUP_VIETQR`, `ADMIN_CREDIT`, `LATE_PAYMENT_REFUND`.
   - **Dòng 2 — Giá trị đơn thanh toán bằng số dư demo:** `SUM(DEMO_CREDIT, DEBIT) - SUM(DEMO_CREDIT_REFUND, CREDIT)` trong kỳ.
   - Trả thêm `netTopup` (tham khảo, không tính doanh thu), `unmatchedCount`, `latePaymentRefundTotal` để Dashboard/Admin đối soát; các query có index `(transaction_type, created_at)`.
   - Gợi ý API phụ: `GET /api/v1/revenue/daily?from=&to=` (series theo ngày UTC+7 cho biểu đồ Web Admin Ngày 29).
8. **API đối soát tối thiểu cho Admin:** `GET /api/v1/payments/admin/unmatched-transfers?status=PENDING` (danh sách unmatched) và `POST /api/v1/payments/admin/unmatched-transfers/{id}/resolve` (đánh dấu đã xử lý/ghi chú — UI đầy đủ ở Task COULD Ngày 15).
9. **API nội bộ cho `commerce-service` (`/internal/payments/**`, bắt buộc JWT nội bộ + Idempotency-Key):** `POST /internal/payments/charge`, `POST /internal/payments/refund`, `POST /internal/payments/late-refund`? (hoặc webhook tự xử lý late refund), `GET /internal/payments/{id}`, `GET /internal/payments/by-idempotency-key/{key}`; trả đúng status/allocations để Task 9 gọi thử ngay khi xong.

10. **Kiểm thử bắt buộc (Đầu ra Task 8):**
    - **Concurrency test không âm ví (Testcontainers PostgreSQL thật, không chỉ Mockito vì CHECK `>= 0` + `SELECT FOR UPDATE` là hành vi DB):**
      - Case 1: 1 ví có `demo=10.000`, `real=0`; 2 luồng cùng chi 8.000 đồng thời → 1 thành công (trừ demo), 1 `INSUFFICIENT_BALANCE`; final `demo=2.000`, `real=0`, không âm; ledger 1 dòng.
      - Case 2: 1 ví `demo=5.000`, `real=25.000`; 2 luồng chi 20.000 → 1 thành công (demo 5.000 + real 15.000), 1 fail; final `demo=0`, `real=10.000`.
      - Case 3 (hoặc test service): cố ghi vượt số dư phải bị `CheckConstraintViolation`/service chặn, không ghi ra ngoài transaction.
      - Case 4: 10 luồng charge cùng `Idempotency-Key` → chỉ 1 bản ghi `payments`, chỉ 1 lần trừ ví.
    - **Test chống trùng `provider_tx_id`:** 2 request webhook đồng thời (hoặc tuần tự) cùng `provider_tx_id` → chỉ 1 `bank_transfers`, chỉ 1 lần cộng `real_balance`/hoàn; request thứ 2 trả 200 idempotent; kiểm tra `UNIQUE` constraint ở DB.
    - **Test VietQR/unmatched/late refund:** mã hết hạn 14 phút; sai tiền/sai nội dung ghi `unmatched_bank_transfers`; mã expired vẫn chuyển tiền → `LATE_PAYMENT_REFUND` vào `real_balance`, không tính doanh thu.
    - **Test revenue:** dữ liệu trộn `TOPUP_VIETQR`, `ADMIN_CREDIT`, `REAL_PAYMENT`, `REAL_PAYMENT_REFUND`, `DEMO_CREDIT`, `DEMO_CREDIT_REFUND`, `LATE_PAYMENT_REFUND` → xác nhận công thức 2 dòng đúng, loại trừ đúng; ranh giới ngày theo UTC+7 (`from=00:00` VN = `17:00Z` hôm trước).
    - **Test bảo mật tối thiểu:** thiếu `X-Internal-Token` → 403 `FORBIDDEN_BYPASS`; CUSTOMER gọi admin endpoints → 403; webhook sai chữ ký → 401/403; `/api/v1/webhooks/**` qua Gateway đi qua được mà không cần JWT nhưng service verify chữ ký.
    - **Biên bản test webhook thật 5.000 đ (`docs/bien_ban_test_webhook_5000d.md`):** ghi provider (payOS/SePay), lệnh tạo VietQR mã đơn, mã giao dịch `provider_tx_id`, số tiền `5000`, thời gian gửi/nhận webhook, ảnh/log payload đã che secret, kết quả DB (`bank_transfers`, `vietqr_payment_codes`, `wallets`, `wallet_transactions`), kiểm tra gửi lại webhook lần 2 không cộng trùng.

### 3.3. Làm sau (Ngày 13+, không nằm trong Task 8)

- **Task 9 (`commerce-service` 1):** gọi `payment-service` bằng `Idempotency-Key` cho đơn mua trả trước (`WALLET`/`VIETQR`), truyền `orderId`; tạo `held`/`confirm` theo contract đã chốt ở 3.1.3.
- **Task 10 (SHOULD Ngày 15 — CASH 3 bước):** dùng cột `payments.method = CASH`, các mốc `cash_staff_confirmed_at`, `cash_customer_confirmed_at`, `cash_admin_reconciled_at` (đã dự trù trong ERD, chỉ cần bật logic + API/UI; hoàn tiền khiếu nại CASH dùng `payment_refunds` với `refund_destination = WALLET_REAL` → `wallet_transactions` `CASH_DISPUTE_REFUND` vào `real_balance`). Không ghi doanh thu CASH trước khi Admin đối soát.
- **Task 12/13 & 16/17:** `commerce-service` gọi `/refund` khi hủy `DELIVERY_FAILED`/`REFUNDED`/phân xử `disputes` hoàn toàn/một phần; refund bám `payment_allocations` để hoàn đúng túi (DEMO về demo, REAL về real; hoàn một phần cấn theo `refunded_amount` từng allocation để không hoàn quá tổng).
- **Task 20 (Web Admin 3 màn lõi):** dựng Dashboard 2 dòng từ `/api/v1/revenue/summary` + UI `unmatched_bank_transfers` + nút `ADMIN_CREDIT`.
- **Task 22 (E2E Ngày 31):** chạy trọn luồng VietQR thật + WEBHOOK thật trên staging HTTPS, gộp biên bản Ngày 11–12 và Ngày 9/10.
- **Phase 2:** không thêm cột lý do thu hồi, không thêm Redis, không mã hoá nâng cao; có thể thêm `daily_revenue_snapshots` nếu Dashboard chậm dần (hiện query SUM trên ledger là đủ).

---

## 4. Rủi ro & cách xử lý đề xuất

| Rủi ro | Mức | Cách xử lý |
|---|---|---|
| Chưa có tài khoản webhook payOS/SePay thật, không test được giao dịch 5.000 đ | **Cao (chặn đầu ra)** | Liên hệ/đăng ký ngay đầu Ngày 11; nếu chưa kịp, tách contract + signed mock webhook để không chặn Task 9, nhưng đầu ra Task 8 vẫn thiếu biên bản thật → báo cáo trung thực |
| `api-gateway` chưa whitelist `/api/v1/webhooks/**` | Trung bình | Bổ sung vào `PUBLIC_POST_PATHS` kèm unit test trước khi test webhook |
| Race condition trừ ví (2 request cùng lúc) | Cao | `SELECT ... FOR UPDATE` trên `wallets` + CHECK `>= 0` ở DB + Testcontainers concurrency test; không dựa vào optimistic lock ở client |
| Webhook gửi lặp / gửi song song cùng lúc | Cao | `provider_tx_id UNIQUE` + bảng `payment_webhook_events` UNIQUE, xử lý unique violation thành response 200 idempotent; test 2 request đồng thời |
| Số tiền lệch/sai nội dung làm mất dấu tiền thật | Cao | Luôn lưu `bank_transfers` trước khi match; không match được thì ghi `unmatched_bank_transfers` (status PENDING) + trả 200; admin đối soát sau |
| Thanh toán trễ sau khi đơn tự hủy | Trung bình | Mã hết hạn 14p < giữ kho 15p; webhook nếu mã EXPIRED/CANCELLED vẫn cộng `real_balance` với `LATE_PAYMENT_REFUND`; không tái kích hoạt đơn |
| Sai lệch doanh thu (tính nhầm nạp ví/demo) | Cao | Query SUM chỉ theo `transaction_type` quy định; unit test dữ liệu trộn; kiểm tra chéo tổng ledger = biến động số dư |
| Thiếu thời gian 2 ngày | Trung bình | Ưu tiên MUST trước: wallets/ledger/allocations/idempotency → webhook + `provider_tx_id` → revenue → test; CASH 3 bước và UI đối soát để Ngày 15 (SHOULD) |

---

## 5. ERD hoàn chỉnh `payment_db` (service `payment-service`)

*(Đã cập nhật và đồng bộ với [ERD-payment-service.drawio](file:///D:/Rikkei/ThucTap/HomeSOS247/docs/ERD-payment-service.drawio) ngày 29/12/2026: chuẩn hóa Crow's Foot 12 cạnh, bỏ vòng FK, thêm cột phân bổ hoàn tiền `MIXED`, truy vết `ADMIN_CREDIT`, `transfer_type`, `provider` cho `unmatched_bank_transfers`, và `CHECK` tổ hợp `purpose/method/order_*`.)*

### 5.1. Tổng quan quan hệ (12 cạnh — DAG thuần, không vòng FK)

- `wallets (1) — (0..N) wallet_transactions` (`wallet_id NN`)
- `wallets (1) — (0..N) payment_allocations` (`wallet_id NN`)
- `payments (1) — (0..N) payment_allocations` (`payment_id NN`; tối đa 2 dòng `REAL`/`DEMO` nhờ `UQ(payment_id, pocket)`)
- `payments (1) — (0..N) payment_refunds` (`payment_id NN`)
- `payments (0..1) — (0..N) wallet_transactions` (`payment_id NULL` — `ADMIN_CREDIT`, `TOPUP_VIETQR`, `LATE_PAYMENT_REFUND` có thể không gắn `payment_id`)
- `payment_refunds (0..1) — (0..N) wallet_transactions` (`payment_refund_id NULL`)
- `bank_transfers (0..1) — (0..N) wallet_transactions` (`bank_transfer_id NULL`)
- `payments (0..1) — (0..N) vietqr_payment_codes` (`payment_id NULL`; cho phép tạo lại mã QR mới nếu mã 14 phút hết hạn)
- `payments (0..1) — (0..N) bank_transfers` (`matched_payment_id NULL`)
- `vietqr_payment_codes (0..1) — (0..N) bank_transfers` (`matched_vietqr_code_id NULL`)
- `bank_transfers (1) — (0..1) unmatched_bank_transfers` (`bank_transfer_id UQ, NN`)
- `bank_transfers (0..1) — (0..N) payment_webhook_events` (`bank_transfer_id NULL`)
- `idempotency_keys`: bảng hạ tầng dùng chung, không FK cứng, `UNIQUE (scope, idempotency_key)`.
- **Không FK chéo DB:** `user_id`, `order_id`, `target_order_id`, `created_by`, `refunded_by`, `cash_admin_reconciled_by`, `resolved_by` là UUID tham chiếu logic (`user_db.users.id`, `commerce_db` orders).

### 5.2. Đặc tả từng bảng (BIGINT VND, TIMESTAMPTZ UTC)

1. **`wallets`** (tạo lười): `id UUID PK`; `user_id UUID NOT NULL UNIQUE` (logic `users.id`); `real_balance BIGINT NOT NULL DEFAULT 0 CHECK (real_balance >= 0)`; `demo_balance BIGINT NOT NULL DEFAULT 0 CHECK (demo_balance >= 0)`; `created_at`, `updated_at` (trigger `set_updated_at`).
2. **`payments`** (ý định/lệnh thanh toán): `id UUID PK`; `user_id UUID NOT NULL`; `order_id UUID NULL` (logic commerce order); `order_type VARCHAR(30) NULL CHECK IN ('PURCHASE_ORDER','SERVICE_ORDER','DEBT_PAYMENT')`; `purpose VARCHAR(20) NOT NULL CHECK IN ('ORDER_PAYMENT','WALLET_TOPUP')`; `method VARCHAR(20) NOT NULL CHECK IN ('WALLET','VIETQR','CASH')`; `amount BIGINT NOT NULL CHECK (amount > 0)`; `refunded_amount BIGINT NOT NULL DEFAULT 0 CHECK (refunded_amount >= 0 AND refunded_amount <= amount)`; `status VARCHAR(30) NOT NULL CHECK IN ('PENDING','COMPLETED','EXPIRED','CANCELLED','REFUNDED','PARTIALLY_REFUNDED')`; `idempotency_key VARCHAR(120) NULL UNIQUE`; `paid_at TIMESTAMPTZ NULL`; `cash_staff_confirmed_at`, `cash_customer_confirmed_at`, `cash_admin_reconciled_at TIMESTAMPTZ NULL`, `cash_admin_reconciled_by UUID NULL` (dự trù CASH SHOULD Ngày 15); `created_at`, `updated_at` (trigger `set_updated_at`).
   - **Ràng buộc tổ hợp:** `CHECK ((purpose = 'WALLET_TOPUP' AND method = 'VIETQR' AND order_id IS NULL AND order_type IS NULL) OR (purpose = 'ORDER_PAYMENT' AND order_id IS NOT NULL AND order_type IS NOT NULL))`.
   - **Quy ước hạch toán:** đơn `VIETQR` (`ORDER_PAYMENT`) hạch toán 2 bút toán trong 1 TX trên ví tạo lười (`TOPUP_VIETQR` `+` rồi `REAL_PAYMENT` `−`) để `payment_allocations.wallet_id NN` và sổ cái cân bằng. Khi bật `CASH` Ngày 15, tiền mặt không đi qua ví nên API doanh thu dòng 1 phải cộng thêm `payments` `method='CASH'` có `cash_admin_reconciled_at IS NOT NULL`.
3. **`payment_allocations`** (phân bổ nguồn tiền để hoàn đúng túi — đã bỏ `wallet_transaction_id` để tránh vòng FK): `id UUID PK`; `payment_id UUID NOT NULL FK -> payments`; `wallet_id UUID NOT NULL FK -> wallets`; `pocket VARCHAR(10) NOT NULL CHECK IN ('REAL','DEMO')`; `amount BIGINT NOT NULL CHECK (amount > 0)`; `refunded_amount BIGINT NOT NULL DEFAULT 0 CHECK (refunded_amount >= 0 AND refunded_amount <= amount)`; `created_at`; **`UNIQUE (payment_id, pocket)`** — cặp `(payment_id, pocket)` khớp duy nhất 1 dòng `DEBIT` trong `wallet_transactions`.

4. **`wallet_transactions`** (sổ cái **append-only**, trigger chặn UPDATE/DELETE):
   - `id UUID PK`; `wallet_id UUID NOT NULL FK -> wallets`; `user_id UUID NOT NULL` (denorm từ `wallets.user_id` để index/query nhanh); `transaction_type VARCHAR(32) NOT NULL` CHECK IN:
     - `TOPUP_VIETQR` (`REAL`, `CREDIT`) — nạp ví thật, **không tính doanh thu**
     - `ADMIN_CREDIT` (`DEMO`, `CREDIT`) — admin cộng demo, **không tính doanh thu** (bắt buộc ghi `created_by` + `note`)
     - `REAL_PAYMENT` (`REAL`, `DEBIT`) — thanh toán đơn bằng real → **doanh thu thực thu khi sử dụng**
     - `REAL_PAYMENT_REFUND` (`REAL`, `CREDIT`) — hoàn thanh toán real (trừ doanh thu)
     - `DEMO_CREDIT` (`DEMO`, `DEBIT`) — thanh toán đơn bằng demo → **dòng 2 Dashboard**
     - `DEMO_CREDIT_REFUND` (`DEMO`, `CREDIT`) — hoàn thanh toán demo
     - `LATE_PAYMENT_REFUND` (`REAL`, `CREDIT`) — tiền về trễ sau khi đơn đã hủy/hết hạn, hoàn vào `real_balance` gắn `bank_transfer_id`, **loại khỏi doanh thu**
     - `CASH_DISPUTE_REFUND` (`REAL`, `CREDIT`) — SHOULD Ngày 15: hoàn khiếu nại đơn CASH vào `real_balance`
   - `pocket VARCHAR(10) NOT NULL CHECK IN ('REAL','DEMO')`; `direction VARCHAR(10) NOT NULL CHECK IN ('CREDIT','DEBIT')`; CHECK ràng buộc `(transaction_type, pocket, direction)` khớp bảng trên.
   - `amount BIGINT NOT NULL CHECK (amount > 0)`; `balance_after_real BIGINT NOT NULL CHECK (balance_after_real >= 0)`; `balance_after_demo BIGINT NOT NULL CHECK (balance_after_demo >= 0)`; `payment_id UUID NULL FK -> payments`; `payment_refund_id UUID NULL FK -> payment_refunds`; `bank_transfer_id UUID NULL FK -> bank_transfers`; `created_by UUID NULL` (logic `users.id` — Admin thực hiện `ADMIN_CREDIT`); `note TEXT NULL` (lý do/audit); `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`.
   - Index: `(wallet_id, created_at DESC)`, `(user_id, created_at DESC)`, `(transaction_type, created_at)` (phục vụ revenue).
5. **`payment_refunds`** (chỉ dùng hoàn trả từ 1 `payments` đã `COMPLETED`/`PARTIALLY_REFUNDED`; riêng `LATE_PAYMENT_REFUND` ghi thẳng ở `wallet_transactions` theo `bank_transfer_id`): `id UUID PK`; `payment_id UUID NOT NULL FK -> payments`; `idempotency_key VARCHAR(120) NULL UNIQUE`; `amount BIGINT NOT NULL CHECK (amount > 0)`; `refunded_real_amount BIGINT NOT NULL DEFAULT 0 CHECK (refunded_real_amount >= 0)`; `refunded_demo_amount BIGINT NOT NULL DEFAULT 0 CHECK (refunded_demo_amount >= 0)`; `reason VARCHAR(40) NOT NULL CHECK IN ('ORDER_CANCELLED','DELIVERY_FAILED','DISPUTE_FULL','DISPUTE_PARTIAL','ADMIN_ADJUST')`; `refund_destination VARCHAR(20) NOT NULL CHECK IN ('WALLET_REAL','WALLET_DEMO','MIXED')`; `status VARCHAR(20) NOT NULL CHECK IN ('COMPLETED')`; `refunded_by UUID NULL` (logic `ADMIN`/`SYSTEM`); `note TEXT NULL`; `created_at`.
   - **Ràng buộc:** `CHECK (refunded_real_amount + refunded_demo_amount = amount)` và khớp `refund_destination` (`WALLET_REAL` ⇒ demo=0, `WALLET_DEMO` ⇒ real=0, `MIXED` ⇒ cả hai > 0).

6. **`vietqr_payment_codes`**: `id UUID PK`; `payment_code VARCHAR(32) NOT NULL UNIQUE`; `purpose VARCHAR(20) NOT NULL CHECK IN ('WALLET_TOPUP','ORDER_PAYMENT')`; `user_id UUID NOT NULL`; `payment_id UUID NULL FK -> payments`; `target_order_id UUID NULL` (gợi ý đơn khi nạp phần thiếu); `amount BIGINT NOT NULL CHECK (amount > 0)`; `status VARCHAR(20) NOT NULL CHECK IN ('PENDING','PAID','EXPIRED','CANCELLED')`; `expires_at TIMESTAMPTZ NOT NULL` (mặc định `created_at + INTERVAL '14 minutes'`, CHECK `expires_at > created_at`); `paid_at TIMESTAMPTZ NULL`; `created_at`; index `(status, expires_at)` cho job quét hết hạn.
7. **`bank_transfers`** (log mọi giao dịch ngân hàng thật — **chống trùng chính**): `id UUID PK`; `provider VARCHAR(20) NOT NULL CHECK IN ('PAYOS','SEPAY')`; `provider_tx_id VARCHAR(128) NOT NULL`; `transfer_type VARCHAR(10) NOT NULL CHECK IN ('IN','OUT')` (webhook lọc chỉ xử lý `IN`); `amount BIGINT NOT NULL CHECK (amount > 0)`; `content TEXT`; `account_number VARCHAR(64) NULL`; `transfer_time TIMESTAMPTZ NULL`; `raw_payload JSONB NOT NULL`; `match_status VARCHAR(20) NOT NULL CHECK IN ('MATCHED','UNMATCHED','LATE_REFUND')`; `matched_vietqr_code_id UUID NULL FK -> vietqr_payment_codes`; `matched_payment_id UUID NULL FK -> payments`; `processed_at TIMESTAMPTZ NULL`; `created_at`; **`UNIQUE (provider, provider_tx_id)`** (MVP 1 provider tương đương `provider_tx_id UNIQUE`, an toàn khi chạy song song PAYOS/SEPAY).
8. **`unmatched_bank_transfers`** (MUST tối thiểu — chỉ ghi khi không tự khớp/tự hoàn được): `id UUID PK`; `bank_transfer_id UUID NOT NULL UNIQUE FK -> bank_transfers`; `provider VARCHAR(20) NOT NULL CHECK IN ('PAYOS','SEPAY')`; `provider_tx_id VARCHAR(128) NOT NULL`; `amount BIGINT NOT NULL CHECK (amount > 0)`; `content TEXT`; `reason VARCHAR(40) NOT NULL CHECK IN ('CODE_NOT_FOUND','AMOUNT_MISMATCH','LATE_PAYMENT_UNRESOLVED','ALREADY_PAID','INVALID_CONTENT')`; `status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK IN ('PENDING','RESOLVED','IGNORED')`; `note TEXT`; `resolved_by UUID NULL`; `resolved_at TIMESTAMPTZ NULL`; `created_at`; **`UNIQUE (provider, provider_tx_id)`**; index `(status, created_at DESC)`.
9. **`idempotency_keys`** (gọi nội bộ + admin cộng tiền): `id UUID PK`; `scope VARCHAR(50) NOT NULL` (vd `internal.payment.charge`, `internal.payment.refund`, `admin.wallet.credit`); `idempotency_key VARCHAR(120) NOT NULL`; `request_hash VARCHAR(64) NOT NULL` (SHA-256 body); `status VARCHAR(20) NOT NULL CHECK IN ('IN_PROGRESS','DONE')`; `response_status INT NULL`; `response_body JSONB NULL`; `created_at`; `expires_at TIMESTAMPTZ NOT NULL`; **`UNIQUE (scope, idempotency_key)`**.
10. **`payment_webhook_events`** (chống trùng tầng event, bổ sung cho `provider_tx_id`): `id UUID PK`; `provider VARCHAR(20) NOT NULL CHECK IN ('PAYOS','SEPAY')`; `event_key VARCHAR(160) NOT NULL` (id/event từ provider hoặc hash payload); `provider_tx_id VARCHAR(128) NULL`; `event_type VARCHAR(60) NULL`; `signature_valid BOOLEAN NOT NULL`; `bank_transfer_id UUID NULL FK -> bank_transfers`; `received_at TIMESTAMPTZ NOT NULL DEFAULT now()`; **`UNIQUE (provider, event_key)`**.

### 5.3. Ràng buộc toàn vẹn & trigger cần có trong `V2__payment_core_schema.sql`

- `set_updated_at()` trigger cho `wallets`, `payments`.
- `prevent_ledger_mutation()` trigger BEFORE UPDATE OR DELETE trên `wallet_transactions` → `RAISE EXCEPTION 'wallet_transactions is append-only'`.
- CHECK kép: service kiểm tra trước, DB CHECK `real_balance >= 0`, `demo_balance >= 0`, `balance_after_* >= 0` là chốt chặn cuối; mọi lệnh ghi số dư đi qua `SELECT ... FOR UPDATE` trên `wallets`.
- Tổng `payment_allocations.amount` theo `payment_id` phải bằng `payments.amount` (kiểm tra trong service trong cùng transaction).
- `payment_refunds`: `refunded_real_amount + refunded_demo_amount = amount` và khớp `refund_destination`; cộng dồn `payment_allocations.refunded_amount` không vượt `amount`.
- `ADMIN_CREDIT` ghi `created_by` + `note` ngay trong `wallet_transactions` (append-only) cùng transaction; dùng `idempotency_keys` (`scope = 'admin.wallet.credit'`) chống bấm đúp.
- `unmatched_bank_transfers` + `bank_transfers` giữ nguyên raw payload (không xóa) để đối soát dòng tiền.
- **Thứ tự tạo bảng (DAG thuần, không vòng FK):** `wallets` → `payments` → `idempotency_keys` → `payment_refunds` → `vietqr_payment_codes` → `payment_allocations` → `bank_transfers` → `wallet_transactions` → `unmatched_bank_transfers` → `payment_webhook_events`.

### 5.4. Sơ đồ ERD (Mermaid — đồng bộ với `docs/ERD-payment-service.drawio`)

```mermaid
erDiagram
    WALLETS ||--o{ WALLET_TRANSACTIONS : has
    WALLETS ||--o{ PAYMENT_ALLOCATIONS : used_in
    PAYMENTS ||--o{ PAYMENT_ALLOCATIONS : splits_into
    PAYMENTS ||--o{ PAYMENT_REFUNDS : refunded_by
    PAYMENTS o|--o{ WALLET_TRANSACTIONS : links
    PAYMENT_REFUNDS o|--o{ WALLET_TRANSACTIONS : refunds
    BANK_TRANSFERS o|--o{ WALLET_TRANSACTIONS : settles
    PAYMENTS o|--o{ VIETQR_PAYMENT_CODES : generates
    PAYMENTS o|--o{ BANK_TRANSFERS : matched_to
    VIETQR_PAYMENT_CODES o|--o{ BANK_TRANSFERS : matched_by
    BANK_TRANSFERS ||--o| UNMATCHED_BANK_TRANSFERS : flags
    BANK_TRANSFERS o|--o{ PAYMENT_WEBHOOK_EVENTS : logged
    WALLETS { uuid id PK }
    PAYMENTS { uuid id PK }
    PAYMENT_ALLOCATIONS { uuid id PK }
    PAYMENT_REFUNDS { uuid id PK }
    WALLET_TRANSACTIONS { uuid id PK }
    VIETQR_PAYMENT_CODES { uuid id PK }
    BANK_TRANSFERS { uuid id PK }
    UNMATCHED_BANK_TRANSFERS { uuid id PK }
    PAYMENT_WEBHOOK_EVENTS { uuid id PK }
    IDEMPOTENCY_KEYS { uuid id PK }
```

---

## 6. Checklist nghiệm thu Task 8 (Definition of Done)

- [x] `V2__payment_core_schema.sql` chạy Flyway sạch trên `payment_db` và `ddl-auto: validate` khởi động xanh — *đã xác minh qua Docker Compose (PostgreSQL 17 `pgvector/pgvector:pg17`) và PostgreSQL 18 local*.
- [x] `GET /api/v1/wallets/me` trả ví tạo lười (`real/demo = 0`), `POST /api/v1/payments/wallet/pay` (và `POST /internal/payments/charge`) trừ `demo` trước, thiếu mới trừ `real`, trả `missingAmount` khi thiếu.
- [x] `ADMIN_CREDIT` cộng đúng `demo_balance` (chỉ ADMIN, ghi nhận audit `created_by` + `note` trong ledger); CUSTOMER/STAFF bị 403.
- [x] `wallet_transactions` append-only (trigger chặn UPDATE/DELETE), `payment_allocations` ghi đủ túi cho mỗi thanh toán và hoàn đúng túi (ưu tiên REAL, phần còn lại DEMO).
- [x] `Idempotency-Key` cho `/internal/payments/**` và admin credit: 2 request cùng key chỉ tạo 1 giao dịch; khác payload → 409 `IDEMPOTENCY_CONFLICT`; header `Idempotent-Replayed`.
- [x] `POST /api/v1/vietqr/generate` sinh `payment_code` hạn 14 phút (< 15 phút giữ kho), job quét hết hạn `EXPIRED`.
- [x] Webhook payOS/SePay xác thực chữ ký HMAC/API key + timestamp; `provider_tx_id UNIQUE` chống ghi trùng; test 2 request đồng thời cùng `provider_tx_id` chỉ cộng 1 lần *(test bằng chữ ký mô phỏng; chưa gọi provider thật)*.
- [x] Chuyển khoản sai tiền/sai nội dung/không tìm thấy mã ghi `unmatched_bank_transfers`, tiền vẫn được ghi nhận trong `bank_transfers`; trả 200 cho provider.
- [x] Chuyển tiền trễ sau khi mã hết hạn/đơn hủy → cộng `real_balance` với `LATE_PAYMENT_REFUND`, không tính doanh thu.
- [x] `GET /api/v1/revenue/summary?from=&to=` trả 2 dòng đúng công thức: doanh thu thực thu (`REAL_PAYMENT` trừ hoàn `REAL_PAYMENT_REFUND`, loại nạp ví/`ADMIN_CREDIT`/`LATE_PAYMENT_REFUND`) và giá trị đơn trả bằng demo (`DEMO_CREDIT` trừ hoàn `DEMO_CREDIT_REFUND`), đúng múi giờ `Asia/Ho_Chi_Minh`; kèm `/api/v1/revenue/daily`.
- [x] Test concurrency không âm ví + test chống trùng `provider_tx_id` + test revenue/UTC+7 + test bảo mật chạy xanh (`:payment-service:test` 43/43, `:api-gateway:test` xanh).
- [ ] Biên bản test webhook thật 5.000 đ (che secret) đính kèm `docs/bien_ban_test_webhook_5000d.md` — **còn thiếu**, chặn bởi tài khoản payOS/SePay và URL HTTPS công khai.
- [x] Không commit secret webhook/`.env` (secret để trống mặc định trong `application.yml`/`.env.example`, đọc từ biến môi trường).

---

## 7. Lệnh kiểm chứng & kết quả thực tế (29/12/2026)

```powershell
cd backend
.\gradlew.bat :payment-service:test :api-gateway:test --console=plain --offline
# BUILD SUCCESSFUL in 1m 2s
# payment-service: 43/43 tests xanh (PaymentApiIntegrationTest 6, PaymentControllerTest 3,
#   PaymentServiceIntegrationTest 8, RevenueIntegrationTest 3, AllocationCalculatorTest 5,
#   WebhookSignatureVerifierTest 8, VietQrWebhookIntegrationTest 10)
# api-gateway:test: UP-TO-DATE (đã chạy xanh trước đó, gồm 2 test mới cho webhook POST public)

.\gradlew.bat :payment-service:bootJar --console=plain --offline
# BUILD SUCCESSFUL in 20s
```

> Integration test dùng PostgreSQL 18 local tạm ở `127.0.0.1:55432` (DB `payment_test`). Đã chạy lại smoke Docker Compose đầy đủ (PostgreSQL 17 + 5 service) — xem kết quả bên dưới.

### 7.1. Smoke Docker Compose (29/12/2026)

```powershell
cd D:\Rikkei\ThucTap\HomeSOS247
docker compose --env-file .env up -d --build
# Tất cả 6 container healthy: postgres, payment-service, user-staff-service, commerce-service, ai-assistant-service, api-gateway

docker exec homesos-postgres psql -U postgres -d payment_db -c "select version, description, success from flyway_schema_history order by installed_rank;"
# 1 | baseline | t
# 2 | payment core schema | t
# 12 bảng nghiệp vụ + flyway_schema_history đầy đủ, owner payment_user

# Chạy infra/scripts/smoke-services.sh qua WSL Ubuntu-22.04 (truyền SMOKE_EMAIL_CODE lấy từ log do .env đặt EMAIL_PROVIDER=smtp)
wsl -d Ubuntu-22.04 bash -lc "cd /mnt/d/Rikkei/ThucTap/HomeSOS247 && SMOKE_EMAIL_CODE=<code> bash infra/scripts/smoke-services.sh"
# [ OK ] Gateway health UP; 4 service health UP; chặn bypass thiếu X-Internal-Token;
# [ OK ] Gateway chặn /internal/**; route bảo vệ trả 401; CORS capacitor; /wards 200;
# [ OK ] Đăng ký + xác minh email + đăng nhập; 1 thiết bị (401 DEVICE_REPLACED);
# [ OK ] Gateway verify JWT + xóa header giả → commerce-service; chuyển tiếp payment-service;
# [ OK ] AI SSE text/event-stream + [DONE]; danh sách thiết bị; đăng xuất từ xa 401
# Smoke test 5 dịch vụ qua Gateway ĐẠT.

# Kiểm tra live whitelist webhook qua Gateway (không JWT):
# POST /api/v1/webhooks/sepay → tới payment-service, trả 401 WEBHOOK_NOT_CONFIGURED (đúng vì chưa cấu hình secret provider)
# GET  /api/v1/webhooks/sepay → 401 (Gateway vẫn yêu cầu JWT cho GET)
```

**2 lỗi hạ tầng Docker đã phát hiện và sửa trong lần smoke này:**
1. 4 Dockerfile Java build song song bị tranh khóa cache Gradle `/root/.gradle/caches/journal-1/journal-1.lock` → thêm `sharing=locked` vào `--mount=type=cache,target=/root/.gradle,sharing=locked` trong cả 4 Dockerfile.
2. Runtime `eclipse-temurin:21-jre-alpine` bị `Bus error (core dumped)` (exit 135) trên Docker Desktop hiện tại (trong khi `21-jdk-alpine` và `21-jre` Debian chạy bình thường) → chuyển runtime 4 Dockerfile sang `eclipse-temurin:21-jdk-alpine`.


## 8. Kết luận

Tính đến cuối ngày **29/12/2026**, Task 8 đã hoàn thành khoảng **85–90%** (ước lượng ~90% khối lượng kỹ thuật; 3/4 đầu ra nghiệm thu đã đạt): toàn bộ schema `V2__payment_core_schema.sql`, ví 2 túi, ledger append-only, `payment_allocations`, idempotency Stripe-style, VietQR 14 phút, webhook verify chữ ký + chống trùng `provider_tx_id`, `unmatched_bank_transfers`, `LATE_PAYMENT_REFUND`, API doanh thu 2 dòng theo `Asia/Ho_Chi_Minh`, outbox + reconciliation, whitelist gateway, ADR + contract nội bộ, 43 test xanh và **smoke Docker Compose đầy đủ (6 container healthy + `smoke-services.sh` ĐẠT)** đã xong. **Đầu ra còn thiếu duy nhất:** biên bản test webhook thật 5.000 đ với payOS/SePay + URL HTTPS công khai (người dùng chưa có tài khoản provider). Các đề xuất thực thi chi tiết ở mục 9, điểm cần cải thiện theo góc nhìn dự án thực tế ở mục 10 và nhật ký triển khai ở mục 11.

**Bản vẽ ERD hoàn chỉnh 10 bảng (DAG thuần, đã chuẩn hóa Crow's Foot 12 cạnh) nằm tại:** [ERD-payment-service.drawio](file:///D:/Rikkei/ThucTap/HomeSOS247/docs/ERD-payment-service.drawio) (cùng style với `ERD-Project-HomeSOS247.drawio`).

---

## 9. Đề xuất hành động ngay trong Task 8 (cập nhật 29/12/2026)

### 9.1. Ưu tiên P0 — gỡ chặn đầu ra (làm ngay hôm nay, 2–3 giờ)
1. **Gỡ chặn webhook thật:** chọn 1 provider (khuyến nghị **payOS** nếu chưa có tài khoản vì tạo tài khoản/QR nhanh; **SePay** nếu cần nhận webhook ngân hàng VN đa dạng); lấy `client_id`/`api_key`/`checksum_key` (hoặc `api_key`/`secret`), chuẩn bị tài khoản nhận 5.000 đ quay vòng và URL HTTPS công khai (staging hoặc Cloudflare Tunnel/ngrok cho môi trường dev). Thêm biến môi trường vào `.env.example`, `.env`, `docker-compose.yml` cho `payment-service` — **không commit secret**.
2. **Whitelist webhook ở Gateway:** thêm `/api/v1/webhooks/**` vào `JwtGatewayFilter.PUBLIC_POST_PATHS` (chỉ POST) và test bảo đảm request vẫn bị strip `X-User-*`/`X-Internal-Token` giả mạo; kiểm tra `api-gateway` forward đúng path/body/header chữ ký xuống `payment-service`.
3. **Chốt contract nội bộ với `commerce-service` (Task 9):** viết 1 trang `docs/contract_payment_internal.md` (hoặc OpenAPI) cho `/internal/payments/charge`, `/refund`, `/late-refund`, `GET /{id}`, `GET /by-idempotency-key/{key}`; chốt request/response, `Idempotency-Key`, mã lỗi (`INSUFFICIENT_BALANCE` + `missingAmount`, `IDEMPOTENCY_CONFLICT` 409, `PAYMENT_NOT_FOUND`, `REFUND_EXCEEDS_AMOUNT`, `INVALID_STATE`). Tránh để Task 9 phải sửa lại contract sau.
4. **Chuẩn bị Testcontainers PostgreSQL 17** (hoặc dùng PostgreSQL Docker sẵn có) cho test tích hợp; bổ sung dependency test nếu chưa có trong `payment-service/build.gradle`. Lưu ý mở `backend/` gốc trong IDE để tránh lỗi Gradle `prepareKotlinBuildScriptModel not found` (xóa `backend/payment-service/.idea` nếu có).

### 9.2. Ưu tiên P1 — lõi tiền tệ (Ngày 1 triển khai)
5. **`V2__payment_core_schema.sql` đúng thứ tự DAG ở mục 5.3** + `ddl-auto: validate`; bật trigger `prevent_ledger_mutation()` cho `wallet_transactions`; tạo đủ CHECK và index (`(transaction_type, created_at)` phục vụ revenue, `(wallet_id, created_at DESC)` cho lịch sử ví). Test migration chạy sạch trên DB trống và DB có dữ liệu.
6. **Tách `WalletService` / `PaymentService` / `LedgerService`:**
   - Hàm thuần `allocate(demoBalance, realBalance, amount)` trả `(demoUsed, realUsed, missingAmount)` để unit test biên (0, đúng bằng, thiếu 1 đồng, vượt cả 2 túi) trước khi ghép DB.
   - `ensureWallet` dùng `INSERT ... ON CONFLICT (user_id) DO NOTHING` rồi `SELECT ... FOR UPDATE`; mọi thao tác mutate số dư khóa row `wallets` theo thứ tự cố định (nếu chạm nhiều ví thì sort `wallet_id` tránh deadlock).
   - `IdempotencyService`: insert `IN_PROGRESS` trước khi xử lý (`UNIQUE (scope, idempotency_key)`); nếu trùng + cùng `request_hash` → chờ/trả lại response `DONE`, khác hash → 409; bắt `DataIntegrityViolationException` để xử lý đua 2 request đồng thời; dọn key hết hạn bằng job.
7. **`VietQrService`:** sinh `payment_code` dạng `HS247` + timestamp base36 + 4–6 ký tự ngẫu nhiên `SecureRandom` (khó đoán, dễ trích từ nội dung CK); `expires_at = now + 14 phút`; job `@Scheduled` cập nhật có điều kiện `WHERE status='PENDING' AND expires_at <= now()`; giới hạn tần suất tạo mã/user.

### 9.3. Ưu tiên P2 — webhook, doanh thu, test & biên bản (Ngày 2 triển khai)
8. **`WebhookService` xử lý theo đúng thứ tự:** verify chữ ký/HMAC trước khi parse → lưu `payment_webhook_events` + `bank_transfers` (`UNIQUE (provider, provider_tx_id)`) → lọc `transfer_type='IN'` → tìm `vietqr_payment_codes` theo `payment_code` (khóa `FOR UPDATE` để tránh đua với job expire) → khớp đúng tiền & trạng thái:
   - Hợp lệ: `WALLET_TOPUP` cộng `real_balance`; `ORDER_PAYMENT` hạch toán 2 bút toán trong 1 TX (`TOPUP_VIETQR` + `REAL_PAYMENT`) để `payment_allocations.wallet_id NN` và doanh thu ghi nhận đúng.
   - Trễ (mã `EXPIRED`/đơn hủy): cộng `real_balance` với `LATE_PAYMENT_REFUND` gắn `bank_transfer_id`, không tính doanh thu.
   - Sai tiền/sai nội dung/không tìm thấy mã: ghi `unmatched_bank_transfers` (`PENDING`), vẫn trả HTTP 200 cho provider để tránh retry storm.
   - Chống đua: nếu `provider_tx_id` vi phạm UNIQUE → trả 200 idempotent, không ghi sổ lần 2; nếu chữ ký sai → 401/403 và không ghi tiền.
9. **`RevenueService`:** cố định `ZoneId.of("Asia/Ho_Chi_Minh")`, quy đổi `from`/`to` sang UTC cho query; kiểm tra biên ngày (00:00 VN = 17:00Z hôm trước); trả 2 dòng `realRevenue` (`REAL_PAYMENT` − `REAL_PAYMENT_REFUND`) và `demoOrderValue` (`DEMO_CREDIT` − `DEMO_CREDIT_REFUND`), kèm `netTopup`, `latePaymentRefundTotal`, `unmatchedCount` để đối soát.
10. **Bộ test bắt buộc + biên bản:** Testcontainers cho 4 case concurrency không âm ví (gồm 10 luồng cùng `Idempotency-Key`), 2 request đồng thời cùng `provider_tx_id`, test VietQR/unmatched/late refund, test revenue/UTC+7, test bảo mật (thiếu internal token, CUSTOMER gọi admin, sai chữ ký). Chạy test lặp 5–10 lần để phát hiện flaky race. Lập `docs/bien_ban_test_webhook_5000d.md` kèm log/DB snapshot đã che secret.

---

## 10. Góc nhìn dự án thực tế — những điểm cần cải thiện

1. **Sổ cái kế toán kép & đối soát tự động (không chỉ single-entry):** `wallet_transactions` hiện là single-entry kèm `balance_after_*`; ở dự án thật nên có bút toán đối ứng (ví ↔ tài khoản clearing/ngân hàng) hoặc `entry_group_id`/`journal_id` gom các bút toán cùng 1 giao dịch. Bổ sung **job đối soát hằng ngày**: kiểm tra `SUM(credit − debit theo túi) == balance` từng ví và đối soát `bank_transfers` với sao kê/tổng kết ngân hàng (không chỉ dựa webhook vì webhook có thể mất).
2. **Idempotency chuẩn công nghiệp (Stripe-style):** không chỉ `UNIQUE` key mà phải lưu hash payload, trạng thái `IN_PROGRESS` trước khi xử lý để 2 request đồng thời cùng key không cùng vào logic, trả `409` khi key trùng nhưng body khác, thêm header `Idempotent-Replayed: true`, TTL rõ ràng và job dọn key cũ. Tuyệt đối không tin `Idempotency-Key` từ client public không auth.
3. **Webhook tin cậy & chống mất dấu tiền:** xác thực chữ ký + timestamp chống replay; lưu raw payload bất biến trước khi xử lý; ưu tiên mô hình inbox/outbox (ghi nhận nhanh → worker xử lý) khi nghiệp vụ phức tạp để HTTP webhook trả nhanh, tránh timeout khiến provider retry; xử lý race sát mốc 14/15 phút bằng quy tắc rõ ràng (dùng `transfer_time` ngân hàng hay giờ server nhận) và chốt hành vi khi cả job expire lẫn webhook chạy đồng thời; có cảnh báo khi webhook lỗi/signature fail tăng bất thường.
4. **Mô hình dữ liệu tiền tệ & migration:** dùng `BIGINT` VND (đúng, không dùng float); validate số tiền từ provider bằng `BigDecimal`/`longValueExact` tránh parse lỗi hay tràn số. Migration Flyway phải forward-only, không sửa file đã chạy; đặt tên/phiên bản rõ và có kế hoạch rollback logic. Khi `wallet_transactions` lớn dần, cần index/partition theo tháng và chính sách lưu trữ/archival.
5. **Bảo mật & quản lý secret:** không để secret webhook trong `.env` commit hay log; dùng secret manager (Vault/K8s Secret) ở staging/prod; hỗ trợ xoay key HMAC; che `account_number`/payload ngân hàng trong log; `ADMIN_CREDIT` nên có audit đầy đủ (`created_by`, `note`, IP/request id), giới hạn hạn mức hoặc cơ chế duyệt 2 lớp cho số tiền lớn; chống IDOR bằng cách luôn lấy `user_id` từ JWT Gateway, không nhận từ body; rate-limit webhook và endpoint tạo VietQR.
6. **Kiến trúc service & hợp đồng liên service:** giữ đúng nguyên tắc không FK chéo DB và `payment-service` là nguồn sự thật dòng tiền; tách package theo domain (`wallet`, `payment`, `vietqr`, `webhook`, `revenue`, `idempotency`) để dễ test/bảo trì; thêm contract test (Pact/OpenAPI validate) giữa `api-gateway` ↔ `payment-service` ↔ `commerce-service`; nếu sau này nhiều service cần phản ứng trạng thái thanh toán, dùng transactional outbox thay vì gọi đồng bộ chuỗi.
7. **Quan sát & vận hành (Observability/Ops):** structured logging có `traceId`, `paymentId`, `provider_tx_id`, `payment_code`; metrics (số giao dịch thành công/thất bại, độ trễ xử lý webhook, số `unmatched` đang `PENDING`, số `LATE_PAYMENT_REFUND`); alert khi `unmatched > 0` kéo dài hoặc signature fail tăng vọt; health/readiness probe, graceful shutdown; runbook xử lý sự cố (tiền về muộn, sai nội dung, webhook downtime).
8. **Chiến lược kiểm thử & CI:** Testcontainers PostgreSQL cho integration/concurrency (không mock DB cho `SELECT FOR UPDATE`/CHECK/UNIQUE); test property-based cho phân bổ demo/real và hoàn tiền một phần; test negative/fuzz cho webhook payload; chạy test migration trên DB trống và DB có dữ liệu; CI chặn merge nếu concurrency test flaky (chạy lặp nhiều lần).
9. **Quản lý tiến độ & tài liệu:** Task đã trễ lịch Ngày 11–12; cần cập nhật trạng thái task board hằng ngày, cắt phạm vi MUST tối thiểu (đẩy SHOULD CASH 3 bước/UI đối soát sang Ngày 15), ghi ADR ngắn cho các quyết định kiến trúc (2 bút toán cho VIETQR, bỏ FK `payment_allocations → wallet_transactions`, chọn 1 provider webhook trước), và giữ ERD/migration/báo cáo luôn đồng bộ. Chuẩn bị sẵn môi trường HTTPS/tunnel để không bị chặn bước test 5.000 đ.


---

## 11. Nhật ký triển khai thực tế (29/12/2026)

### 11.1. Đã triển khai

- **Schema & migration:** `backend/payment-service/src/main/resources/db/migration/V2__payment_core_schema.sql` với 12 bảng (`wallets`, `payments`, `idempotency_keys`, `payment_refunds`, `vietqr_payment_codes`, `payment_allocations`, `bank_transfers`, `wallet_transactions`, `unmatched_bank_transfers`, `payment_webhook_events`, `payment_outbox_events`, `reconciliation_runs`), trigger append-only chặn `UPDATE`/`DELETE`/`TRUNCATE` trên `wallet_transactions`, CHECK số dư `>= 0`, CHECK audit `ADMIN_CREDIT`, `UNIQUE (provider, provider_tx_id)`, `UNIQUE (scope, idempotency_key)`.
- **Ví 2 túi & sổ cái:** `WalletService`, `PaymentService`, `LedgerService`, `AllocationCalculator` — tạo ví lười (`INSERT ... ON CONFLICT DO NOTHING` + `SELECT ... FOR UPDATE`), tiêu `demo_balance` trước rồi `real_balance`, trả `missingAmount` khi thiếu, hoàn đúng túi (`payment_allocations`, ưu tiên hoàn `REAL` trước), `ADMIN_CREDIT` vào demo có `created_by` + `note`, `entry_group_id` + `counter_account` cho kế toán kép.
- **Idempotency:** `IdempotencyService` (Stripe-style) cho `/internal/payments/**` và admin credit — lưu `request_hash` SHA-256, trạng thái `IN_PROGRESS → DONE`, replay cùng response kèm `Idempotent-Replayed: true`, payload khác trả `409 IDEMPOTENCY_CONFLICT`, job dọn key hết hạn.
- **VietQR:** `VietQrService` sinh `payment_code` dạng `HS247...`, hạn 14 phút (< 15 phút giữ kho), job `@Scheduled` quét `EXPIRED`, API tạo mã và poll trạng thái.
- **Webhook & đối soát:** `WebhookSignatureVerifier` (SePay HMAC-SHA256/API key, payOS HMAC-SHA256 sorted data, kiểm tra `X-Timestamp`), `WebhookService` lưu raw payload + chống trùng `provider_tx_id` bằng `ON CONFLICT DO NOTHING`, ghi `unmatched_bank_transfers` khi sai tiền/sai nội dung/không tìm thấy mã, `LATE_PAYMENT_REFUND` vào `real_balance` khi trễ, endpoint giả lập `POST /internal/payments/webhooks/simulate` chỉ bật khi `PAYMENT_WEBHOOK_SIMULATION_ENABLED=true`.
- **Doanh thu & admin:** `RevenueService` + `GET /api/v1/revenue/summary` và `/api/v1/revenue/daily` tách 2 dòng (`REAL_PAYMENT − REAL_PAYMENT_REFUND` và `DEMO_CREDIT − DEMO_CREDIT_REFUND`), loại trừ nạp ví/`ADMIN_CREDIT`/`LATE_PAYMENT_REFUND`, đúng biên ngày `Asia/Ho_Chi_Minh`; `UnmatchedService` + API admin xem/resolve unmatched; `ReconciliationService` + job đối soát định kỳ `SUM(ledger) == balance` và `SUM(allocations) == payments.amount`; `OutboxService` ghi `payment_outbox_events` cùng transaction.
- **Gateway & hạ tầng:** whitelist `POST /api/v1/webhooks/**` trong `JwtGatewayFilter` (vẫn strip `X-User-*`), test gateway xanh; cập nhật `docker-compose.yml` và `.env.example` cho `payment-service` (secret để trống mặc định).
- **Tài liệu:** `docs/contract_payment_internal.md` (contract nội bộ cho `commerce-service`), `docs/ADR-payment-core.md` (ADR-1..ADR-8), báo cáo này.

### 11.2. Kết quả kiểm thử

- `:payment-service:test`: **43/43 test xanh** (unit + integration + API) trên PostgreSQL 18 local tạm.
- `:api-gateway:test`: xanh (bao gồm 2 test mới cho webhook POST public và GET vẫn 401).
- `:payment-service:bootJar`: `BUILD SUCCESSFUL`.
- **Smoke Docker Compose (29/12/2026):** build + khởi động đủ 6 container (healthy); Flyway V1+V2 xanh trên PostgreSQL 17 (`payment_db` đủ 12 bảng); `infra/scripts/smoke-services.sh` **ĐẠT toàn bộ** (health 5 service, chặn bypass nội bộ, JWT/session 1 thiết bị, CORS, commerce/payment forwarding, AI SSE, logout từ xa). Đã kiểm tra live `POST /api/v1/webhooks/sepay` qua Gateway tới được `payment-service` (`WEBHOOK_NOT_CONFIGURED` do chưa có secret) và `GET` vẫn 401.
- **Sửa hạ tầng Docker:** thêm `sharing=locked` cho Gradle cache mount trong 4 Dockerfile; chuyển runtime 4 Dockerfile sang `eclipse-temurin:21-jdk-alpine` do `21-jre-alpine` bị SIGBUS trên Docker Desktop hiện tại.

### 11.3. Còn thiếu / bước tiếp theo

1. **Biên bản test webhook thật 5.000 đ (P0 đầu ra):** cần tài khoản payOS hoặc SePay + URL HTTPS công khai (staging hoặc Cloudflare Tunnel/ngrok), điền secret qua biến môi trường, chạy giao dịch 5.000 đ thật và ghi `docs/bien_ban_test_webhook_5000d.md` (che secret, kèm log/DB snapshot, kiểm tra gửi lặp không cộng trùng).
2. **Tích hợp `commerce-service` (Task 9):** gọi `/internal/payments/charge` và `/refund` theo `docs/contract_payment_internal.md`.
