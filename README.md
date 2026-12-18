# HomeSOS 247

> Nền tảng lắp đặt, bảo dưỡng, sửa chữa đồ điện tử gia dụng 24/7, mua sắm linh kiện giao tận nhà và Trợ lý AI tư vấn, xây dựng theo kiến trúc **Microservices (5 dịch vụ / 4 DB)**.

![Status](https://img.shields.io/badge/status-MVP%20in%20progress-orange)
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
---

## 1. Giới thiệu

**HomeSOS 247** kết nối hộ gia đình với đội ngũ kỹ thuật viên cho 5 nhóm đồ điện tử gia dụng cốt lõi: Tivi (`TV`), Điều hòa (`AIR_CONDITIONER`), Máy giặt (`WASHING_MACHINE`), Tủ lạnh (`FRIDGE`) và Cửa cuốn (`ROLLING_DOOR`). Hệ thống tích hợp kho linh kiện 2 lớp, ví 2 túi tách nguồn tiền thật/demo, quy trình nghiệm thu bằng mã PIN 4 số kèm ảnh Trước/Sau và Trợ lý AI ưu tiên an toàn điện (`Safety-First`) cùng hướng dẫn tự kiểm tra miễn phí 60 giây trước khi gọi thợ.

Hành trình tổng thể của khách hàng:

```text
Hỏi AI (An toàn & Tự kiểm tra 60s) → Đặt thợ 24/7 / Mua linh kiện → Xác minh PIN & Duyệt báo giá → Ảnh nghiệm thu & Thanh toán → Đánh giá & Bảo hành
```

### Vai trò người dùng

| Vai trò | Cách đăng nhập & xác thực |
|---|---|
| Khách hàng (`CUSTOMER`) | Tự đăng ký trên ứng dụng Android APK / PWA; đăng nhập JWT Access ngắn hạn + Refresh Token xoay vòng lưu băm; ví 2 túi khởi tạo lười (`0 đ`) |
| Kỹ thuật viên (`STAFF`) | Tài khoản do Quản trị viên cấp; bắt buộc đồng ý màn hình Consent riêng (CCCD, ảnh Selfie, tọa độ 1 lần khi bấm Đã tới cửa lưu 90 ngày, ảnh hiện trường lưu theo `max(90 ngày, warranty_expires_at)`) và được duyệt CCCD trước khi mở ca |
| Quản trị viên (`ADMIN`) | Tài khoản `ADMIN` đầu tiên tạo bằng Flyway không chứa mật khẩu, nạp từ biến môi trường `INITIAL_ADMIN_PASSWORD` khi boot lần đầu và bắt buộc đổi mật khẩu ở lần đăng nhập đầu tiên |

## 2. Tính năng chính

Hệ thống gồm 5 miền nghiệp vụ cốt lõi:

| # | Module                               | Nội dung chính |
|---|--------------------------------------|---|
| 1 | Tài khoản, Pháp lý & 5 Ca 24/7       | JWT Access/Refresh xoay vòng, Consent `policy_version`, CCCD mã hóa + HMAC (ảnh tạm tự xóa), Offboarding thợ nghỉ việc, địa bàn Hà Nội 2 cấp, 5 ca trực 24/7 & Check-in Selfie (1 lần/chuỗi ca liền) |
| 2 | Catalog, Kho 2 lớp & Bán hàng        | Thiết bị biến thể, dịch vụ, kho 2 lớp ACID (`physical`/`reserved`/`available`), Import `.xlsx` Dry-run (upsert SKU), đơn mua giao tận nhà trả trước (`WALLET`/`VIETQR`, không COD) |
| 3 | Điều phối 24/7, Hiện trường & Hậu mãi | Điều phối `ASAP` (`order_offers` 90s, khóa 1–1, nhả đơn, xử lý hết ca khi `BUSY`), Đã tới cửa (`STAFF_AT_DOOR` + tọa độ 1 lần), PIN 4 số, báo giá miễn phí kiểm tra khi sửa, ảnh Sau trước thanh toán, đánh giá/khiếu nại/bảo hành; mở rộng `SHOULD`/`COULD`: `SCHEDULED`, In-App Chat, `WAITING_FOR_PARTS`, Claim bảo hành, Đặt hộ Bố Mẹ, Thợ Ruột |
| 4 | Thanh toán & Doanh thu               | Ví 2 túi (`real_balance`/`demo_balance`), `payment_allocations`, VietQR 14p + webhook thật, `LATE_PAYMENT_REFUND`, **Doanh thu thực thu ghi nhận khi sử dụng**; mở rộng `SHOULD`: `CASH` 3 bước (chỉ cho Đơn dịch vụ) & `unmatched_bank_transfers` |
| 5 | Trợ lý AI Tư vấn                     | Sync catalog bất đồng bộ theo lô (`content_hash`), Crawler chống prompt injection, `pgvector` `768d`, RAG + Vision + SSE `/api/v1/ai/chat`, Prompt **Safety-First + Tự kiểm tra miễn phí 60 giây**, xác thực giá/tồn thật qua `commerce-service` |

### Bốn luồng nghiệp vụ

1. **Tư vấn AI (`Safety-First` & Tự kiểm tra 60s)**: khách nhập triệu chứng hoặc gửi ảnh lỗi; AI ưu tiên cảnh báo ngắt cầu dao nếu có nguy cơ cháy/rò điện, hướng dẫn tự kiểm tra nhanh miễn phí trước khi chẩn đoán và gắn thẻ `action_card` có giá/tồn đã xác thực thật từ `commerce-service`.
2. **Đặt lịch sửa chữa 24/7 (`ASAP` cốt lõi, `SCHEDULED` mở rộng)**: khách xác nhận mức phí kiểm tra công khai ngay lúc đặt (bỏ bước duyệt `BASIC_QUOTE_PENDING`), hệ thống chào đơn tuần tự 90s qua FCM; thợ nhận đơn đi tới cửa (`STAFF_AT_DOOR`), nhập PIN 4 số mở `ARRIVED_SURVEY`, lập phiếu chi tiết (miễn phí kiểm tra nếu khách đồng ý sửa, giữ kho linh kiện ACID), thi công, chụp **Ảnh Sau (+ linh kiện cũ/mới)** trước `PAYMENT_PENDING`, thanh toán rồi đóng đơn `COMPLETED`.
3. **Mua thiết bị/linh kiện giao tận nhà (trả trước)**: giỏ DB giữ `reserved_stock` 15 phút (`payment_code` VietQR hạn 14 phút), chỉ thanh toán trả trước `WALLET`/`VIETQR` (không COD), theo dõi `SHIPPING -> DELIVERED -> COMPLETED` (hoặc kết thúc độc lập `DELIVERY_FAILED` / `REFUNDED` sau khiếu nại).
4. **Thanh toán & Đối soát**: ví 2 túi trừ `demo_balance` trước rồi `real_balance`, lưu `payment_allocations` để hoàn đúng túi nguồn; thanh toán trễ hoàn `real_balance` (`LATE_PAYMENT_REFUND`); `CASH` (`SHOULD`) chỉ áp dụng cho Đơn dịch vụ và hoàn tiền khiếu nại vào `real_balance`.

### Quy tắc tài chính & nghiệp vụ cốt lõi

- Mọi giá trị tiền tệ dùng số nguyên `BIGINT` (VND); lưu DB bằng `TIMESTAMPTZ` (UTC), mọi mốc ngày/ca/tháng tính theo `Asia/Ho_Chi_Minh` (UTC+7).
- **Chính sách phí kiểm tra công bằng**: miễn phí kiểm tra nếu khách đồng ý sửa theo phiếu chi tiết; chỉ thu phí kiểm tra (hoặc ghi nợ `customer_debts` chặn đơn mới) khi khách từ chối sửa hoặc hết hạn 30 phút không phản hồi (có 1 lần nhắc chủ động ở phút thứ 20).
- **Doanh thu thực thu ghi nhận khi sử dụng (Real-Money Recognized Revenue)**: tiền nạp ví là số dư trả trước (không tính là doanh thu); chỉ ghi nhận doanh thu khi khách chi trả đơn bằng `real_balance`, thanh toán trực tiếp qua VietQR hoặc Admin đối soát xong `CASH`, trừ đi các khoản hoàn tiền nguồn `REAL_PAYMENT` phát sinh trong kỳ (loại trừ `TOPUP_VIETQR`, `ADMIN_CREDIT`, `LATE_PAYMENT_REFUND`).

## 3. Phạm vi MVP

Thực hiện trong **8 Sprint (40 ngày làm việc — 29 task)** trên **1 VPS 4 GB RAM**, phạm vi được phân tầng rạch ròi để đảm bảo mạch demo lõi luôn chạy mượt:

| Hạng mục | Cách xử lý trong MVP (v2.3.1) |
|---|---|
| Nhận diện khuôn mặt / Liveness | **Bỏ hoàn toàn** (giải phóng ~1 GB RAM ONNX và 10–14 ngày debug WebView); thay bằng **Check-in Selfie 1 lần/chuỗi ca liền kề** |
| Theo dõi GPS liên tục | **Không theo dõi GPS liên tục**; chỉ lấy **tọa độ 1 lần duy nhất** tại thời điểm thợ bấm "Đã tới cửa" (`STAFF_AT_DOOR`) kèm dấu thời gian server để làm bằng chứng đối soát tranh chấp no-show (có nêu trong Consent và tự xóa sau 90 ngày) |
| Thanh toán tiền mặt (`CASH`) | **Chỉ áp dụng cho Đơn dịch vụ** (xếp tầng `SHOULD`); Đơn mua giao tận nhà chỉ dùng `WALLET`/`VIETQR` trả trước (không COD) |
| Mở rộng cắt được để làm đệm thật (`SHOULD`/`COULD`) | Tách thành 7 task độc lập đặt vào ngày thứ 5 của S2–S7 & đệm S8: `CASH` 3 bước, `SCHEDULED`, In-App Chat nhẹ, `WAITING_FOR_PARTS` & Claim bảo hành, Đặt hộ Bố Mẹ & Chọn Thợ Ruột, tiện ích lịch sử Consent/ca |
| Phase 2 (ngoài phạm vi 8 Sprint) | Đơn vị vận chuyển ngoài (`shipping-service`), tổng đài ẩn số VoIP, rút tiền từ ví ra ngân hàng thật, Phụ phí ca đêm động, Sổ Y Bạ Thiết Bị gia đình, phát hành Play Store công khai |

## 4. Kiến trúc

Polyglot Microservices: **1 API Gateway** (Java 21 WebFlux), **3 Java Business Services**, **1 Python AI Service** (FastAPI siêu nhẹ, không ONNX) và **1 Client App** (React + Capacitor), chạy trên 1 cụm PostgreSQL 17 (`pgvector`) chia **4 database / 4 user tách quyền** (cô lập logic).

```mermaid
flowchart LR
    APP["Android APK / PWA<br/>React + Capacitor + FCM"] -->|"HTTPS /api/v1/**"| NGX["Nginx Reverse Proxy (:80/:443)"]
    ADM["Web Admin (PC)"] -->|"HTTPS / & /api/v1/**"| NGX
    NGX -->|"/api/v1/** (SSE /api/v1/ai/: proxy_buffering off)"| GW["api-gateway (WebFlux, nội bộ :8080)"]
    NGX -->|"/uploads/** (auth_request / X-Accel-Redirect)"| VOL[("Private Media Volume (Server EXIF stripped)")]

    GW -->|"X-Internal-Token + X-User-*"| USR["user-staff-service (:8081)"]
    GW -->|"X-Internal-Token + X-User-*"| COM["commerce-service (:8082)"]
    GW -->|"X-Internal-Token + X-User-*"| PAY["payment-service (:8083)"]
    GW -->|"X-Internal-Token (/api/v1/ai/**)"| AI["ai-assistant-service (:8090)"]

    USR <-.->|"REST + X-Internal-Token (hồ sơ, shifts/covering, offboarding)"| COM
    COM <-.->|"REST + X-Internal-Token + Idempotency-Key"| PAY
    COM -.->|"REST bất đồng bộ theo lô (sync-catalog)"| AI
    AI -.->|"REST (verify-items)"| COM

    USR --- DB1[("user_db")]
    COM --- DB2[("commerce_db")]
    PAY --- DB3[("payment_db")]
    AI --- DB4[("ai_db + pgvector")]
```

Mọi request từ client đều đi qua Nginx và `api-gateway`. Gateway kiểm tra JWT, tẩy header `X-User-*` giả, ghi đè từ token và **gắn `X-Internal-Token` cho mọi request chuyển tiếp** (các service từ chối request thiếu token hợp lệ để chặn bypass Gateway). **Frontend không được coi là lớp bảo vệ.**

### Danh sách service

| Service | Port nội bộ | Database | Trách nhiệm | Module nội bộ (package) |
|---|---|---|---|---|
| `api-gateway` | `8080` | — | Định tuyến WebFlux, verify JWT, tẩy `X-User-*`, gắn `X-Internal-Token` mọi route, chặn `/internal/**`, CORS, rate limit AI, proxy SSE | `security`, `routing`, `filter` |
| `user-staff-service` | `8081` | `user_db` | Auth JWT/Refresh, Consent (`policy_version`, tọa độ 1 lần, 90 ngày), CCCD mã hóa + HMAC, Offboarding, địa bàn Hà Nội 2 cấp, 5 ca 24/7, Check-in Selfie, `shifts/covering`, `user_audit_logs` | `auth`, `consent`, `address`, `staff`, `shift`, `audit` |
| `commerce-service` | `8082` | `commerce_db` | Catalog, Kho 2 lớp ACID (mua + linh kiện dịch vụ), Import `.xlsx`, Đơn mua trả trước, Điều phối `ASAP` (mở rộng `SCHEDULED`), Đơn dịch vụ (`STAFF_AT_DOOR`, PIN, báo giá, job ngoại lệ, nợ phí), Hậu mãi, FCM, `commerce_audit_logs` | `catalog`, `inventory`, `store`, `dispatch`, `order`, `quote`, `postservice`, `notification` |
| `payment-service` | `8083` | `payment_db` | Nguồn sự thật dòng tiền: Ví 2 túi, `payment_allocations`, VietQR 14p + webhook thật, `LATE_PAYMENT_REFUND`, Doanh thu ghi nhận khi sử dụng, `payment_audit_logs` (mở rộng `SHOULD`: `CASH` 3 bước & `unmatched_bank_transfers`) | `wallet`, `vietqr`, `reconciliation`, `revenue`, `audit` |
| `ai-assistant-service` | `8090` | `ai_db` | Python FastAPI siêu nhẹ (~160 MB, không ONNX): `sync-catalog` theo lô (`content_hash`), Crawler chống prompt injection, `ai_knowledge` (`vector(768)`), RAG Safety-First/60s + Vision + SSE | `crawler`, `sync`, `rag`, `chat`, `guardrail` |

### Quy tắc giao tiếp giữa các service

- **REST nội bộ bảo vệ bằng `X-Internal-Token`**: mọi request từ Gateway và mọi lời gọi giữa các service đều bắt buộc có `X-Internal-Token`; Nginx và Gateway chặn tuyệt đối `/internal/**` từ ngoài Internet.
- **`user-staff-service` ↔ `commerce-service`**: đẩy bản chiếu hồ sơ thợ (`staff_dispatch_profiles` — mẫu *Local Projection*) sang `commerce_db` để khóa nguyên tử `1 thợ - 1 đơn`; `commerce-service` gọi `GET /internal/shifts/covering?start=&end=` cho cả `ASAP` (xử lý hết ca khi `BUSY`) lẫn `SCHEDULED` (`SHOULD`); Offboarding làm stub ở S2 và nối thật hủy `order_offers` ở S4.
- **`commerce-service` ↔ `payment-service`**: mọi lệnh thanh toán, trả nợ và hoàn tiền đều gắn `Idempotency-Key` (lưu `idempotency_keys`) và `SELECT ... FOR UPDATE`; không dùng Kafka/Saga để giữ độ phức tạp phù hợp 1 người làm.
- **`commerce-service` ↔ `ai-assistant-service`**: đồng bộ danh mục bằng `POST /internal/ai/sync-catalog` chạy **bất đồng bộ theo lô** kèm `SHA-256 content_hash` (chỉ embed lại dòng thay đổi để tiết kiệm hạn mức Gemini); khi khách chat, AI gọi `POST /internal/catalog/verify-items` để lọc `available_stock > 0` và xác thực giá thật trước khi phát `action_card`.

### Quyết định kiến trúc chính (ghi nhận trong `docs/adr/`)

| Mã | Quyết định & Lý do đánh đổi |
|---|---|
| D01 | Polyglot Microservices 5 dịch vụ / 4 DB: tách riêng `payment-service` (cô lập tài chính tuyệt đối) và `ai-assistant-service` (Python); gộp Catalog + Order vào `commerce-service` dạng *coarse-grained domain service* để giữ trừ kho linh kiện sửa chữa ở mức ACID cục bộ |
| D02 | Java 21 + Spring Boot 4.1.x + Spring Cloud 2025.1.x (Gateway WebFlux reactive); giữ nhánh 4.1.x ổn định cho khung 8 tuần |
| D03 | **Logical Database-per-Service**: 4 DB và 4 user tách quyền trên 1 instance PostgreSQL 17 (`pgvector`) quản lý bằng Flyway (`ddl-auto: validate`). *Ghi nhận thẳng hạn chế:* chỉ cô lập logic về schema và quyền, **không cô lập hạ tầng/I/O hay SPOF** — đánh đổi chủ đích để chạy vừa VPS 4 GB RAM |
| D04 | **Local Projection** (`staff_dispatch_profiles` trong `commerce_db`): chấp nhận trùng lặp có kiểm soát dữ liệu hồ sơ thợ để đảm bảo khóa giao dịch `1 thợ - 1 đơn` nguyên tử mà không phụ thuộc cuộc gọi mạng đồng bộ trong lúc ghép đơn |
| D05 | Bảo vệ chống bypass Gateway: mọi request từ `api-gateway` xuống service đều gắn `X-Internal-Token`, service từ chối mọi request thiếu token hợp lệ |
| D06 | Xóa EXIF phía server: `ImageSanitizer` trong `common-lib` bắt buộc **decode & re-encode** ảnh ở backend (không tin client); xóa EXIF Canvas phía client chỉ để giảm dung lượng upload |
| D07 | Bỏ nhận diện khuôn mặt InsightFace/ONNX (giảm ~1 GB RAM), thay bằng Check-in Selfie 1 lần/chuỗi ca liền kề và lấy tọa độ 1 lần khi bấm Đã tới cửa (`STAFF_AT_DOOR`) |
| D08 | Đồng bộ tri thức AI bất đồng bộ theo lô kết hợp `content_hash` (SHA-256) và `gemini-embedding-001` (`768d` + L2-normalize) để không vượt hạn mức miễn phí |
| D09 | Ví 2 túi (`CHECK >= 0`) + `payment_allocations` + Doanh thu thực thu ghi nhận khi sử dụng; `CASH` (`SHOULD`) chỉ áp dụng cho Đơn dịch vụ |
| D10 | Ngân sách RAM VPS 4 GB (~2,34 GB dự kiến: 4 JVM với `-Xmx224m -XX:MaxMetaspaceSize=112m -XX:+UseSerialGC` + FastAPI ~160 MB + Postgres ~380 MB + Nginx + OS), bắt buộc đo thực tế (`docker stats`) từ Sprint 2 |

## 5. Tech stack

| Lớp | Công nghệ |
|---|---|
| **Backend Java** | Java 21, Gradle Multi-Project, Spring Boot 4.1.x, Spring Cloud 2025.1.x (Gateway WebFlux), Spring Web, Spring Security, Spring Data JPA, Flyway, RestClient, Apache POI, JJWT, BCrypt |
| **AI service** | Python 3.12, FastAPI, Uvicorn (`--workers 1`), Pydantic v2, `google-genai`, `httpx`, BeautifulSoup4, SQLAlchemy 2, `psycopg`, `pgvector` *(không ONNX)* |
| **Dữ liệu** | PostgreSQL 17 (`pgvector/pg17` — 4 DB & 4 user tách quyền, `TIMESTAMPTZ`, `BIGINT` VND, `vector(768)`) |
| **Frontend & Mobile** | React 19, Vite, Tailwind CSS, shadcn/ui, Capacitor Android (`.apk`, `@capacitor/push-notifications`), Axios, `react-markdown`, Recharts |
| **Hạ tầng & Kiểm thử** | Docker Compose (`mem_limit`, Swap 4 GB), Nginx Reverse Proxy (private `/uploads`, SSE), Let's Encrypt SSL, GitHub Actions, `pg_dump`/`pg_restore`, JUnit 5, Mockito, Testcontainers, `pytest`, k6, Bruno/Postman, `adb` |

## 6. Cấu trúc repository

```text
HomeSOS247/
├── contracts/                  # Hợp đồng chung (enums, wards Hà Nội 2 cấp, zones, error-codes, format SSE)
├── backend/                    # Gradle Multi-Project (Java 21, Spring Boot 4.1.x, Spring Cloud 2025.1.x)
│   ├── common-lib/             # ApiResponse, ErrorCode, TimeSlotUtils, ImageSanitizer (server re-encode), X-Internal-Token
│   ├── api-gateway/            # WebFlux reactive (:8080 nội bộ)
│   ├── user-staff-service/     # :8081 -> user_db
│   ├── commerce-service/       # :8082 -> commerce_db
│   └── payment-service/        # :8083 -> payment_db
├── ai-assistant-service/       # :8090 nội bộ -> ai_db (Python FastAPI, không ONNX)
├── client-app/                 # React + Vite + shadcn/ui + Capacitor Android (Customer / Staff / Admin)
├── infra/                      # init-schemas.sql (4 DB), backup.sh, deploy.sh, nginx/default.conf
├── .github/workflows/          # CI: JUnit 5, pytest, build client-app
├── docs/                       # Tai_lieu_dac_ta.md (SSOT v2.3.1), Danh_sach_task.xlsx (29 task), adr/, mau_bang_gia.xlsx
├── docker-compose.yml
├── .env.example
└── README.md
```

## 7. Bắt đầu nhanh

### Yêu cầu

- Git, Docker và Docker Compose
- JDK 21 và Gradle Wrapper (`gradlew`)
- Node.js (LTS), Python 3.12, Android SDK (`adb`), `pandoc` (tùy chọn xuất `.docx`)

### Cài đặt và chạy nhanh

#### 1. Cấu hình `.env` và khởi động cụm Docker Compose (4 DB + 5 dịch vụ)

```bash
cp .env.example .env
# Điền mật khẩu 4 DB user, INITIAL_ADMIN_PASSWORD, JWT_SECRET (>=32 byte), CCCD_ENCRYPTION_KEY, CCCD_HMAC_KEY, INTERNAL_SERVICE_TOKEN, GEMINI_API_KEY, AI_PROVIDER=mock, cấu hình FCM & webhook VietQR
docker compose --env-file .env up --build -d
```

#### 2. Khởi chạy Frontend & đóng gói Android APK

```bash
cd client-app && npm install
npm run dev                         # Mở Web Admin / PWA dev tại http://localhost:5173

# Build APK trỏ về VPS HTTPS staging/production (không dùng Cloudflare Quick Tunnel cho SSE)
npm run build && npx cap sync android
cd android && ./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

#### 3. Cấu hình Nginx Production (chỉ mở `80/443`, chặn `/internal/`, `/uploads` private, SSE không đệm)

```nginx
location ^~ /internal/ { return 403; }

location /api/v1/ai/ {
    proxy_pass http://api-gateway:8080;
    proxy_buffering off;
    proxy_cache off;
    proxy_read_timeout 300s;
}

location /uploads/ {
    auth_request /internal-auth-media;
    alias /var/app/uploads/;
}
```

### Cổng dịch vụ

| Thành phần | Port | Ghi chú |
|---|---|---|
| Nginx (Production Entrypoint) | `80`, `443` | Cổng duy nhất publish ra ngoài Internet |
| Client Dev (Vite) | `5173` | Proxy `/api/v1` về Gateway khi dev |
| `api-gateway` (WebFlux) | `8080` | Mạng nội bộ Docker |
| `user-staff` / `commerce` / `payment` | `8081` / `8082` / `8083` | Mạng nội bộ Docker, bắt buộc `X-Internal-Token` |
| `ai-assistant-service` | `8090` | Mạng nội bộ Docker |
| PostgreSQL 17 (`pgvector`) | `5432` | Mạng nội bộ Docker (4 DB & 4 user tách quyền) |

## 8. Quy ước phát triển

| Hạng mục | Quy ước |
|---|---|
| API | Prefix `/api/v1/`, danh từ số nhiều, JSON `camelCase`, chuẩn `{ success, message, errorCode, data, timestamp }` |
| Phân trang | `?page=1&size=20` trả về `{ items, total, page, size }` |
| Tiền tệ & Thời gian | Tiền tệ `BIGINT` VND; lưu DB `TIMESTAMPTZ` (UTC), nghiệp vụ ngày/ca/tháng theo `Asia/Ho_Chi_Minh` |
| 3 Vai trò | `CUSTOMER`, `STAFF`, `ADMIN` |
| Nhánh Git & Commit | `main`, `develop`, `feature/T-<stt>-<mô-tả>`; Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`) |
| Giao diện Client | Render Markdown bằng `react-markdown` (cấm `dangerouslySetInnerHTML`), SSE dùng `fetch()` + `getReader()`, `ProtectedRoute` chỉ điều hướng UI |

