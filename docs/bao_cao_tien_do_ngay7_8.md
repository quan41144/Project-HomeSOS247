# Báo cáo tiến độ Task 5 — Ngày 7–8 (Mốc Velocity Gate)

- **Ngày rà soát:** 27/12/2026
- **Task:** `[BE] user-staff-service: Auth/Refresh, SĐT duy nhất, Consent, CCCD+HMAC, Phường/Xã Hà Nội, 5 ca Selfie và khóa tài khoản thợ` — MUST, 4 điểm, Ngày 7–8
- **Nhánh làm việc khi rà soát:** `feat/infra-p0` (HEAD `ca1d707`), toàn bộ thay đổi Ngày 7–8 nằm trong working tree chưa commit
- **Cập nhật theo yêu cầu:** chuyển sang **xác minh email bắt buộc thay SMS OTP** (SRS v2.4 vẫn ghi SMS OTP ngoài phạm vi MVP) và bổ sung **kiểm soát thiết bị 1 phiên realtime/tài khoản**

---

## 1. Tỷ lệ hoàn thành

| Phạm vi | Kết quả |
|---|---|
| Mã nguồn + unit test + build các mục MUST của Task 5 | **Đạt 100%** (104 test `user-staff-service` + 34 test `api-gateway`; tổng backend 174 test, 0 lỗi, 1 skip có sẵn cần Postgres; `build:mobile` và `build:admin` xanh) |
| Nghiệm thu tổng thể (gồm kiểm chứng runtime) | **~85%** — còn nợ chạy thật Docker Compose/Flyway V5/Postgres, `smoke-services.sh`, `nginx -t` và gửi mail SMTP thật; không thực hiện trong lượt rà soát này |
| Phần đề xuất thuộc sprint khác / Phase 2 | Chưa làm (đúng phạm vi) — xem mục 4 |

> Công thức ước lượng: **11/13 tiêu chí nghiệm thu** đã có code + kiểm thử tự động; **2/13 tiêu chí** còn lại là kiểm chứng runtime (Docker/Postgres/Flyway V5/SMTP/Nginx/E2E) → ~85%.

---

## 2. Đối chiếu từng yêu cầu Task 5 (MUST)

| # | Yêu cầu | Trạng thái | Minh chứng chính |
|---|---|---|---|
| 1 | Auth JWT Access ngắn + Refresh xoay vòng lưu băm, thu hồi khi đổi mật khẩu/khóa/xóa | Đạt (code + test) | `AuthServiceImpl`, `JwtTokenProvider`, `RefreshTokenRepository`; ACCESS `PT10M`, REFRESH `P3D`, băm SHA-256, phát hiện dùng lại refresh cũ; `AuthServiceRotationTest` |
| 2 | BCrypt, `phone_number` UNIQUE, ADMIN đầu tiên nạp từ `INITIAL_ADMIN_PASSWORD` và bắt đổi mật khẩu | Đạt (code + test) | `BCryptPasswordEncoder(12)`, `uq_users_phone_number` (V1), `AdminPasswordInitializer` + `must_change_password`; `AdminPasswordInitializerTest` |
| 3 | **Xác minh email bắt buộc (thay SMS OTP)** | Đạt (code + test) | Migration `V5__email_verification.sql`, `EmailVerificationServiceImpl`, `AuthController` (`register`, `verify-email`, `resend-verification`), `SmtpEmailVerificationSender`/`LoggingEmailVerificationSender`; chặn `CUSTOMER` chưa xác minh khi login (403); ẩn danh xóa `email_verifications`; test `EmailVerificationServiceImplTest`, `SmtpEmailVerificationSenderTest`, `AuthServiceTest`, `AuthControllerTest` |
| 4 | `user_consents` lưu `policy_version`, `accepted_at`, `revoked_at` cho CCCD, Selfie, tọa độ 1 lần (90 ngày), ảnh hiện trường `max(90 ngày, warranty_expires_at)` | Đạt (schema + consent API) | V1 `user_consents` gồm 4 loại consent; `ConsentServiceImpl` kiểm tra whitelist `CONSENT_ALLOWED_VERSIONS`, idempotent, thu hồi; luồng ca trực/CCCD bắt buộc consent active; evidence sử dụng cho nghiệp vụ đơn/ảnh hiện trường thuộc sprint sau |
| 5 | `cccd_encrypted` + `cccd_hmac` UNIQUE; mã hóa AES-256-GCM + HMAC, che khi hiển thị, audit khi xem | Đạt (code + test) | `CccdCryptoServiceImpl`, `StaffServiceImpl.submitMyCccd`/`revealCccd`, `StaffDtoRedactionTest`, `CccdCryptoServiceTest`, `AdminStaffCccdSecurityTest` (403 non-admin) |
| 6 | Ảnh CCCD lưu vùng tạm mã hóa ngoài `/uploads` và ngoài backup, tự xóa sau duyệt/từ chối hoặc 7 ngày | Đạt (code + test) | `CccdTempPhotoStorageImpl` (`./data/cccd-tmp` / volume riêng `user_staff_cccd_tmp`), `CccdTempCleanupJob`; duyệt bắt buộc đủ 2 ảnh và xóa ngay sau duyệt/từ chối; `CccdTempPhotoStorageTest`, `StaffServiceTest` |
| 7 | Seed Phường/Xã Hà Nội & `service_zones`, CRUD `customer_addresses` | Đạt (code + test) | `V2__seed_hanoi_zones_wards.sql`, `GeoController`, `CustomerAddressController` có role guard + IDOR check; `GeoServiceTest`, `CustomerAddressServiceTest`, `CustomerAddressControllerSecurityTest` |
| 8 | 5 ca 24/7 (1 lần Selfie/chuỗi ca liền) | Đạt (code + test) | `ShiftSlot` 5 ca, `TimeSlotUtils` quy đổi UTC+7 qua `00:00`; `ShiftServiceImpl.checkInWithSelfie` gộp chuỗi ca liền (EVENING→NIGHT…), tạo `shift_checkins` + `consent SELFIE`; `ShiftOvernightAndChainTest` |
| 9 | Khóa tài khoản thợ (`is_active = false` + thu hồi token/phiên) | Đạt (code + test) | `StaffServiceImpl.lockStaff`/`unlockStaff`, thu hồi refresh tokens + device sessions, ghi `audit_logs`; gateway kiểm tra session realtime; `StaffServiceTest`, `JwtGatewayFilterTest` |
| 10 | 5 ca Selfie xóa sau 90 ngày, không báo xóa nếu storage lỗi | Đạt (code + test) | `SelfieRetentionCleanupJob`, Cloudinary `authenticated`; `SelfieRetentionCleanupJobTest`, `CloudinarySelfiePhotoStorageTest` |
| 11 | **Kiểm soát thiết bị (yêu cầu bổ sung):** 1 phiên `ACTIVE` realtime/tài khoản, xem thiết bị, đăng xuất từ xa | Đạt (code + test) | Migration `V4`, `device_sessions` partial unique index, `InternalSessionController`, `JwtGatewayFilter` gọi validate session realtime, `GET /auth/devices`, `POST /auth/devices/{id}/logout`, FE `DeviceSessionsPanel`/`AdminSessionsPage`; `AuthServiceRotationTest`, `JwtGatewayFilterTest` |
| 12 | Đầu ra: test 403 CCCD, xoay vòng token, ca qua 00:00 | Đạt | `AdminStaffCccdSecurityTest`, `AuthServiceRotationTest`, `ShiftOvernightAndChainTest` |
| 13 | Kiểm chứng runtime (Docker/Postgres/Flyway V5, smoke, Nginx, SMTP thật) | **Chưa chạy** | Cần bật Docker Compose và cấu hình SMTP thật để nghiệm thu; xem mục 5 |

