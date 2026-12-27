# Kế hoạch nâng cấp Security Config cho HomeSOS247

- **Ngày lập:** 25/12/2026
- **Cập nhật trạng thái:** 27/12/2026 — đã triển khai các hạng mục bên dưới, bổ sung kiểm soát thiết bị (1 phiên hoạt động realtime) và chuyển sang xác minh email bắt buộc thay SMS OTP
- **Phạm vi:** api-gateway, user-staff-service (và tái sử dụng cho commerce/payment sau này), infra/nginx
- **Trạng thái:** Đã triển khai phần lớn; các mục còn lại (kiểm thử runtime Docker/Postgres/Flyway V5, SMTP/Nginx thật, Redis Phase 2, các đề xuất ngoài phạm vi `user-staff-service`) được ghi rõ trong từng dòng và mục 6

---

## 1. Mục tiêu

Khép kín lớp cấu hình bảo mật từ biên (Nginx) → Gateway → Service nội bộ, đảm bảo:

1. Phản hồi 401/403 luôn thống nhất một định dạng JSON (`success`, `errorCode`, `message`).
2. CORS cho APK Capacitor + Web Admin đọc từ biến môi trường, **không dùng `*`**.
3. Chặn brute-force login/register ngay tại Nginx bằng `limit_req` (không tốn thêm RAM/container).
4. Security headers tập trung tại Nginx (HSTS, nosniff, DENY, Referrer-Policy).
5. Không lộ Swagger/API-docs ở production (nếu thêm springdoc sau này).
6. Giữ cửa sổ rủi ro Access Token ngắn để bù cho việc chưa có Redis blacklist.

---

## 2. Đối chiếu hiện trạng (25/12/2026)

| # | Hạng mục | Trạng thái | Ghi chú & việc cần làm |
|---|---|---|---|
| 1 | Stateless & tắt CSRF | Đạt | `user-staff-service` đã STATELESS + `csrf.disable()`; gateway WebFlux phi trạng thái. |
| 2 | CORS khóa chặt domain | **Đạt** | `CorsConfig` ở gateway đọc `CORS_ALLOWED_ORIGINS`, không dùng `*`; đã bổ sung `X-Device-Id`, `X-Device-Name`, `X-Device-Platform` vào allowedHeaders cho APK Capacitor/Web Admin. |
| 3 | Phân tầng endpoint & Default Deny | Đạt (mức Role) | Đã tách permitAll/auth và chốt `.anyRequest().authenticated()`. 3 role cố định dùng `@PreAuthorize` là đủ, chưa cần bảng Permission. |
| 4 | Filter Chain & Gateway verify JWT | **Đạt** | `api-gateway` verify JWT (có claim `sid`), gọi nội bộ kiểm tra phiên realtime, strip header giả, gắn `X-User-Id`, `X-User-Role`, `X-Session-Id`, `X-Internal-Token`. Dùng HMAC đối xứng (`JWT_SECRET`) thay RS256 — chấp nhận vì chỉ Gateway verify, service chỉ tin Gateway. |
| 5 | 401/403 chuẩn JSON | **Đạt** | `JwtGatewayFilter` trả 401/403 JSON; `SecurityConfig` của `user-staff-service` có `AuthenticationEntryPoint` / `AccessDeniedHandler` dùng `SecurityErrorResponseWriter` → JSON thống nhất. |
| 6 | Rate Limiting (login/register) | **Đạt** | `infra/nginx/nginx.conf` có `limit_req_zone` cho `/api/v1/auth/(login|register)` (10r/m, burst 5, 429) — cần `nginx -t` khi chạy VPS thật. |
| 7 | BCrypt & Secrets qua `.env` | **Đạt** | Đã dùng `BCryptPasswordEncoder(12)`, secrets qua `.env`; `init-schemas.sql` dùng biến psql thay mật khẩu hardcode. Ở production vẫn bắt buộc đổi mật khẩu mạnh. |
| 8 | Security Headers | **Đạt** | `infra/nginx/nginx.conf` đã khai báo HSTS, nosniff, DENY, Referrer-Policy, `server_tokens off`. |
| 9 | Tắt Swagger ở Prod | N/A | Repo chưa dùng `springdoc-openapi`; `/actuator/**` chỉ expose `health`. |
| 10 | Thu hồi Token (Revocation) | **Đạt** (Phase 2 tùy chọn thêm Redis) | Access TTL `PT10M`, Refresh `P3D` xoay vòng gắn `session_id`; gateway kiểm tra session realtime nên đăng xuất/khóa tài khoản/chuyển thiết bị có hiệu lực ngay. Chưa có Redis blacklist `jti` — Phase 2 nếu cần. |
| 11 | Xác minh tài khoản (thay SMS OTP) | **Đạt (code + unit test)** | Bắt buộc email khi đăng ký; mã 6 số HMAC-SHA256 lưu DB (`email_verifications`, migration V5), TTL 10 phút, tối đa 5 lần nhập sai, cooldown gửi lại 60 giây; customer chưa xác minh bị chặn đăng nhập (403); thợ phải xác minh email để hoàn tất hồ sơ. `EMAIL_PROVIDER=log` chỉ dùng dev/mock; staging/production dùng `smtp`. |