### Definition of Done

- [ ] Schema quản lý bằng Flyway (`ddl-auto: validate`), migration `ADMIN` không chứa mật khẩu
- [ ] Có unit/concurrency test cho logic lõi (ca `00:00`, `shifts/covering`, khóa 1–1, hết ca khi `BUSY`, miễn phí kiểm tra khi sửa, trừ kho ACID, ví 2 túi `CHECK >= 0`, doanh thu ghi nhận khi sử dụng, `content_hash` AI)
- [ ] Đã kiểm tra RBAC 3 role, chặn bypass Gateway thiếu `X-Internal-Token`, xóa EXIF phía server và `/uploads/**` private
- [ ] CI xanh và chạy ổn định trong ngân sách RAM VPS 4 GB (`docker stats`)
- [ ] Không commit `.env`, API key, khóa CCCD hay keystore ký APK

## 9. Kiểm thử

| Loại | Công nghệ | Phạm vi trọng tâm |
|---|---|---|
| Unit & Concurrency (Java) | JUnit 5, Mockito, Testcontainers | `TimeSlotUtils`, `shifts/covering`, khóa 1–1 đồng thời, nhả đơn, hết ca khi `BUSY`, nhắc phút 20 + `CANCELLED_QUOTE_EXPIRED`, trừ kho ACID, ví 2 túi & `payment_allocations`, `DELIVERY_FAILED`/`REFUNDED`, doanh thu ghi nhận khi sử dụng |
| AI (Python) | `pytest` | `sync-catalog` theo lô `content_hash`, Crawler chống prompt injection, `768d` L2-norm, Prompt Safety-First/60s, `verify-items`, fallback `AI_PROVIDER=mock` |
| Bảo mật & Hạ tầng | Bruno/Postman, k6, `nmap` | RBAC 3 role, IDOR, tẩy `X-User-*`, chặn gọi thẳng service thiếu `X-Internal-Token`, chặn `/internal/**`, `/uploads` private, EXIF server re-encode, webhook giả chữ ký, `nmap` chỉ thấy `80/443`, đo RAM dưới tải |
| E2E trên Android thật | `.apk` (`adb`) + 4G/Wi-Fi | E2E lần 1 ở Ngày 31 (staging) và E2E nghiệm thu cuối ở Ngày 37 (production) chạy trọn mạch lõi AI → `ASAP` → Đã tới cửa/PIN → Báo giá → Ảnh Sau → Ví/VietQR → Đánh giá → Admin |