---

## 3. Thay đổi xác minh email đã triển khai

- **Schema:** `V5__email_verification.sql` thêm `users.email_verified`, `users.email_verified_at`, bảng `email_verifications`; user cũ được đánh dấu đã xác minh để giữ tương thích.
- **API:** `POST /api/v1/auth/register` trả `201 { email, requiresEmailVerification: true }` (không mở phiên); `POST /api/v1/auth/verify-email`; `POST /api/v1/auth/resend-verification` (public qua Gateway + Nginx `limit_req`).
- **Bảo mật:** mã 6 số `SecureRandom`, lưu HMAC-SHA256 (không lưu plaintext), TTL 10 phút, tối đa 5 lần nhập sai, cooldown gửi lại 60 giây, so sánh constant-time, chống enumeration khi gửi lại, ghi `audit_logs` action `VERIFY_EMAIL`.
- **Luồng người dùng:**
  - Khách hàng: đăng ký → nhận mã qua email → xác minh → đăng nhập. Chưa xác minh bị `403` khi đăng nhập.
  - Thợ: Admin chỉ cấp SĐT + mật khẩu tạm; thợ đăng nhập → đổi mật khẩu → tự khai hồ sơ có email bắt buộc → hệ thống gửi mã → xác minh thì `profileCompleted` mới `true` (đổi email sẽ reset và gửi mã lại).
- **Cấu hình:** `EMAIL_PROVIDER=log` (mặc định dev/mock, mã ghi log container để dev/smoke lấy) hoặc `EMAIL_PROVIDER=smtp` + `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS` cho staging/production.

---

## 4. Phần chưa làm (thuộc sprint khác / ngoài phạm vi)

- **Task SHOULD (N20):** offboarding cascade tự hủy đơn/offer, `ward_adjacency`, luồng `SCHEDULED`.
- **Task COULD (N10):** tổng hợp ca tháng và các tiện ích tài khoản mở rộng (phần xem/đăng xuất thiết bị đã có do yêu cầu bổ sung).
- **Phase 2 bảo mật:** Redis blacklist `jti`, tách khóa HMAC riêng cho mã xác minh email, cân bằng thời gian phản hồi `resend-verification`.
- **Service khác:** `commerce-service`, `payment-service`, `ai-assistant-service` chưa có luồng auth nên chưa viết xác minh email (chỉ `api-gateway` cập nhật route public + `user-staff-service` triển khai).
- **Ngoài phạm vi SRS MVP:** tích hợp SMS OTP thật (đã thay bằng xác minh email).
- **Kiểm chứng runtime:** Docker Compose/Flyway V5/Postgres, `smoke-services.sh`, `nginx -t`, SMTP thật, kiểm thử tay UI.

---

## 5. Hướng dẫn kiểm chứng thủ công

```powershell
# Backend (đã chạy xanh: 174 test, 0 lỗi, 1 skip)
cd backend
.\gradlew.bat test --console=plain

# Frontend (đã chạy xanh)
cd client-app
npm.cmd run build:mobile
npm.cmd run build:admin

# Runtime (cần Docker + Postgres/SMTP staging)
docker compose --env-file .env up --build -d
bash infra/scripts/smoke-services.sh
# Dev/mock: mã xác minh nằm trong log; staging/prod bắt buộc EMAIL_PROVIDER=smtp
docker logs homesos-user-staff 2>&1 | grep EMAIL_VERIFICATION_CODE
```