---

## 3. Kế hoạch triển khai chi tiết

### 3.1. (Ưu tiên 1) Thống nhất 401/403 JSON — `common-lib` + `SecurityConfig`

**Tệp tác động**

- `backend/common-lib/src/main/java/com/homesos247/common/security/SecurityErrorResponseWriter.java` (mới)
- `backend/user-staff-service/src/main/java/com/homesos247/user/config/SecurityConfig.java`
- Test: `AuthenticatedEndpointSecurityTest` (mới) hoặc bổ sung vào test controller hiện có

**Thiết kế**

Đặt 2 hàm static trong `common-lib` dùng `jakarta.servlet.http.HttpServletResponse` (đã có `compileOnly jakarta.servlet-api` trong `common-lib/build.gradle`):

```java
package com.homesos247.common.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class SecurityErrorResponseWriter {
    private SecurityErrorResponseWriter() {}

    public static void writeUnauthorized(HttpServletResponse response) throws IOException {
        write(response, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
    }

    public static void writeForbidden(HttpServletResponse response) throws IOException {
        write(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "Insufficient permissions");
    }

    public static void write(HttpServletResponse response, int status, String errorCode, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"success\":false,\"errorCode\":\"" + errorCode + "\",\"message\":\"" + message + "\"}"
        );
    }
}
```

Trong `SecurityConfig.securityFilterChain(...)` của `user-staff-service`, thêm:

```java
.exceptionHandling(ex -> ex
        .authenticationEntryPoint((request, response, authException) ->
                SecurityErrorResponseWriter.writeUnauthorized(response))
        .accessDeniedHandler((request, response, accessDeniedException) ->
                SecurityErrorResponseWriter.writeForbidden(response))
)
```

`commerce-service`, `payment-service` sau này dùng lại đúng 2 dòng trên (còn `api-gateway` WebFlux đã tự trả JSON UTF-8 trong filter).

**Lưu ý thứ tự filter:** `InternalTokenAuthFilter` chạy trước Spring Security; nếu thiếu `X-Internal-Token` nó trả 403 `FORBIDDEN_BYPASS` trực tiếp (đã đúng). Các request có internal token nhưng thiếu `X-User-Id` sẽ đi tới `AuthenticationEntryPoint` → giờ trả JSON 401 thay vì HTML/empty 403.

**Kiểm chứng:** gọi thẳng `:8081/api/v1/auth/me` với `X-Internal-Token` hợp lệ nhưng không có `X-User-Id` → `401` JSON đúng format; gọi endpoint `@PreAuthorize("hasRole('ADMIN')")` bằng role `CUSTOMER` → `403` JSON đúng format.

### 3.2. (Ưu tiên 1) CORS cho APK Capacitor & Web Admin — `api-gateway`

**Tệp tác động**

- `backend/api-gateway/src/main/resources/application.yml`
- `.env.example`, `.env` (thêm `CORS_ALLOWED_ORIGINS`)
- Test: `JwtGatewayFilterTest` hoặc `CorsConfigTest` (kiểm tra preflight `OPTIONS` qua gateway)

**Cấu hình `application.yml` (lồng trong `spring.cloud.gateway.server.webflux`):**