```bash
cd backend && ./gradlew test
cd ai-assistant-service && pytest
cd client-app && npm run build && npx cap sync android
```

## 10. Bảo mật và quyền riêng tư

> *Lưu ý pháp lý: Các số hiệu nghị định cụ thể được đánh dấu `[Đối chiếu số hiệu văn bản trên vbpl.vn trước khi nộp báo cáo]` và bắt buộc hoàn tất đối chiếu, xóa sạch marker ở **Task 24 (`MUST`, Sprint 7 — Ngày 33–34, trước Tết và trước hạn chính `10/02`)** để bảo đảm không bị bỏ sót nếu cắt `SHOULD`.*

- **Đồng ý thu thập dữ liệu (`user_consents`) & chính sách lưu giữ phân tầng**: màn hình consent riêng không tick sẵn lưu `policy_version`, `accepted_at`, `revoked_at`, nêu rõ phạm vi thu thập và thời hạn riêng biệt: **tọa độ 1 lần (`arrived_lat`/`arrived_lng`) và ảnh Check-in Selfie** tự động xóa/ẩn danh sau **90 ngày** (hoặc sau khi đóng tranh chấp); **ảnh hiện trường nghiệm thu (Trước/Sau & linh kiện cũ/mới)** lưu theo **`max(90 ngày, warranty_expires_at)`** để đảm bảo bằng chứng cho bảo hành dài hơn 90 ngày `[Đối chiếu số hiệu văn bản trên vbpl.vn trước khi nộp báo cáo]`.
- **Bảo vệ CCCD & Offboarding thợ nghỉ việc**: số CCCD lưu `cccd_encrypted` + `cccd_hmac` (`UNIQUE`), mặc định che ký tự; ảnh CCCD lưu vùng tạm mã hóa ngoài `/uploads` và ngoài backup, tự xóa sau duyệt/từ chối hoặc tối đa 7 ngày; mọi thao tác ghi `user_audit_logs`. Khi thợ nghỉ việc (`TERMINATED`), chặn nếu đang có đơn `ON_THE_WAY`/`ARRIVED_SURVEY`/`DETAIL_QUOTE_PENDING`/`IN_PROGRESS`/`PAYMENT_PENDING`; tự động xóa ảnh Selfie, thu hồi toàn bộ Refresh Token, hủy `order_offers` `PENDING` và đẩy lại đơn `STAFF_ASSIGNED`/`SCHEDULED` về `SEARCHING_STAFF`.
- **Chống bypass Gateway & bảo vệ tệp ảnh**: Production chỉ mở `80/443`; `api-gateway` gắn `X-Internal-Token` cho mọi request chuyển tiếp; `ImageSanitizer` phía server bắt buộc **decode & re-encode** ảnh (xóa sạch EXIF/payload ẩn), chỉ nhận `JPG`/`PNG`/`WEBP` đổi tên `UUID`; `/uploads/**` phục vụ qua `auth_request`/`X-Accel-Redirect`.
- **Toàn vẹn tài chính, AI & Audit Log bất biến**: `CHECK (real_balance >= 0)`, `CHECK (demo_balance >= 0)`, `SELECT ... FOR UPDATE`, `Idempotency-Key`, `payment_allocations`; không gửi PII sang Google Gemini, thông báo chuyển dữ liệu ra nước ngoài trên màn hình Chat AI, cách ly dữ liệu Crawler chống prompt injection; `*_audit_logs` append-only ghi cùng transaction tại mỗi service.

