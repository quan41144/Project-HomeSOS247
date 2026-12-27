# HomeSOS 247

> Hệ thống lắp đặt, bảo dưỡng, sửa chữa đồ điện tử gia dụng 24/7, bán linh kiện giao tận nhà và Trợ lý AI tư vấn, xây dựng theo kiến trúc **Polyglot Microservices (5 dịch vụ / 4 DB)**.

![Status](https://img.shields.io/badge/status-Sprint%202%20(21%2F12%2F2026)-orange)
![Java](https://img.shields.io/badge/Java-21%20LTS-007396?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.x-6DB33F?logo=springboot)
![React](https://img.shields.io/badge/React-19%20%2B%20Capacitor-61DAFB?logo=react)
![Python](https://img.shields.io/badge/Python-3.12%20FastAPI-3776AB?logo=python)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17%20(pgvector)-4169E1?logo=postgresql)

## Mục lục

- [1. Giới thiệu](#1-giới-thiệu)
- [2. Tính năng chính](#2-tính-năng-chính)
- [3. Phạm vi MVP](#3-phạm-vi-mvp)
- [4. Kiến trúc](#4-kiến-trúc)
- [5. Tech stack](#5-tech-stack)
- [6. Cấu trúc repository](#6-cấu-trúc-repository)
- [7. Bắt đầu nhanh](#7-bắt-đầu-nhanh)
- [8. Quy ước phát triển](#8-quy-ước-phát-triển)
- [9. Kiểm thử](#9-kiểm-thử)
- [10. Bảo mật và quyền riêng tư](#10-bảo-mật-và-quyền-riêng-tư)
- [11. Lộ trình](#11-lộ-trình)
- [12. Rủi ro và câu hỏi còn mở](#12-rủi-ro-và-câu-hỏi-còn-mở)
- [13. Tài liệu](#13-tài-liệu)
- [14. Đóng góp](#14-đóng-góp)
- [15. Đội ngũ](#15-đội-ngũ)
- [16. Giấy phép](#16-giấy-phép)

---

## 1. Giới thiệu

HomeSOS 247 gồm ứng dụng Android (`.apk` đóng gói bằng Capacitor) cho khách hàng và kỹ thuật viên, cùng Web Admin (PC) cho quản trị viên. Hệ thống phục vụ 5 nhóm thiết bị gia dụng: Tivi (`TV`), Điều hòa (`AIR_CONDITIONER`), Máy giặt (`WASHING_MACHINE`), Tủ lạnh (`FRIDGE`) và Cửa cuốn (`ROLLING_DOOR`).

Hành trình chính của khách hàng:

```text
Hỏi AI (An toàn điện & Tự kiểm tra 60s) -> Đặt thợ ASAP / Mua linh kiện -> Xác minh PIN & Duyệt báo giá -> Ảnh Sau & Thanh toán -> Đánh giá & Bảo hành
```

### Vai trò người dùng

| Vai trò | Cách đăng nhập và điều kiện kích hoạt |
|---|---|
| Khách hàng (`CUSTOMER`) | Tự đăng ký trên Android APK (ràng buộc `phone_number` duy nhất); JWT Access ngắn hạn + Refresh Token xoay vòng; ví 2 túi tạo lười (`0 đ`) |
| Kỹ thuật viên (`STAFF`) | Do Admin cấp tài khoản; bắt buộc đồng ý màn hình Consent và được duyệt CCCD trước khi mở ca |
| Quản trị viên (`ADMIN`) | Tài khoản đầu tiên tạo qua Flyway không chứa mật khẩu, nạp từ `INITIAL_ADMIN_PASSWORD` khi boot lần đầu và bắt buộc đổi mật khẩu |

## 2. Tính năng chính

| # | Miền nghiệp vụ | Phạm vi lõi (`MUST`) | Mở rộng (`SHOULD` / `COULD`) |
|---|---|---|---|
| 1 | Tài khoản, Pháp lý & 5 Ca (`user-staff-service`) | JWT Access/Refresh, SĐT duy nhất, Consent, CCCD mã hóa + HMAC, Phường/Xã Hà Nội (`service_zones`), 5 ca 24/7 + Check-in Selfie hậu kiểm, khóa thợ cơ bản | Offboarding tự động hủy đơn/offer (`SHOULD`), `ward_adjacency` (`SHOULD`), lịch sử Consent/ca (`COULD`) |
| 2 | Catalog, Kho 2 lớp & Bán hàng (`commerce-service`) | Sản phẩm biến thể, dịch vụ, kho 2 lớp ACID, Import `.xlsx` streaming, giỏ DB, đơn mua trả trước (`WALLET`/`VIETQR`, không COD), `DELIVERY_FAILED`/`REFUNDED` | — |
| 3 | Điều phối, Hiện trường & Hậu mãi (`commerce-service`) | FCM, điều phối `ASAP` (`order_offers` 90s, khóa 1-1, nhả đơn, hết ca khi `BUSY`), Đã tới cửa (`STAFF_AT_DOOR`), PIN 4 số, báo giá miễn phí kiểm tra khi sửa, ảnh Sau trước thanh toán, đánh giá, khiếu nại, 1 bảng `audit_logs` gọn | `SCHEDULED` (`SHOULD`), In-App Chat (`SHOULD`), `WAITING_FOR_PARTS` & Claim Bảo hành (`SHOULD`), Đặt hộ Bố Mẹ & Chọn Thợ Ruột (`COULD`) |
| 4 | Thanh toán & Doanh thu (`payment-service`) | Ví 2 túi (`real`/`demo`), `payment_allocations`, VietQR 14p + webhook thật (chống trùng `provider_tx_id`), `unmatched_bank_transfers` tối thiểu, Dashboard 2 dòng (tiền thật + tiền demo) | `CASH` 3 bước chỉ cho Đơn dịch vụ (`SHOULD`) |
| 5 | Trợ lý AI (`ai-assistant-service`) | Tri thức seed sẵn 5 nhóm thiết bị, `sync-catalog` bất đồng bộ theo lô (`content_hash`), RAG Safety-First & Tự kiểm tra 60s, Vision, SSE, xác thực giá/tồn qua `verify-items` | Crawler web tự động + tab quản trị AI trên Admin (`SHOULD`) |

## 3. Phạm vi MVP

Với **1 thành viên** làm trong **8 Sprint (40 ngày làm việc — 29 task)** trên **1 VPS 4 GB RAM**, phạm vi ưu tiên giữ đường chạy chính gọn và ổn định:

| Hạng mục | Cách xử lý trong MVP (v2.4) |
|---|---|
| Nhận diện khuôn mặt / Liveness | Không làm; thay bằng Check-in Selfie 1 lần/chuỗi ca liền kề để làm bằng chứng hậu kiểm cho Admin (không xác thực sinh trắc học tự động) |
| Theo dõi GPS liên tục | Không theo dõi liên tục; chỉ lấy tọa độ 1 lần khi thợ bấm Đã tới cửa (`STAFF_AT_DOOR`) kèm dấu thời gian server để đối soát tranh chấp no-show (lưu tối đa 90 ngày) |
| Thanh toán tiền mặt (`CASH`) | Chỉ áp dụng cho Đơn dịch vụ ở mức `SHOULD`; Đơn mua giao tận nhà chỉ nhận trả trước `WALLET`/`VIETQR` (không COD) |
| Web Admin lõi (`MUST`) | Rút gọn còn 3 màn hình: (1) Nhân sự/CCCD, (2) Danh mục/Kho/Import `.xlsx`/Đơn mua, (3) Dashboard 2 dòng + Khiếu nại/Đối soát |
| Ngoài phạm vi (Out of Scope) | Tính lương/chi trả thu nhập tự động cho thợ, SMS OTP xác minh SĐT, đơn vị vận chuyển ngoài, rút tiền ví ra ngân hàng thật, tổng đài ẩn số VoIP, phụ phí ca đêm động, Sổ Y Bạ Thiết Bị, phát hành Play Store công khai |

## 4. Kiến trúc

Polyglot Microservices gồm 1 API Gateway (Java 21 WebFlux), 3 Java Business Services, 1 Python AI Service (FastAPI, không ONNX) và 1 Client App (React + Capacitor), chạy trên 1 instance PostgreSQL 17 (`pgvector`) tách 4 database và 4 user riêng.

```mermaid
flowchart LR
    APP["Android APK<br/>React + Capacitor + FCM"] -->|"HTTPS /api/v1/**"| NGX["Nginx (:80/:443)"]
    ADM["Web Admin (PC)"] -->|"HTTPS / & /api/v1/**"| NGX
    NGX -->|"/api/v1/** (SSE off-buffer)"| GW["api-gateway (:8080)"]
    NGX -->|"/uploads/** (auth_request)"| VOL[("Private Media Volume")]

    GW -->|"X-Internal-Token + X-User-*"| USR["user-staff-service (:8081)"]
    GW -->|"X-Internal-Token + X-User-*"| COM["commerce-service (:8082)"]
    GW -->|"X-Internal-Token + X-User-*"| PAY["payment-service (:8083)"]
    GW -->|"X-Internal-Token (/api/v1/ai/**)"| AI["ai-assistant-service (:8090)"]

    USR <-.->|"REST (hồ sơ, shifts/covering)"| COM
    COM <-.->|"REST + Idempotency-Key"| PAY
    COM -.->|"REST theo lô (sync-catalog)"| AI
    AI -.->|"REST (verify-items)"| COM

    USR --- DB1[("user_db")]
    COM --- DB2[("commerce_db")]
    PAY --- DB3[("payment_db")]
    AI --- DB4[("ai_db + pgvector")]
```

### Danh sách service

| Service | Port nội bộ | Database | Trách nhiệm chính |
|---|---|---|---|
| `api-gateway` | `8080` | — | WebFlux; verify JWT, xóa/ghi đè `X-User-*`, gắn `X-Internal-Token` cho mọi request chuyển tiếp, chặn `/internal/**`, rate limit AI, proxy SSE |
| `user-staff-service` | `8081` | `user_db` | Auth JWT/Refresh, Consent, CCCD mã hóa + HMAC, địa bàn Hà Nội, hồ sơ thợ, 5 ca 24/7, Check-in Selfie, `shifts/covering` |
| `commerce-service` | `8082` | `commerce_db` | Catalog, kho 2 lớp ACID, Import `.xlsx` streaming, đơn mua trả trước, `staff_dispatch_profiles`, điều phối `ASAP`, đơn dịch vụ, hậu mãi, FCM, `audit_logs` |
| `payment-service` | `8083` | `payment_db` | Ví 2 túi, `payment_allocations`, VietQR + webhook thật (`provider_tx_id` duy nhất), `unmatched_bank_transfers`, thống kê doanh thu 2 dòng |
| `ai-assistant-service` | `8090` | `ai_db` | Python FastAPI (dưới 200 MB RAM, không ONNX); tri thức seed, `sync-catalog` theo lô (`content_hash`), `pgvector` 768d, RAG Safety-First/60s, Vision, SSE |

Các quyết định kiến trúc chi tiết (coarse-grained `commerce-service`, local projection `staff_dispatch_profiles`, tách 4 DB trên cùng 1 instance PostgreSQL chỉ cô lập logic về schema/quyền chứ không cô lập hạ tầng/I/O, và việc ghim **Spring Boot 4.1.x + Spring Cloud 2025.1.2 trở lên** cho khung 8 tuần — lưu ý nhánh `2025.1` hết hỗ trợ mã nguồn mở ngày `31/12/2026` nên không phải lựa chọn dài hạn) được lưu tại `docs/adr/`.

## 5. Tech stack

| Lớp | Công nghệ |
|---|---|
| Backend Java | Java 21, Gradle Multi-Project, Spring Boot 4.1.x, Spring Cloud 2025.1.2+ (Gateway WebFlux), Spring Web, Spring Security, Spring Data JPA, Flyway, RestClient, Apache POI (streaming reader), JJWT, BCrypt |
| AI service | Python 3.12, FastAPI, Uvicorn (`--workers 1`), Pydantic v2, `google-genai`, `httpx`, SQLAlchemy 2, `psycopg`, `pgvector` |
| Dữ liệu | PostgreSQL 17 (`pgvector/pgvector:pg17` — 4 DB/4 user tách quyền, `TIMESTAMPTZ`, `BIGINT` VND, `vector(768)`) |
| Frontend & Mobile | React 19, Vite, Tailwind CSS, shadcn/ui, Capacitor Android (`.apk`, `@capacitor/push-notifications`), Axios, `react-markdown`, Recharts |
| Hạ tầng & Kiểm thử | Docker Compose (`mem_limit`, Swap 4 GB), Nginx Reverse Proxy, Let's Encrypt SSL, GitHub Actions, `pg_dump`/`pg_restore`, JUnit 5, Mockito, Testcontainers, `pytest`, k6, `adb` |

## 6. Cấu trúc repository

```text
HomeSOS247/
├── contracts/                  # (dự kiến) Enum, wards Hà Nội, error-codes, format SSE
├── backend/                    # Gradle Multi-Project (Java 21)
│   ├── common-lib/             # ApiResponse, PageResponse, ErrorCode, GlobalExceptionHandler, TimeSlotUtils, ImageSanitizer, X-Internal-Token, TraceIdFilter
│   ├── api-gateway/            # :8080 (JWT, CORS, traceId, SSE, chặn /internal/**)
│   ├── user-staff-service/     # :8081 -> user_db
│   ├── commerce-service/       # :8082 -> commerce_db (skeleton + Flyway baseline)
│   └── payment-service/        # :8083 -> payment_db (skeleton + Flyway baseline)
├── ai-assistant-service/       # :8090 -> ai_db (FastAPI skeleton, google-genai, spike embedding 768d)
├── client-app/                 # React + shadcn/ui + Capacitor Android
├── infra/
│   ├── postgres/               # 01-init-schemas.sh + init-schemas.sql (4 DB/4 role + pgvector)
│   ├── scripts/                # verify-databases.sh, smoke-services.sh
│   └── nginx/nginx.conf        # Reverse proxy 80/443, SSE off-buffer /api/v1/ai/
├── .github/workflows/          # CI: JUnit 5, pytest, build client-app, verify 4 DB, smoke 5 services
├── docs/                       # Tai_lieu_dac_ta.md (v2.4), Danh_sach_task.xlsx, mau_bang_gia.xlsx (adr/ dự kiến)
├── docker-compose.yml
├── docker-compose.prod.yml     # Overlay production: chỉ mở cổng 80/443
└── README.md
```

## 7. Bắt đầu nhanh

### Yêu cầu

- Git, Docker, Docker Compose, JDK 21, Node.js LTS (`>= 22.12` cho `client-app`), Python 3.12, Android SDK (`adb`), `pandoc` (tùy chọn).

### Khởi chạy nhanh

```bash
cp .env.example .env
# Cấu hình 4 DB user, INITIAL_ADMIN_PASSWORD, JWT_SECRET (>=32 byte), CCCD keys, INTERNAL_SERVICE_TOKEN, GEMINI_API_KEY, AI_PROVIDER=mock, FCM & webhook VietQR
# Xác minh email: EMAIL_PROVIDER=log (dev/mock, đọc mã trong log container) hoặc smtp + MAIL_HOST/MAIL_PORT/MAIL_USERNAME/MAIL_PASSWORD/MAIL_FROM/MAIL_SMTP_AUTH/MAIL_SMTP_STARTTLS
docker compose --env-file .env up --build -d

# Kiểm chứng 4 DB/4 role tách quyền + pgvector (tự chờ Postgres healthy)
bash infra/scripts/verify-databases.sh

# Smoke test 5 dịch vụ qua Gateway (bypass, CORS, JWT, SSE)
bash infra/scripts/smoke-services.sh

# Xem log / reset volume local (xoá dữ liệu, init-schemas.sql chạy lại từ đầu)
docker compose ps
docker compose down -v
# Lưu ý: volume tạo bởi Postgres 16 không dùng được với pg17 — phải down -v khi nâng cấp từ pg16

# Frontend Mobile + Web Admin (Node.js >= 22.12)
cd client-app && npm install
cp .env.mobile.example .env.mobile   # APK gọi API HTTPS staging (VITE_API_BASE_URL=https://staging.homesos247.vn)
cp .env.admin.example .env.admin     # Web Admin cùng origin Nginx (để trống VITE_API_BASE_URL)
npm run dev:mobile                   # hoặc npm run dev:admin
npm run build:staging                # tách output: dist/mobile + dist/admin (không ghi đè nhau)
npm run lint && npm run test
npm run cap:sync                     # build:mobile + npx cap sync android
cd android && ./gradlew assembleDebug && adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> Mật khẩu 4 role nằm trong `.env` (`USER_DB_APP_PASSWORD`, `COMMERCE_DB_PASSWORD`, `PAYMENT_DB_PASSWORD`, `AI_DB_PASSWORD`) và được `infra/postgres/01-init-schemas.sh` truyền vào `psql` (không hard-code trong SQL). Khi đổi mật khẩu trên volume đã tồn tại, chạy lại:
> `docker compose exec -T postgres bash /docker-entrypoint-initdb.d/01-init-schemas.sh`

### Cấu hình Nginx Production (`/api/v1/ai/`, `/uploads/**`, `/internal-auth-media`)

```nginx
location ^~ /internal/ {
    return 403;
}

location /api/v1/ai/ {
    proxy_pass http://api_gateway;
    proxy_http_version 1.1;
    proxy_set_header Connection "";
    proxy_set_header X-Internal-Token "";
    proxy_set_header X-User-Id "";
    proxy_set_header X-User-Role "";
    proxy_buffering off;
    proxy_request_buffering off;
    proxy_cache off;
    proxy_read_timeout 300s;
    proxy_send_timeout 300s;
}

location = /internal-auth-media {
    internal;
    proxy_pass http://api-gateway:8080/api/v1/auth/verify-media;
    proxy_pass_request_body off;
    proxy_set_header Content-Length "";
    proxy_set_header X-Original-URI $request_uri;
    proxy_set_header Authorization $http_authorization;
}

location /uploads/ {
    auth_request /internal-auth-media;
    alias /var/app/uploads/;
}
```

### Cổng dịch vụ

| Thành phần | Port | Phạm vi |
|---|---|---|
| Nginx | `80`, `443` | Public duy nhất |
| Client Dev (Vite) | `5173` | Local dev |
| `api-gateway` | `8080` | Nội bộ Docker |
| `user-staff` / `commerce` / `payment` | `8081` / `8082` / `8083` | Nội bộ Docker (bắt buộc `X-Internal-Token`) |
| `ai-assistant-service` | `8090` | Nội bộ Docker |
| PostgreSQL 17 (`pgvector`) | `5432` | Nội bộ Docker |

### Phân bổ RAM trên VPS 4 GB (Tổng < 2,5 GB)

| Thành phần / Container | `mem_limit` | `memswap_limit` | Cấu hình tối ưu bộ nhớ |
|---|---|---|---|
| `homesos-postgres` (`pgvector:pg17` — 4 DB) | `384 MB` | `512 MB` | `shared_buffers=96MB`, `effective_cache_size=192MB`, `work_mem=4MB`, `max_connections=60` |
| `homesos-user-staff` (`user-staff-service`) | `576 MB` | `640 MB` | `-Xmx224m -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=48m -Xss256k -XX:+UseSerialGC` (ImageIO/AWT cần thêm Metaspace khi xử lý ảnh CCCD) + HikariCP `5` |
| `homesos-commerce` (`commerce-service`) | `448 MB` | `512 MB` | Cùng cờ JVM + HikariCP `5` |
| `homesos-payment` (`payment-service`) | `448 MB` | `512 MB` | Cùng cờ JVM + HikariCP `5` |
| `homesos-gateway` (`api-gateway`) | `256 MB` | `384 MB` | WebFlux non-blocking (`-Xmx96m -XX:MaxMetaspaceSize=80m -XX:ReservedCodeCacheSize=32m -XX:MaxDirectMemorySize=16m -Xss256k -XX:+UseSerialGC`) |
| `homesos-ai` (`ai-assistant-service`) | `320 MB` | `384 MB` | 1 Uvicorn worker (`--workers 1`), không ONNX |
| `homesos-nginx` (Reverse Proxy 80/443) | `64 MB` | `96 MB` | `nginx:1.27-alpine`, serve static `client-app/dist/admin` |
| **Tổng giới hạn toàn hệ thống (7 container)** | **2.496 MB (~2,44 GB)** | **—** | Đạt chuẩn `< 2,5 GB / 4 GB` (dư ~1,56 GB cho OS Linux, Docker Daemon & buffer) |

> Base compose hiện đã bật đủ 6 container (`postgres`, `user-staff`, `commerce`, `payment`, `gateway`, `ai`) = **2.432 MB**; bật thêm production overlay `homesos-nginx` = **2.496 MB**. Production overlay reset toàn bộ port nội bộ, chỉ Nginx mở `80/443`.

## 8. Quy ước phát triển

- API dùng tiền tố `/api/v1/`, JSON `camelCase`, phân trang `?page=1&size=20`, tiền tệ `BIGINT` (VND), lưu DB `TIMESTAMPTZ` (UTC), nghiệp vụ tính theo `Asia/Ho_Chi_Minh`.
- Git: `main`, `develop`, `feature/T-<stt>-<mô-tả>`; commit theo Conventional Commits.
- Client: dùng `react-markdown` (không dùng `dangerouslySetInnerHTML`), SSE qua `fetch()` + `getReader()`, `ProtectedRoute` chỉ điều hướng UI.

### Definition of Done

- [ ] Schema quản lý qua Flyway (`ddl-auto: validate`), migration `ADMIN` không chứa mật khẩu
- [ ] Đủ unit/concurrency test cho logic lõi (ca `00:00`, `shifts/covering`, khóa 1-1, trừ kho ACID, ví 2 túi, chống trùng `provider_tx_id`, `content_hash` AI)
- [ ] Kiểm tra RBAC 3 role, chặn gọi thẳng service thiếu `X-Internal-Token`, xóa EXIF phía server và `/uploads/**` trả 401/403 khi không có JWT
- [ ] CI xanh và đo RAM trên VPS 4 GB dưới ngưỡng 3,2 GB khi có tải
- [ ] Không commit `.env`, khóa mã hóa hay keystore APK

## 9. Kiểm thử

| Loại | Công nghệ | Mục tiêu kiểm chứng |
|---|---|---|
| Unit & Concurrency | JUnit 5, Mockito, Testcontainers | `TimeSlotUtils`, khóa 1-1 đồng thời, trừ kho ACID, đọc `.xlsx` streaming dưới `-Xmx224m`, ví 2 túi `CHECK >= 0`, chống trùng `provider_tx_id`, hoàn tiền khiếu nại |
| AI | `pytest` | `sync-catalog` theo `content_hash`, 768d L2-norm, Prompt Safety-First/60s, `verify-items`, fallback mock |
| Bảo mật & Tải | Bruno/Postman, k6, `nmap` | RBAC 3 role, IDOR, bypass Gateway thiếu `X-Internal-Token`, EXIF server re-encode, webhook giả chữ ký, `nmap` chỉ thấy `80/443`, đo RAM dưới tải |
| E2E Android thật | `.apk` (`adb`) + 4G/Wi-Fi | Chạy lần 1 ở Ngày 31 (staging) và lần cuối ở Ngày 37 (production) trên toàn mạch lõi |

```bash
cd backend && ./gradlew test
cd ai-assistant-service && pytest
cd client-app && npm run lint && npm run test && npm run build:staging && npx cap sync android
# Sau khi docker compose up -d:
bash infra/scripts/smoke-services.sh
```

- `common-lib`: JUnit 5 cho `TimeSlotUtils` (UTC+7 qua 00:00), `ImageSanitizer` (<=5 MB, <=4000x4000, EXIF/Orientation, Semaphore 2 luồng), `InternalTokenAuthFilter`, `GlobalExceptionHandler`, `TraceIdFilter`.
- `api-gateway`: JUnit 5 cho JWT/spoof header, chặn `/internal/**`, `TraceIdWebFilter`, CORS preflight, SSE header không đệm.
- `ai-assistant-service`: `pytest` cho token guard, SSE chat, `sync-catalog` skeleton, L2-normalize 768d, retry 429; spike `gemini-embedding-001`:
  `python scripts/spike_embedding.py` (live Gemini) hoặc `--mock` (offline, không gọi API).

## 10. Bảo mật và quyền riêng tư

- **Cơ sở pháp lý dữ liệu cá nhân:** Thiết kế tuân theo **Luật Bảo vệ dữ liệu cá nhân số 91/2025/QH15** (ban hành `26/06/2025`, hiệu lực `01/01/2026`) và **Nghị định 356/2025/NĐ-CP** (ban hành `31/12/2025`, thay Nghị định 13, hiệu lực `01/01/2026`). Màn hình Consent không chọn sẵn, lưu `policy_version`, `accepted_at`, `revoked_at` để kiểm chứng thời điểm và nội dung đồng ý (và `policy_version` phải nằm trong whitelist `CONSENT_ALLOWED_VERSIONS`); hỗ trợ yêu cầu xóa/ẩn danh dữ liệu cá nhân.
- **Xác minh email tài khoản (thay SMS OTP):** Khách hàng bắt buộc nhập email khi đăng ký; hệ thống phát mã 6 chữ số (lưu HMAC-SHA256 trong `email_verifications`, hiệu lực 10 phút, tối đa 5 lần nhập sai, cooldown gửi lại 60 giây) qua `POST /api/v1/auth/register` → `POST /api/v1/auth/verify-email` / `POST /api/v1/auth/resend-verification` và chặn đăng nhập (403) nếu chưa xác minh. Nhân viên/thợ do Admin cấp tài khoản sẽ tự khai email và bắt buộc xác minh trước khi `profileCompleted` (trang hồ sơ thợ không cho vào ca trực khi email chưa xác minh). Migration `V5__email_verification.sql` đánh dấu tài khoản cũ là đã xác minh để giữ tương thích. Dev/mock dùng `EMAIL_PROVIDER=log` (mã in trong log container `homesos-user-staff`); staging/production bắt buộc đặt `EMAIL_PROVIDER=smtp` cùng `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS` (không dùng `log` ở production vì log chứa mã xác minh).
- **Kiểm soát phiên & thiết bị (1 phiên hoạt động/tài khoản):** Mỗi lần đăng nhập tạo một `device_sessions` (`ACTIVE`) và tự động `REPLACED` phiên cũ trên thiết bị khác; gateway gọi kiểm tra phiên realtime nội bộ trước mỗi request nên có thể xem danh sách thiết bị và đăng xuất thiết bị từ xa (`GET /api/v1/auth/devices`, `POST /api/v1/auth/devices/{sessionId}/logout`). Client nhận `401 DEVICE_REPLACED`/`SESSION_REVOKED` sẽ tự xóa token và thông báo. Thao tác nhạy cảm (duyệt/từ chối CCCD, khóa/mở thợ, tạo tài khoản, ẩn danh) ghi vào `audit_logs` append-only.
- **Thời hạn lưu giữ dữ liệu:** Ảnh CCCD lưu tạm ở vùng riêng mã hóa ngoài `/uploads` và ngoài backup, xóa sau khi duyệt/từ chối (bắt buộc đủ 2 ảnh khi duyệt và có lý do khi từ chối) hoặc tối đa 7 ngày (chỉ giữ `cccd_encrypted` + `cccd_hmac`); tọa độ 1 lần (`arrived_lat`/`arrived_lng`) và ảnh Check-in Selfie (lưu Cloudinary `authenticated`, job tác vụ chỉ đánh dấu đã xóa khi xóa thành công) xóa sau **90 ngày** (hoặc sau khi đóng tranh chấp); ảnh hiện trường nghiệm thu lưu theo `max(90 ngày, warranty_expires_at)`.
- **Định vị ví nội bộ:** Ví 2 túi không hỗ trợ rút tiền ngân hàng; khi thương mại hóa cần chuyển sang mô hình số dư khép kín hoặc thanh toán trực tiếp từng đơn theo **Nghị định 52/2024/NĐ-CP** *(đối chiếu điều khoản chi tiết trên `vbpl.vn` trong Sprint 2)*.
- **Bảo vệ mạng, tệp và AI:** Production chỉ mở `80/443`; mọi request từ Gateway đều gắn `X-Internal-Token`; `ImageSanitizer` phía server giới hạn `<= 5 MB` và `<= 4000x4000 px`, decode/re-encode tuần tự để xóa EXIF và chống OOM; `/uploads/**` dự kiến đi qua `auth_request` (chưa bật trong `infra/nginx/nginx.conf`, đang ghi chú ở dòng 117–118); không gửi PII sang Google Gemini và thông báo chuyển dữ liệu ra nước ngoài trên giao diện Chat AI. Nginx đã có `limit_req` cho `login|register|verify-email|resend-verification` và security headers; chi tiết xem `docs/ke_hoach_nang_cap_security_config.md`.

## 11. Lộ trình

Kế hoạch **8 Sprint (40 ngày làm việc — 29 task: `21 MUST / 63đ [75,9%]`, `5 SHOULD / 15đ [18,1%]`, `2 COULD / 5đ [6,0%]`, `1 BONUS / 10đ`, tổng `83đ` thường + `10đ` Bonus = `93đ`)** tại `docs/Danh_sach_task.xlsx`. Ngày 1 = `14/12/2026`; nghỉ `01/01/2027` và Tết `04/02–10/02/2027`.

- **Quỹ đệm thật:** **6 ngày đệm trước Tết** (Ngày 10, 15, 20, 25, 30, 35 — mỗi Sprint S2–S7 chỉ xếp tối đa 4 ngày `MUST` và 1 task `SHOULD`/`COULD` độc lập ở ngày thứ 5) + **3 ngày đệm/demo sau Tết** (Ngày 38–40) = **9 ngày**.
- **Mốc kiểm tra hiện tại (`21/12/2026` — Ngày 6, đầu Sprint 2):** Cần hoàn tất đăng ký tài khoản webhook payOS/SePay trước `28/12` (Task 8). **Task 5 (Ngày 7–8) là mốc đo tốc độ thật (Velocity Gate):** nếu thực hiện mất 4 ngày thay vì 2 ngày thì cắt ngay toàn bộ `SHOULD`/`COULD` để bảo vệ đường chạy chính.

| Sprint | Thời gian | Phần `MUST` (Ngày 1–4) | Ngày thứ 5 (Đệm thật / `SHOULD`-`COULD`) |
|---|---|---|---|
| S1 | 14/12 – 18/12 | SRS v2.4, ADR, ERD 4 DB, Docker/Flyway/CI, Gateway (`X-Internal-Token` mọi route, `ImageSanitizer` giới hạn RAM) & khung AI (5d) | — |
| S2 | 21/12 – 25/12 | Staging VPS 4 GB + `internal-auth-media` + đo RAM; `user-staff-service` (**Velocity Gate**); khung React + UI Auth/Địa chỉ | N10 (`COULD`, 2đ): Lịch sử Consent, phiên & ca tháng |
| S3 | 28/12 – 04/01 | `payment-service` lõi (Ví 2 túi, webhook thật `provider_tx_id`, `unmatched` tối thiểu, doanh thu 2 dòng); Catalog, `.xlsx` streaming & Đơn mua trả trước | N15 (`SHOULD`, 3đ): `CASH` 3 bước (chỉ Đơn dịch vụ) |
| S4 | 05/01 – 11/01 | FCM, Điều phối `ASAP` (`service_zones`), `shifts/covering`, hết ca khi `BUSY`; Đơn dịch vụ lõi (`STAFF_AT_DOOR`, PIN, Báo giá, Ảnh Sau, Job ngoại lệ, Ví/Nợ) | N20 (`SHOULD`, 3đ): `SCHEDULED`, `ward_adjacency` & Offboarding cascade |
| S5 | 12/01 – 18/01 | Mobile Khách Store/Ví/Đơn mua; StaffLayout & Mobile Khách luồng `ASAP`; Hậu mãi, 1 bảng `audit_logs` gọn & API xóa dữ liệu | N25 (`SHOULD`, 3đ): In-App Chat nhẹ (`order_messages`, `tel:`) |
| S6 | 19/01 – 25/01 | `ai-assistant-service` (tri thức seed + `sync-catalog` theo lô `content_hash`, RAG Safety-First/60s, Vision, SSE); UI Chat AI & Hậu mãi; **Web Admin 3 màn hình lõi** | N30 (`SHOULD`, 3đ): Crawler + Admin AI, `WAITING_FOR_PARTS` & Claim Bảo hành |
| S7 | 26/01 – 01/02 | Seed Hà Nội & **E2E lần 1 (N31 — Freeze `MUST`)**; Backup 4 DB/RAM k6; Kiểm thử bảo mật & vá lỗi E2E | N35 (`COULD`, 3đ): Đặt hộ Bố Mẹ & Thợ Ruột *(cắt để làm ngày sửa lỗi riêng nếu cần)* |
| S8 | 02/02 – 15/02 | N36–N37 (`02–03/02`): Deploy Production cuối, APK release & E2E máy thật (sẵn sàng hạn chính **`10/02`**) | N38–N39 (`11–12/02`, `SHOULD`, 3đ): Vá lỗi nhỏ, báo cáo/Q&A; N40 (`15/02`, `BONUS`, 10đ): Demo 4G/Wi-Fi |

**Thứ tự cắt giảm:** cắt `COULD` (2 task / 5đ) trước, sau đó cắt từng task `SHOULD` (5 task / 15đ — tổng quỹ cắt giảm `20/83đ = 24,1%`). Không cắt bảo mật, phân quyền, xóa EXIF phía server, chống bypass Gateway, toàn vẹn kho/tiền và quyền xóa dữ liệu.

## 12. Rủi ro và câu hỏi còn mở

| Rủi ro | Mức | Hướng xử lý |
|---|---|---|
| Tốc độ làm 1 người chậm hơn ước tính | Cao | Đo tốc độ thật tại Task 5 (Ngày 7–8); nếu quá 3–4 ngày thì cắt toàn bộ `SHOULD`/`COULD`, chỉ giữ đường chạy chính `MUST` |
| Tràn heap `-Xmx224m` khi xử lý ảnh lớn hoặc file `.xlsx` | Cao | Client resize cạnh dài `<= 1600 px`; server giới hạn `<= 5 MB` / `<= 4000x4000 px`, xử lý tuần tự bằng Semaphore `<= 2` luồng; đọc `.xlsx` kiểu streaming `<= 2 MB` |
| Trễ đăng ký webhook ngân hàng thật (payOS/SePay) | Cao | Đăng ký ngay trong tuần 21–25/12 trước khi vào Task 8 (`28/12`); dự trù 50.000 đ quay vòng test giao dịch thật 5.000 đ |
| Khách tạo tài khoản mới để tránh nợ phí kiểm tra | Trung bình | Ràng buộc `phone_number` duy nhất ở DB; không dùng SMS OTP (out of scope MVP) mà thay bằng xác minh email bắt buộc khi đăng ký (migration `V5`, `EMAIL_PROVIDER=smtp` khi lên staging/production) |
| Công cụ import file task không nhận sheet thứ ba | Thấp | Thử import bản sao trước; nếu lỗi thì xóa sheet `Tổng quan` ở bản sao dùng để import |

## 13. Tài liệu

| Tài liệu | Đường dẫn |
|---|---|
| Đặc tả dự án (SRS v2.4 — SSOT) | `docs/Tai_lieu_dac_ta.md` |
| Danh sách 29 Task (8 Sprint Solo) | `docs/Danh_sach_task.xlsx` |
| Kế hoạch nâng cấp bảo mật & xác minh email | `docs/ke_hoach_nang_cap_security_config.md` |
| Báo cáo tiến độ Task 5 (Ngày 7–8) | `docs/bao_cao_tien_do_ngay7_8.md` |
| Rà soát, xử lý khoảng trống & báo cáo Task Ngày 9 (client-app) | `docs/bao_cao_ra_soat_ngay9_client_app.md` |
| Architecture Decision Records | `docs/adr/` |
| Hợp đồng dùng chung & Hạ tầng | `contracts/`, `infra/` |

## 14. Đóng góp

1. Tạo nhánh từ `develop`: `git checkout -b feature/T-<stt>-<mô-tả>`.
2. Commit theo Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`).
3. Chạy pass unit test, `pytest`, build `client-app` và kiểm tra CI xanh trước khi merge.

## 15. Đội ngũ

| Vai trò | Phạm vi | Thành viên |
|---|---|---|
| Solo Developer | Toàn bộ 5 mảng `[OP]`, `[BE]`, `[AI]`, `[FE]`, `[QA]` | Nguyễn Đức Hồng Quân |

## 16. Giấy phép

Dự án phục vụ mục đích học tập và đồ án tốt nghiệp.

---

*Phiên bản tài liệu: v2.4 · Ngày cập nhật: 27/12/2026*