```yaml
          globalcors:
            cors-configurations:
              '[/**]':
                allowedOrigins: ${CORS_ALLOWED_ORIGINS:http://localhost:5173,http://localhost:5174}
                allowedMethods:
                  - GET
                  - POST
                  - PUT
                  - PATCH
                  - DELETE
                  - OPTIONS
                allowedHeaders:
                  - Authorization
                  - Content-Type
                  - Accept
                allowCredentials: false
                maxAge: 3600
```

**Giá trị `.env` khi lên staging/production:**

```env
CORS_ALLOWED_ORIGINS=https://staging.homesos247.vn,capacitor://localhost,https://localhost
```

**Lưu ý**

- Không dùng `*` vì sẽ vi phạm nguyên tắc khóa domain; không bật `allowCredentials` (hệ thống dùng Bearer token trong header, không cần cookie).
- Origin `capacitor://localhost` (Android Capacitor WebView) và `https://localhost` (Capacitor iOS/cấu hình tùy chọn) phải có trong danh sách nếu publish APK không dựng server local.
- Trong `JwtGatewayFilter`, nhánh `OPTIONS` đã được cho qua và vẫn strip header nội bộ → preflight không bị chặn 401.
- Kiểm tra lại: Spring Cloud Gateway 5.1.1 hỗ trợ `globalcors` dưới `spring.cloud.gateway.server.webflux` (đã cấu hình đúng prefix `routes`/`httpclient`).
- Nếu dùng `allowedOrigins` dạng chuỗi phân tách dấu phẩy, Spring Boot tự bind sang `List<String>`; cần test lại parse khi có `capacitor://localhost` (có dấu `:`).

### 3.3. (Ưu tiên 1) Security Headers + Rate Limit — `infra/nginx/nginx.conf`

**Tệp tác động:** `infra/nginx/nginx.conf` (file hiện được mount vào `/etc/nginx/conf.d/default.conf`, nên directive cấp `http`/`server` đặt trực tiếp ở đầu file là hợp lệ).

**a) Rate limit login/register (không thêm container, ~vài KB RAM)**

Đặt ở đầu file (cấp `http`, trước `upstream`/`server`):

```nginx
limit_req_zone $binary_remote_addr zone=auth_limit:5m rate=10r/m;
```

Trong block `server { listen 443 ssl; ... }`, thêm location regex (Nginx ưu tiên regex hơn prefix `/api/`, nên nó ăn trước `location /api/`):

```nginx
location ~ ^/api/v1/auth/(login|register)$ {
    limit_req zone=auth_limit burst=5 nodelay;
    limit_req_status 429;

    proxy_pass http://api_gateway;
    proxy_http_version 1.1;
    proxy_set_header Connection "";
    proxy_set_header X-Internal-Token "";
    proxy_set_header X-User-Id "";
    proxy_set_header X-User-Role "";
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_connect_timeout 5s;
    proxy_read_timeout 30s;
}
```

> Ghi chú: khi bị chặn, Nginx trả `429` dạng HTML mặc định; có thể thêm `error_page 429 = @too_many_requests;` trả JSON `{"success":false,"errorCode":"RATE_LIMITED","message":"Too many requests"}` nếu muốn FE hiển thị đẹp (khi triển khai thật).

**b) Security Headers trong block 443**

```nginx
add_header X-Content-Type-Options "nosniff" always;
add_header X-Frame-Options "DENY" always;
add_header Referrer-Policy "strict-origin-when-cross-origin" always;
add_header Strict-Transport-Security "max-age=31536000; includeSubDomains" always;
```

> Lưu ý Nginx: `add_header` ở server block không tự kế thừa xuống location nào có `add_header` riêng; kiểm tra không sinh header trùng và nhớ `always` để trả cả response lỗi 4xx/5xx. Khi test local HTTP (không SSL), HSTS chỉ có tác dụng trên HTTPS nên an toàn.

### 3.4. (Ưu tiên 2) Tắt Swagger/OpenAPI ở Production

Hiện repo **chưa khai báo `springdoc-openapi`** trong `build.gradle`. Khi bổ sung (hoặc khi dùng actuator docs), thêm vào profile `prod` (ví dụ `application-prod.yml`) cho từng service Java:

```yaml
springdoc:
  api-docs:
    enabled: false
  swagger-ui:
    enabled: false
```