## 11. Lộ trình

Kế hoạch **8 Sprint (40 ngày làm việc — 29 task: `21 MUST / 63đ [75,9%]`, `5 SHOULD / 15đ [18,1%]`, `2 COULD / 5đ [6,0%]`, `1 BONUS / 10đ`, tổng `83đ` thường + `10đ` Bonus = `93đ`)** — chi tiết tại [docs/Danh_sach_task.xlsx](docs/Danh_sach_task.xlsx). Ngày 1 = `14/12/2026`; nghỉ `01/01/2027` và Tết Nguyên đán `04/02–10/02/2027`.

**Nguyên tắc đệm thật:** Mỗi Sprint từ S2 đến S7 chỉ xếp **tối đa 4 ngày làm việc cho phần `MUST`**, chừa trọn **ngày thứ 5 (Ngày 10, 15, 20, 25, 30, 35)** đặt đúng **1 task `SHOULD`/`COULD` độc lập** (không chồng chéo ngày). Nếu phần `MUST` trễ, cắt task của ngày thứ 5 để lấy **1 ngày đệm thật** hấp thụ trượt tiến độ.

| Sprint | Thời gian | Phần `MUST` (Ngày 1–4) | Ngày thứ 5 (Đệm thật / `SHOULD`-`COULD`) |
|---|---|---|---|
| **S1** | `14/12` – `18/12` | SRS v2.3.1, ADR, ERD 4 DB, Docker/Flyway/CI, Gradle/common-lib (`EXIF` server, `X-Internal-Token` mọi route), Gateway WebFlux & khung AI + spike `768d` (5d) | — |
| **S2** | `21/12` – `25/12` | Staging VPS 4 GB + đo RAM, `user-staff-service` (Auth/Consent 90 ngày/CCCD/Hà Nội/5 ca Selfie/Offboarding stub), khung React & UI Auth/Địa chỉ | **N10 (`COULD`, 2đ):** Lịch sử Consent, quản lý phiên & bảng tổng hợp ca tháng |
| **S3** | `28/12` – `04/01` | `payment-service` lõi (Ví 2 túi, VietQR thật, Doanh thu ghi nhận khi sử dụng), `commerce-service` Catalog/Kho ACID/Import `.xlsx`/Đơn mua trả trước | **N15 (`SHOULD`, 3đ):** `CASH` 3 bước (chỉ Đơn dịch vụ, hoàn `real_balance`) & `unmatched_bank_transfers` |
| **S4** | `05/01` – `11/01` | FCM, Điều phối `ASAP` + `shifts/covering` + nhả đơn + hết ca khi `BUSY` + nối Offboarding; Đơn dịch vụ lõi (`STAFF_AT_DOOR`, PIN, Báo giá, Job ngoại lệ, Ảnh Sau, Ví/VietQR & nợ phí) | **N20 (`SHOULD`, 3đ):** Điều phối `SCHEDULED` (đệm `30p/45p`, hủy đơn tương lai khi offboarding + UI chọn giờ) |
| **S5** | `12/01` – `18/01` | Mobile Khách Store/Ví/Đơn mua, StaffLayout & Mobile Khách luồng `ASAP`, Hậu mãi lõi + `*_audit_logs` + API quyền riêng tư (xóa 90 ngày) | **N25 (`SHOULD`, 3đ):** In-App Chat nhẹ (`order_messages` + Quick Replies + `tel:` + khung chat) |
| **S6** | `19/01` – `25/01` | `ai-assistant-service` trọn bộ (`sync-catalog` theo lô `content_hash`, Crawler, RAG Safety-First/60s, Vision, SSE), Mobile Chat AI & Hậu mãi, Web Admin tối giản (5 màn hình lõi) | **N30 (`SHOULD`, 3đ):** `WAITING_FOR_PARTS` (`resume_scheduled_at`) & Claim Bảo hành điện tử (`warranty_of_order_id`) |
| **S7** | `26/01` – `01/02` | Seed Hà Nội & **E2E lần 1 (N31 — Feature Freeze `MUST`)**, Backup/restore 4 DB + `traceId` + tải RAM, Kiểm thử bảo mật + vá lỗi E2E & **đối chiếu xóa sạch marker `[vbpl.vn]`** | **N35 (`COULD`, 3đ):** Đặt hộ Bố Mẹ & Chọn Thợ Ruột *(cắt ngay để dành riêng N35 vá lỗi sau E2E nếu cần)* — **Freeze `01/02`** |
| **S8** | `02/02` – `15/02` | **N36–N37 (`02–03/02`):** Deploy Production cuối, Build APK release & E2E nghiệm thu máy thật (sẵn sàng chốt hạn chính **`10/02`**) | **N38–N39 (`11–12/02`, `SHOULD`, 3đ):** Vá lỗi nhỏ sau release, rà soát cuối báo cáo/slide & Q&A<br>**N40 (`15/02`, `BONUS`, 10đ):** Demo 4G/Wi-Fi + video dự phòng |