Nếu không dùng springdoc thì ghi nhận "N/A" trong checklist; riêng `/actuator/**` chỉ expose `health` (đã cấu hình `management.endpoints.web.exposure.include: health` ở gateway và user-staff-service) — giữ nguyên, không expose `env`/`beans` ở prod.

### 3.5. (Ưu tiên 2) Cửa sổ rủi ro Access Token & kiểm soát phiên thiết bị

- **Đã áp dụng:** `app.security.access-token-ttl: PT10M`, Refresh Token `P3D` lưu băm trong Postgres (`refresh_tokens`). Mỗi phiên đăng nhập tạo 1 bản ghi `device_sessions` (partial unique index `uq_device_sessions_one_active_per_user` — mỗi tài khoản chỉ có 1 phiên `ACTIVE` realtime tại một thời điểm); đăng nhập thiết bị mới sẽ tự động chuyển phiên cũ sang `REPLACED`, đăng xuất thiết bị từ xa chuyển sang `REVOKED`, đổi mật khẩu/khóa tài khoản/ẩn danh thu hồi toàn bộ token + phiên.
- **Gateway kiểm tra realtime:** `JwtGatewayFilter` yêu cầu claim `sid`, gọi nội bộ `GET /internal/auth/sessions/{sessionId}/validate` cho từng request protected → trả `401` với `errorCode` `DEVICE_REPLACED`/`SESSION_REVOKED`/`SESSION_INVALID`/`SESSION_REQUIRED` (hoặc `503 SESSION_CHECK_UNAVAILABLE` nếu service kiểm tra không phản hồi — fail-closed). Nhờ vậy khóa tài khoản/đăng xuất/chuyển thiết bị có hiệu lực ngay trên gateway, không còn khoảng mù 10–15 phút như trước.
- **API phía client:** `GET /api/v1/auth/devices` (xem thiết bị đã/đang đăng nhập), `POST /api/v1/auth/devices/{sessionId}/logout` (đăng xuất thiết bị), `POST /api/v1/auth/logout` (đăng xuất phiên hiện tại); FE tự động nhận diện `DEVICE_REPLACED`/`SESSION_REVOKED`, xóa token và báo người dùng.
- **Còn lại (Phase 2):** Redis blacklist `jti` cho Access Token (giảm round-trip nội bộ và phòng khi có service dùng token ngoài gateway); hiện tại đã chấp nhận fail-closed qua internal check.
- **Ghi chú:** JWT Access `PT10M` vẫn ngắn để giảm phụ thuộc vào blacklist; không tăng TTL.

### 3.6. (Ưu tiên 3) Siết secrets & tài khoản mặc định

- **Đã áp dụng:** `infra/postgres/init-schemas.sql` dùng biến `psql` (không hardcode mật khẩu); `.env` nằm trong `.gitignore`, `.env.example` để trống giá trị nhạy cảm và bổ sung `CONSENT_ALLOWED_VERSIONS`.
- **Tài khoản thợ:** Admin tạo thợ sẽ nhận mật khẩu tạm ngẫu nhiên 12 ký tự (không còn mặc định `123456`), cờ `must_change_password = true`; thợ bị chặn đổi mật khẩu trước (`JwtGatewayFilter` chỉ cho các route change-password/me/logout/devices khi còn cờ) và chặn mở ca qua `profileCompleted`/CCCD approved. Thợ tự khai email bắt buộc và phải xác minh email thì `profileCompleted` mới `true`.
- **Audit:** `audit_logs` (append-only, trigger chặn UPDATE/DELETE ở V4) ghi nhận thao tác nhạy cảm (duyệt/từ chối CCCD, xem CCCD, khóa/mở thợ, tạo tài khoản, ẩn danh, xác minh email…).

### 3.7. (Ưu tiên 1) Xác minh email tài khoản — thay cho SMS OTP

Do SRS ghi nhận **không tích hợp SMS OTP** ở MVP, hệ thống chuyển sang xác minh email bắt buộc cho tài khoản khách hàng và email thợ trong hồ sơ tự khai (vẫn giữ ràng buộc `phone_number` UNIQUE):