**Quy tắc dùng ngày đệm cho các task nặng (Task 16, 18, 19, 20, 22, 24):** Khi các khối nặng như AI (Task 18), Hậu mãi/Audit/Privacy (Task 16), Chat AI/Admin (Task 19–20) hoặc sửa lỗi sau E2E lần 1 (Task 22/24) có dấu hiệu kéo dài, **ưu tiên cắt ngay task ngày thứ 5 của Sprint đó (N25, N30, N35)** để cấp thêm ngày trọn vẹn cho phần `MUST` (đặc biệt dành riêng Ngày 35 sửa lỗi sau E2E nếu cần).

**Thứ tự cắt giảm khi trễ tiến độ:** cắt `COULD` (2 task / 5đ) trước → rồi từng task `SHOULD` (5 task / 15đ — tổng quỹ cắt giảm thật `20/83đ = 24,1%` kèm 6 ngày đệm trước Tết). **Bảo mật, phân quyền, xóa EXIF phía server, chống bypass Gateway, toàn vẹn tài chính/kho và quyền xóa dữ liệu không được cắt.**

## 12. Rủi ro và câu hỏi còn mở

### Rủi ro chính

| Rủi ro | Mức | Giảm thiểu |
|---|---|---|
| Quá tải khi 1 người làm 5 Microservices + Frontend + AI | Cao | Giữ lõi `MUST` chỉ chiếm 4 ngày/Sprint (S2–S7); rút gọn Web Admin lõi còn 5 màn hình thiết yếu; cắt 7 task `SHOULD`/`COULD` ngay khi trễ |
| Sát trần RAM trên VPS 4 GB (4 JVM + Postgres + FastAPI + Nginx) | Cao | Bỏ hoàn toàn ONNX/InsightFace; siết cờ JVM (`-Xmx224m`, `SerialGC`), Swap 4 GB và đo `docker stats` thực tế ngay đầu Sprint 2 |
| Hết hạn mức miễn phí Gemini Embedding | Trung bình | `sync-catalog` chạy bất đồng bộ theo lô dựa trên `SHA-256 content_hash` (chỉ embed dòng thay đổi); giữ `AI_PROVIDER=mock` dự phòng |
| Lỗi bảo mật (bypass Gateway, lộ `/uploads/`, EXIF độc, webhook giả) | Cao | Bắt buộc `X-Internal-Token` trên mọi route từ Gateway, decode/re-encode ảnh ở server, `/uploads/**` private, kiểm thử bảo mật toàn diện ở Sprint 7 |
| Trích dẫn sai số hiệu văn bản pháp luật trong báo cáo | Trung bình | Dùng marker `[Đối chiếu số hiệu văn bản trên vbpl.vn trước khi nộp báo cáo]` và khóa checklist xóa sạch 100% marker trong **Task 24 (`MUST`, Sprint 7)** |

### Cần chốt trong Sprint 1

1. Bộ file `.xlsx` mẫu chuẩn hóa cho 5 nhóm thiết bị (`docs/mau_bang_gia.xlsx`).
2. Danh sách 1–2 trang web kỹ thuật gia dụng chính thống ổn định cho Crawler.
3. Dữ liệu Phường/Xã Hà Nội 2 cấp (`wards`, `service_zones`, `ward_adjacency`).
4. Tài khoản nhận webhook VietQR thật (payOS hoặc SePay — dự trù ~50.000 đ quay vòng test giao dịch thật 5.000 đ ở Sprint 3).

## 13. Tài liệu

| Tài liệu | Đường dẫn |
|---|---|
| Đặc tả dự án | `docs/Tai_lieu_dac_ta.md` |
| Danh sách 29 Task (8 Sprint) | `docs/Danh_sach_task.xlsx` |
| Architecture Decision Records | `docs/adr/` |
| Hợp đồng dùng chung (Enum, Wards, Error Codes) | `contracts/` |
| Hạ tầng Docker, Flyway, Backup & Nginx | `infra/` |

## 14. Đóng góp

1. Tạo nhánh từ `develop`: `git checkout -b feature/T-<stt>-<mô-tả>`
2. Commit theo Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`).
3. Đảm bảo unit test, `pytest`, build client-app pass và đáp ứng [Definition of Done](#definition-of-done).
4. Mở Pull Request vào `develop` với tiêu đề `[T-<STT>] ...` và kiểm tra CI xanh trước khi merge.