- **Dữ liệu (migration `V5__email_verification.sql`):** `users.email_verified`/`email_verified_at`; bảng `email_verifications` (`email`, `code_hash`, `expires_at`, `attempts`, `max_attempts`, `consumed_at`, `created_at`). User có sẵn trước V5 được đánh dấu `email_verified = true` để không khóa tài khoản hiện hữu. Ẩn danh/xóa dữ liệu cá nhân cũng xóa `email_verifications` và đặt lại `email_verified = false`.
- **Mã xác minh:** 6 chữ số sinh bằng `SecureRandom`, lưu dạng `HMAC-SHA256("email-verification:" + email + ":" + code)` (khóa từ `JWT_SECRET`, không lưu plaintext). Hết hạn sau 10 phút; nhập sai tối đa 5 lần; gửi lại tối thiểu cách 60 giây (429 nếu trong cooldown); mã cũ chưa dùng bị vô hiệu hóa khi phát mã mới.
- **API public qua Gateway (`PUBLIC_POST_PATHS`, Nginx `limit_req`):**
  - `POST /api/v1/auth/register` → `201 { email, requiresEmailVerification: true }` (chưa mở phiên đăng nhập).
  - `POST /api/v1/auth/verify-email` (`{ email, code }`) → xác minh, ghi `audit_logs` action `VERIFY_EMAIL`; idempotent nếu đã xác minh.
  - `POST /api/v1/auth/resend-verification` (`{ email }`) → luôn trả 200 với email không tồn tại/đã xác minh (chống dò tài khoản).
- **Đăng nhập & hồ sơ thợ:** `CUSTOMER` chưa xác minh bị trả `403` kèm thông báo xác minh email; `STAFF`/`ADMIN` vẫn đăng nhập được, nhưng thợ bắt buộc xác minh email khi tự khai hồ sơ (`updateMyProfile` gửi mã khi lưu email mới; đổi email sẽ reset `email_verified = false` và phát mã mới) trước khi `profileCompleted = true` và qua `StaffOnboardingGuard`.
- **Cấu hình gửi mail:** `EMAIL_PROVIDER=log` (mặc định, chỉ dev/mock: log `EMAIL_VERIFICATION_CODE` để smoke/dev lấy mã) hoặc `EMAIL_PROVIDER=smtp` dùng `spring-boot-starter-mail` với `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS`. Staging/production bắt buộc `smtp`; nếu gửi thất bại trả `503` và rollback transaction phát mã.
- **Giới hạn chấp nhận ở MVP:** SMS OTP vẫn ngoài phạm vi; `resend-verification` chống enumeration nhưng có thể lệch thời gian xử lý giữa email tồn tại/không tồn tại (có thể giả lập độ trễ Phase 2); `EMAIL_PROVIDER=log` không được dùng ở production.

---

## 4. Thứ tự thực hiện & ước lượng

| Thứ tự | Việc | Ước lượng | Phụ thuộc |
|---|---|---|---|
| 1 | `SecurityErrorResponseWriter` trong `common-lib` + gắn `exceptionHandling` vào `user-staff-service/SecurityConfig` + unit test | ~1–2 giờ | Không |
| 2 | `globalcors` trong `api-gateway/application.yml`, thêm `CORS_ALLOWED_ORIGINS` vào `.env.example` | ~1 giờ | Cần `api-gateway` (đã có) |
| 3 | `limit_req_zone` + security headers + location auth limit trong `nginx.conf` | ~1 giờ | Cần nginx config hiện tại |
| 4 | Ghi chú Swagger/Actuator prod + rà secrets `init-schemas.sql` | ~30 phút | Chạy staging/prod |
| 5 | Cập nhật test & kiểm thử tay (bảng phía dưới) | ~1 giờ | 1–3 |

Tổng: khoảng **0,5 ngày làm việc**, không tăng RAM container.

---

## 5. Kiểm thử & tiêu chí nghiệm thu (Definition of Done)

- [x] `./gradlew test` xanh (174 test toàn bộ backend: user-staff 104, api-gateway 34, common-lib 30, commerce 3, payment 3 — 0 lỗi, 1 skip có sẵn cần Postgres); `build:mobile` và `build:admin` của `client-app` xanh. Có test cho `SecurityErrorResponseWriter`/`GlobalExceptionHandler`, CORS + device headers, `JwtGatewayFilter` kiểm tra phiên, `EmailVerificationServiceImpl` (phát/xác minh mã, sai mã, hết hạn, cooldown, email không tồn tại) và `SmtpEmailVerificationSender`.
- [ ] Gọi thẳng `user-staff-service:8081` (có `X-Internal-Token`) thiếu `X-User-Id` → `401` JSON; gọi API admin bằng role CUSTOMER → `403` JSON (không còn lỗi mặc định HTML/trống). *(cần chạy live khi bật Docker)*
- [ ] `curl -i -X OPTIONS http://localhost:8080/api/v1/auth/login -H "Origin: capacitor://localhost" -H "Access-Control-Request-Method: POST" -H "Access-Control-Request-Headers: authorization,content-type,x-device-id"` → trả `Access-Control-Allow-Origin: capacitor://localhost`; origin lạ (ví dụ `https://evil.example`) → không có header CORS allowed. *(mới kiểm chứng bằng unit test)*
- [ ] Gọi login quá 10 lần/phút từ cùng IP qua Nginx → `429`. *(cần chạy live trên Nginx)*
- [ ] `curl -I https://<staging>/api/v1/wards` thấy đủ `Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy`. *(cần chạy live trên Nginx)*
- [ ] `/actuator/env`, `/swagger-ui/**` không truy cập được từ Internet. *(repo chưa có springdoc; actuator chỉ expose health)*
- [x] `docker compose config` hợp lệ; không phát sinh container/RAM mới.
- [ ] Chạy live `infra/scripts/smoke-services.sh` khi Docker bật: đăng ký/đăng nhập 2 thiết bị → thiết bị cũ nhận `401 DEVICE_REPLACED`; danh sách thiết bị; đăng xuất từ xa → token cũ `401 SESSION_REVOKED`.
- [ ] Chạy live Flyway `V5` trên Postgres/Docker: đăng ký tài khoản mới → chưa xác minh bị `403` khi login → nhập mã `EMAIL_VERIFICATION_CODE` (provider `log`) → login thành công; kiểm tra tài khoản tạo trước V5 vẫn đăng nhập được. *(mới chạy unit test)*
- [ ] Kiểm chứng gửi email thật qua `EMAIL_PROVIDER=smtp` trên staging (hộp thư nhận đúng mã, từ `MAIL_FROM`, không ghi mã ra log). *(cần cấu hình SMTP staging)*

---

## 6. Rủi ro & lưu ý khi triển khai

- **CORS biến môi trường:** chuỗi phân tách dấu phẩy có thể vướng syntax nếu giá trị chứa khoảng trắng/ngoặc; test boot gateway với đúng giá trị `.env` thật.
- **`limit_req` shared memory 5m** dùng vài MB RAM nhỏ, đủ cho vài nghìn IP; `rate=10r/m` khá chặt khi nhiều người cùng NAT — có thể nâng `burst=5` (đã có) hoặc tách zone riêng cho register.
- **Nginx location regex** phải khai báo lại đầy đủ `proxy_pass` + strip header vì nó không kế thừa từ `location /api/`.
- **Header HSTS** chỉ nên bật lâu dài (không `preload`) cho tới khi chắc chắn toàn bộ subdomain đều HTTPS.
- **Redis blacklist Access Token** nằm ngoài phạm vi MVP (trần RAM 4 GB); gateway đã kiểm tra phiên realtime qua internal call nên đăng xuất/khóa/chuyển thiết bị có hiệu lực ngay, không còn khoảng mù 10–15 phút cho các request đi qua gateway. Rủi ro còn lại chỉ là nếu một service nội bộ bị gọi trực tiếp bằng Access Token (không qua gateway) — cần giữ mạng nội bộ kín và siết `X-Internal-Token`.
- **Xác minh email:** Không để `EMAIL_PROVIDER=log` ở staging/production vì log container sẽ chứa mã xác minh; phải đặt `EMAIL_PROVIDER=smtp` và SMTP credentials qua `.env`. Khi nâng cấp DB đã có dữ liệu, migration `V5` tự đánh dấu tài khoản cũ là `email_verified = true`; nếu đổi email thợ thì `email_verified` bị reset và cần xác minh lại. `email_verifications` dùng chung khóa `JWT_SECRET` để tính HMAC mã — có thể tách khóa riêng ở Phase 2.
