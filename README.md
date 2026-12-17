# HomeSOS 247

> Ứng dụng Android (`.apk`) và Web Admin cho dịch vụ lắp đặt, bảo dưỡng, sửa chữa đồ điện tử gia dụng 24/7, mua sắm thiết bị/linh kiện giao tận nhà và Trợ lý AI tư vấn theo dữ liệu bảng giá `.xlsx`.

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
- [10. Bảo mật, pháp lý và quyền riêng tư](#10-bảo-mật-pháp-lý-và-quyền-riêng-tư)
- [11. Lộ trình](#11-lộ-trình)
- [12. Rủi ro và câu hỏi còn mở](#12-rủi-ro-và-câu-hỏi-còn-mở)
- [13. Tài liệu](#13-tài-liệu)
- [14. Đóng góp](#14-đóng-góp)

---

## 1. Giới thiệu

HomeSOS 247 phục vụ 5 nhóm thiết bị gia dụng cốt lõi: Tivi (`TV`), Điều hòa (`AIR_CONDITIONER`), Máy giặt (`WASHING_MACHINE`), Tủ lạnh (`FRIDGE`) và Cửa cuốn (`ROLLING_DOOR`). Dự án chủ động tránh các dịch vụ trả phí hàng tháng để chạy gọn trên **một VPS 4 GB RAM**: dùng một máy chủ PostgreSQL có `pgvector`, ảnh VietQR miễn phí, ví demo nội bộ, thông báo đẩy FCM miễn phí, và mã PIN 4 số cùng ảnh hiện trường thay cho theo dõi GPS trực tiếp.

Mọi định nghĩa nghiệp vụ, chu trình trạng thái, bảng thuật ngữ và tên bảng CSDL được chuẩn hóa tại nguồn gốc duy nhất: [Tài liệu Đặc tả Dự án (SRS)](docs/Tai_lieu_dac_ta.docx).

### Hành trình khách hàng

1. Cài ứng dụng Android, đăng ký tài khoản (tự tạo ví demo số dư 0 đ).
2. Tra cứu bảng giá công khai hoặc hỏi Trợ lý AI bằng văn bản/ảnh tem máy.
3. Đặt lịch thợ 24/7 theo địa chỉ Phường/Xã hoặc đặt mua thiết bị/linh kiện giao tận nhà.
4. Nhận thông báo đẩy qua FCM khi có thợ nhận đơn; đối chiếu ảnh chân dung và đọc mã PIN 4 số khi thợ tới nhà.
5. Duyệt báo giá chi tiết trước khi thi công, thanh toán (`CASH`, VietQR hoặc ví demo), đánh giá 1–5 sao và sử dụng bảo hành điện tử.

### Vai trò người dùng

| Vai trò | Phạm vi sử dụng |
|---|---|
| `CUSTOMER` | Tự đăng ký trên Android APK; hỏi AI, mua hàng giao tận nhà, đặt lịch 24/7, đọc PIN 4 số, duyệt báo giá, thanh toán và gửi đánh giá/khiếu nại. |
| `STAFF` | Do Admin cấp tài khoản sau khi đồng ý điều khoản dữ liệu và xác minh CCCD; chấm công mặt (có liveness) trên Android APK, mở ca 24/7, nhận chào đơn tuần tự, lập báo giá 2 bước và thu `CASH`. |
| `ADMIN` | Vận hành trên Web Admin PC; duyệt CCCD, quản lý kho 2 lớp và import `.xlsx`, đối soát VietQR/`CASH`, cộng ví demo, duyệt chấm công/lương, xử lý khiếu nại và xem Dashboard. |

---

## 2. Tính năng chính

Chi tiết đặc tả từng module xem tại [Mục 2 của SRS](docs/Tai_lieu_dac_ta.md#2-bảy-module-chức-năng-cốt-lõi).

| # | Module | Tóm tắt phạm vi |
|---|---|---|
| 1 | Tài khoản, Pháp lý & Lương | JWT/BCrypt, màn hình đồng ý riêng cho CCCD/sinh trắc, mã hóa cột CCCD, xóa dữ liệu theo yêu cầu, địa chỉ Phường/Xã, chấm công mặt có liveness và khóa lương tháng. |
| 2 | Sản phẩm, Kho 2 lớp & `.xlsx` | Thiết bị biến thể, dịch vụ (`estimated_minutes`, `warranty_months`), kho `physical`/`reserved`/`available`, nhật ký kho và import `.xlsx` 2 bước (Dry-run Apache POI). |
| 3 | Bán hàng & Trả hàng hoàn kho | Giỏ hàng DB, giữ kho 15 phút, vòng đời đơn có mốc `DELIVERED` (`delivered_at`), hủy có lý do và trả từng món trong 7 ngày về kho. |
| 4 | Thanh toán & Báo cáo doanh thu | Ví demo 0 đ (`CHECK >= 0`), VietQR + webhook sandbox, tiền mặt `CASH`, nạp phần thiếu, tách `funding_source` trên Dashboard hợp nhất 2 mảng. |
| 5 | Ca trực 24/7 & Điều phối tuần tự | 5 ca qua `00:00`, Check-in mới mở `SẴN SÀNG`, đệm di chuyển 30–45p, xếp hạng ưu tiên (Phường/Xã/liền kề, sao 4.5, ít đơn) và chào đơn tuần tự 60–90s qua FCM. |
| 6 | Đơn dịch vụ, Nợ & Hậu mãi | Khóa 1–1, PIN 4 số, báo giá 2 bước snapshot, ghi nợ phí kiểm tra/no-show khi ví 0 đ, bảo hành `WARRANTY 0đ` (không thưởng đơn), khiếu nại `disputes` và `admin_audit_logs`. |
| 7 | Trợ lý AI & Nhận diện mặt | AI tư vấn có guardrail (chỉ đồ điện tử, check `available_stock > 0`), cache embedding 768/1536 chiều, Vision + SSE 4 phần; nhận diện mặt demo có liveness. |

---

## 3. Phạm vi MVP

Dự án thực hiện trong **9 tuần (8 Sprint):

| Hạng mục | Cách xử lý trong MVP |
|---|---|
| Phân phối Android APK | Từ đầu năm 2027, Google siết quy tắc xác minh nhà phát triển cho APK cài ngoài Play Store (yêu cầu dev mode, khởi động lại và chờ 24 giờ). Trong MVP, tác giả cài thử trực tiếp qua `adb`; nếu phát hành cho người thử nghiệm bên ngoài sẽ dùng Android Developer Console (phân phối hạn chế) hoặc Google Play Closed Testing. |
| Ví nội bộ & VietQR | Theo Nghị định 52/2024, ví điện tử thương mại cần ngân hàng hoặc TGTT được cấp phép. Hệ thống chạy chế độ **ví demo** (không hỗ trợ rút tiền ra ngân hàng); đối soát VietQR hỗ trợ webhook sandbox (SePay/Casso/payOS) bên cạnh nút mô phỏng Admin. |
| Nhận diện khuôn mặt | Dùng InsightFace ở chế độ **chỉ demo** (giấy phép mô hình phi thương mại), kết hợp kiểm tra liveness (nháy mắt/quay đầu) và hiệu chỉnh ngưỡng thực nghiệm bằng ảnh mẫu thử thực tế. Bản thương mại sẽ chuyển sang YuNet + AuraFace (MIT/Apache 2.0) hoặc xin giấy phép. |
| Thông báo đẩy & Theo dõi | Dùng **FCM miễn phí** (`@capacitor/push-notifications`) cho sự kiện chào đơn, thợ đến và báo giá, kết hợp Smart Polling khi app đang mở; bỏ GPS live để tiết kiệm pin và hạ tầng. |
| Vận chuyển & Giao diện Admin | Không xây `shipping-service`; Web Admin build từ cùng codebase `client-app/` chạy trên trình duyệt PC. |

---

## 4. Kiến trúc

Hệ thống gồm 1 API Gateway, 1 thư viện `common-lib`, 4 Java Microservices nghiệp vụ (Java 21, Spring Boot 4.1), 1 Python AI & Vision Service (FastAPI) và 1 `client-app` (React + Capacitor). Mọi yêu cầu đi qua Nginx và `api-gateway`; Gateway xác minh JWT, tẩy header `X-User-Id`/`X-User-Role` giả mạo rồi gắn giá trị thật từ token trước khi chuyển tiếp nội bộ.

```mermaid
flowchart LR
    APK["Android App (.apk)<br/>React + Capacitor + FCM"] -->|"HTTPS /api/**"| NGX["Nginx Reverse Proxy"]
    ADM["Web Admin (PC)"] -->|"HTTPS / & /api/**"| NGX
    NGX -->|"/api/** (SSE: proxy_buffering off)"| GW["api-gateway :8080"]
    NGX -->|"/uploads/**"| VOL[("Media Volume (EXIF stripped)")]

    GW --> AUTH["auth-user-service :8081"]
    GW --> CAT["catalog-store-service :8082"]
    GW --> SCH["schedule-order-service :8083"]
    GW --> PAY["payment-service :8084"]
    GW --> AI["ai-vision-service :8090"]

    AUTH --- DB1[("auth_db")]
    CAT --- DB2[("catalog_db")]
    SCH --- DB3[("schedule_db")]
    PAY --- DB4[("payment_db")]
    AI --- DB5[("ai_db + pgvector")]
```

### Danh sách service

| Thành phần | Port | Database | Trách nhiệm chính |
|---|---|---|---|
| `api-gateway` | `8080` | — | Định tuyến `/api/**`, verify JWT, tẩy/ghi đè `X-User-*`, CORS, gắn `traceId`, route SSE |
| `common-lib` | — | — | `ApiResponse`, `PageResponse`, `ErrorCode`, `GlobalExceptionHandler`, Enum, `TimeSlotUtils` |
| `auth-user-service` | `8081` | `auth_db` | Auth JWT/BCrypt, consent, mã hóa cột CCCD, xóa dữ liệu, Phường/Xã, chấm công, lương, `admin_audit_logs` |
| `catalog-store-service` | `8082` | `catalog_db` | Sản phẩm biến thể, dịch vụ (`estimated_minutes`), kho 2 lớp, import `.xlsx`, giỏ, đơn `DELIVERED`, trả hàng, thống kê bán hàng |
| `schedule-order-service` | `8083` | `schedule_db` | Ca 24/7, khu vực phục vụ + phường liền kề, đệm 30–45p, chào đơn FCM, khóa 1–1, PIN 4 số, báo giá, nợ phí, `disputes`, thống kê dịch vụ |
| `payment-service` | `8084` | `payment_db` | Ví demo 0 đ, `wallet_transactions`, VietQR + webhook sandbox, `CASH`, nạp phần thiếu, `funding_source`, hoàn tiền |
| `ai-vision-service` | `8090` | `ai_db` | Crawler + cache embedding `768`/`1536`d, RAG + check tồn kho + Vision SSE, nhận diện mặt demo + liveness |
| `client-app` | `5173` | — | Giao diện Khách/Thợ (Android `.apk` qua Capacitor, FCM, camera, xóa EXIF) và Web Admin (`ADMIN`) |

### Quyết định kiến trúc chính

| Mã | Quyết định & Lý do ngắn |
|---|---|
| `D01` | Monorepo gồm 1 Gateway, `common-lib`, 4 Java services, 1 Python AI service, 1 client React/Capacitor để đồng bộ hợp đồng và dễ triển khai độc lập. |
| `D02` | Dùng **Java 21** (tối thiểu Java 17) và **Spring Boot 4.1**, vì nhánh 3.5 hết hỗ trợ OSS ngày 30/6/2026 và 4.0 hết hỗ trợ miễn phí ngày 31/12/2026; nhánh 4.1 được hỗ trợ đến 7/2027. |
| `D03` | Chạy chung 1 container PostgreSQL 16/17 (`pgvector`) chia 5 DB và 5 user tách quyền để vừa nhẹ RAM trên VPS 4 GB vừa tránh truy vấn chéo DB. |
| `D04` | Giao tiếp liên service qua REST đồng bộ và snapshot dữ liệu tại thời điểm chốt đơn thay cho Saga/Kafka để giảm độ phức tạp vận hành. |
| `D05` | Dùng **FCM miễn phí** đẩy thông báo nền cho chào đơn, thợ đến và duyệt báo giá; giữ `in_app_notifications` + Smart Polling khi app đang mở ở foreground. |
| `D06` | Tách `payment-service` dùng chung 2 mảng với ví demo `CHECK >= 0`, `CASH` đối soát 2 chiều và `funding_source` để tách bạch doanh thu thật khỏi tiền cộng demo. |
| `D07` | Không làm `shipping-service`; quản lý vòng đời đơn có mốc `DELIVERED` (`delivered_at`) làm mốc tính 7 ngày trả hàng và tự động hoàn thành. |
| `D08` | Dùng 3 mốc tiến độ + mã PIN 4 số + ảnh Trước/Sau (đã xóa EXIF) thay cho GPS liên tục để giảm hao pin và bảo vệ riêng tư vị trí. |
| `D09` | Chấm công khuôn mặt demo dùng InsightFace + `pgvector` trong `ai-vision-service`, bắt buộc liveness (nháy mắt/quay đầu) và hiệu chỉnh ngưỡng từ ảnh mẫu thử thực tế. |
| `D10` | Dùng `google-genai` trực tiếp (không LangChain); `gemini-embedding-001` đặt `output_dimensionality` là `768` hoặc `1536` để tương thích giới hạn 2000 chiều của index `pgvector`, embed một lần lúc crawl rồi cache. |
| `D11` | Chuẩn hóa địa bàn theo **Phường/Xã** (thay cho quận/huyện cũ) và gom cụm **Khu vực phục vụ (`service_zones`)**, có bước dự phòng phường liền kề. |
| `D12` | Gateway xác thực JWT tập trung; CCCD mã hóa ở mức cột DB và khóa quyền truy cập; mọi ảnh tải lên đều bị xóa metadata EXIF/GPS. |
| `D13` | Lưu mọi thời điểm bằng `TIMESTAMPTZ` (UTC), xử lý ca xuyên đêm `00:00` và kiểm tra trùng lịch kèm `estimated_minutes` + đệm di chuyển 30–45 phút. |
| `D14` | Streaming AI dùng `POST /api/ai/chat` + SSE (`fetch()` + `getReader()`); Nginx cấu hình `proxy_buffering off;` riêng cho `/api/ai/`. |
| `D15` | Web Admin tổng hợp Dashboard 2 mảng bằng cách gọi đồng thời endpoint thống kê nội bộ của `catalog-store-service` và `schedule-order-service` qua Gateway. |

---

## 5. Tech stack

| Lớp | Công nghệ |
|---|---|
| Backend | Java 21 (tối thiểu 17), Gradle (`gradlew`), **Spring Boot 4.1**, Spring Cloud Gateway, Spring Web, Spring Security, Spring Data JPA, RestClient / OpenFeign, Apache POI (`.xlsx`), JJWT, BCrypt |
| Dữ liệu | PostgreSQL 16/17 (`pgvector/pg16` — `TIMESTAMPTZ`, `JSONB`, `pgvector` 768/1536d) |
| Client (APK & Web) | React 18/19 (ES6+), Vite, Tailwind CSS, Capacitor (`@capacitor/core`, `@capacitor/android`, `@capacitor/camera`, `@capacitor/app`, `@capacitor/push-notifications`), `react-router-dom`, Axios, `react-markdown`, Recharts |
| AI & Vision | Python 3.12, FastAPI, Uvicorn, Pydantic v2, `google-genai`, `httpx`, BeautifulSoup4, SQLAlchemy 2, `psycopg`, `pgvector`, InsightFace (chế độ demo; thương mại dùng YuNet/AuraFace) |
| Hạ tầng & Kiểm thử | Docker Compose, Nginx Reverse Proxy, Let's Encrypt SSL, GitHub Actions CI, `pg_dump`/`pg_restore`, JUnit 5, Mockito, `pytest`, Postman/Bruno, Android SDK (`adb`) |

---

## 6. Cấu trúc repository

```text
HomeSOS247/
├── contracts/                  # Hợp đồng chung JS – Java – Python (enums, wards, zones, error-codes, sse)
├── backend/                    # Gradle Multi-Project (Spring Boot 4.1, Java 21)
│   ├── common-lib/             # DTO chuẩn, Enum, ErrorCode, GlobalExceptionHandler, TimeSlotUtils
│   ├── api-gateway/            # :8080 — JWT, tẩy/ghi đè X-User-*, CORS, traceId, route SSE
│   ├── auth-user-service/      # :8081 -> auth_db (Auth, Consent, CCCD encrypted, Wards, Attendance, Payroll, AuditLog)
│   ├── catalog-store-service/  # :8082 -> catalog_db (Catalog, Kho 2 lớp, .xlsx Dry-run, DELIVERED, Return, Analytics)
│   ├── schedule-order-service/ # :8083 -> schedule_db (24/7, Buffer, Sequential FCM, Lock 1-1, PIN, Quote, Debt, Disputes)
│   └── payment-service/        # :8084 -> payment_db (Ví demo, VietQR Webhook, CASH, FundingSource, Refund)
├── ai-vision-service/          # :8090 -> ai_db (Crawler, Cache Embedding 768d, RAG/SSE, Face Demo + Liveness)
├── client-app/                 # React + Vite + Tailwind + Capacitor Android (FCM, EXIF strip, Web Admin)
├── infra/                      # postgres/init-schemas.sql (5 DB), backup.sh, nginx/default.conf
├── .github/workflows/          # CI chạy test tự động trên mỗi Pull Request
├── docs/                       # Tai_lieu_dac_ta.docx, Tai_lieu_dac_ta.md, Danh_sach_task.xlsx, ERD
├── docker-compose.yml
├── .env.example
└── README.md
```

---

## 7. Bắt đầu nhanh

### Yêu cầu môi trường

- Git, Docker và Docker Compose
- JDK 21 (tối thiểu JDK 17) và Gradle Wrapper (`gradlew`)
- Node.js (LTS) và npm
- Python 3.12
- Android Studio / Android SDK (`adb` để cài thử trên thiết bị thật)

### Chạy hệ thống ở local

#### 1. Cấu hình `.env` và khởi tạo PostgreSQL (5 DB + `pgvector`)

```bash
cp .env.example .env
# Điền mật khẩu 5 DB user, JWT_SECRET (>=32 byte), CCCD_ENCRYPTION_KEY, GEMINI_API_KEY, EMBEDDING_DIM=768, AI_PROVIDER=mock, cấu hình FCM & VietQR sandbox
docker compose --env-file .env up -d postgres
```

#### 2. Khởi động Backend & Python AI Vision

```bash
# Chạy toàn bộ stack qua Docker Compose
docker compose --env-file .env up --build -d

# Hoặc chạy từng service cục bộ khi dev
cd backend && ./gradlew :api-gateway:bootRun
cd ai-vision-service && pip install -r requirements.txt && uvicorn app.main:app --host 0.0.0.0 --port 8090 --reload
```

#### 3. Chạy Web Admin & Build Android `.apk`

```bash
cd client-app && npm install
npm run dev                     # Mở Web Admin PC tại http://localhost:5173

# Build APK (trỏ VITE_API_BASE_URL về HTTPS Tunnel hoặc domain VPS, không dùng localhost)
npm run build && npx cap sync android
cd android && ./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

#### 4. Cấu hình Nginx SSE cho Production

```nginx
location /api/ai/ {
    proxy_pass http://api-gateway:8080;
    proxy_buffering off;
    proxy_cache off;
    proxy_read_timeout 300s;
}
```

### Cổng dịch vụ mặc định

| Thành phần | Port | Ghi chú |
|---|---|---|
| Client Dev / Web Admin | `5173` | Proxy `/api` về Gateway |
| `api-gateway` | `8080` | Cổng vào duy nhất |
| `auth-user-service` | `8081` | `auth_db` |
| `catalog-store-service` | `8082` | `catalog_db` |
| `schedule-order-service` | `8083` | `schedule_db` |
| `payment-service` | `8084` | `payment_db` |
| `ai-vision-service` | `8090` | `ai_db` (`pgvector`) |
| PostgreSQL 16/17 | `5432` | 5 DB & 5 user tách quyền |

---

## 8. Quy ước phát triển

- **API:** Prefix `/api/v1/`, JSON `camelCase`, phản hồi `{ success, message, errorCode, data, timestamp }`; phân trang `?page=1&size=20`; thời gian `TIMESTAMPTZ` (UTC) / ISO-8601; mã lỗi chuẩn trong `contracts/error-codes.json`.
- **Git & CI:** Nhánh `main`, `develop`, `feature/T-<stt>-<mô-tả>`; commit theo Conventional Commits; tiêu đề PR dạng `[T-<STT>] ...` khớp [docs/Danh_sach_task.xlsx](docs/Danh_sach_task.xlsx). Mỗi PR tự động kích hoạt GitHub Actions chạy JUnit 5, `pytest` và build `client-app`.
- **Quy ước Client:** Dùng `axiosClient.js` đọc `VITE_API_BASE_URL`; SSE dùng `fetch()` + `getReader()`; render Markdown qua `react-markdown`; xóa EXIF trước khi upload ảnh; khóa chọn ảnh thư viện ở camera chấm công; `ProtectedRoute` chỉ điều hướng UI.

### Definition of Done

- [ ] Code khớp `contracts/`, có unit test cho logic nghiệp vụ lõi (đệm di chuyển, chào đơn tuần tự, khóa 1–1, kho 2 lớp, chống âm ví, `DELIVERED`, xác thực giá AI).
- [ ] Đã kiểm tra phân quyền 3 role và xác minh CCCD được mã hóa DB, không lộ qua DTO công khai.
- [ ] Pipeline CI pass trên PR và chạy được trong `docker compose`.
- [ ] Không commit `.env`, API key, khóa mã hóa hoặc keystore ký APK.

---

## 9. Kiểm thử

| Loại kiểm thử | Công nghệ | Phạm vi trọng tâm |
|---|---|---|
| Unit & Concurrency (Java) | JUnit 5, Mockito | `TimeSlotUtils` ca `00:00` + đệm 30–45p, chào đơn tuần tự 60–90s, khóa 1–1 đồng thời, trừ ví `CHECK >= 0` & kho 2 lớp đồng thời, tách `funding_source`, chặn auto-complete khi có trả hàng. |
| AI & Vision (Python) | `pytest` | Crawler + cache embedding `768`/`1536`d, `AI_PROVIDER=mock`, guardrail 4 phần, check `available_stock > 0`, xác thực `item_id` và logic kiểm tra liveness/ngưỡng. |
| Bảo mật & RBAC | Postman / Bruno | Ma trận 3 role, chặn `403` CCCD, tẩy header giả tại Gateway, `Idempotency-Key`, webhook VietQR sandbox, xóa EXIF, API xóa dữ liệu cá nhân. |
| E2E trên máy Android thật | `.apk` (cài qua `adb`) + HTTPS | Kiểm tra nhận thông báo đẩy FCM ở chế độ nền, chấm công liveness camera trước, AI SSE, đặt lịch tuần tự + PIN + `CASH`/VietQR, đơn hàng `DELIVERED` + trả hàng. |

```bash
cd backend && ./gradlew test
cd ai-vision-service && pytest
cd client-app && npm run build && npx cap sync android
```

---

## 10. Bảo mật, pháp lý và quyền riêng tư

Các biện pháp kỹ thuật và tuân thủ chính được áp dụng theo Luật Bảo vệ dữ liệu cá nhân 2025, Nghị định 356/2025 và Nghị định 52/2024 (chi tiết đầy đủ tại [Mục 7 của SRS](docs/Tai_lieu_dac_ta.md#7-quyền-riêng-tư-bảo-mật-và-an-toàn-dữ-liệu)):

1. **Đồng ý & Xóa dữ liệu cá nhân:** Màn hình consent riêng cho CCCD và khuôn mặt (không tick sẵn); hỗ trợ yêu cầu xóa/ẩn danh hóa dữ liệu và công bố thời hạn lưu giữ.
2. **Bảo vệ CCCD & Sinh trắc:** Mã hóa số CCCD ở mức cột DB (`cccd_encrypted`), tách `StaffVerifyDto` khỏi `StaffPrivateDto`; vector khuôn mặt lưu nội bộ trong `ai_db`, chấm công bắt buộc liveness.
3. **Xử lý ảnh an toàn:** Tự động xóa metadata EXIF/GPS khỏi ảnh tải lên; chỉ nhận `JPG`/`PNG`/`WEBP`, chặn `.svg`/`.html`/tệp thực thi và đổi tên sang `UUID`.
4. **An toàn dòng tiền & Audit Log:** `CHECK (balance >= 0)`, `SELECT ... FOR UPDATE`, `Idempotency-Key`, webhook VietQR đối soát một lần; mọi thao tác Admin nhạy cảm ghi vào `admin_audit_logs`.
5. **Sao lưu & Giám sát:** Script `pg_dump`/`pg_restore` cho 5 DB, health check (`/actuator/health`, `/health`) và log JSON có `traceId`.

---

## 11. Lộ trình

Kế hoạch **9 tuần (mỗi sprint 1 tuần)** tổ chức theo luồng chạy được từ sớm trên điện thoại (chi tiết 45 task nằm trong [docs/Danh_sach_task.xlsx](docs/Danh_sach_task.xlsx)):

| Sprint | Tuần | Đầu ra chạy được cuối Sprint |
|---|---|---|
| **S1** | 1 | Nền tảng, SRS, `contracts/` (Phường/Xã, Zone), ERD 5 DB, CI GitHub Actions, Docker Postgres, Gateway (Spring Boot 4.1 / Java 21), khung `ai-vision-service` (`mock`), khung `client-app` qua tunnel staging. |
| **S2** | 2 | Luồng Đăng ký/Đăng nhập (consent, mã hóa CCCD, ví demo 0 đ), Sổ địa chỉ Phường/Xã, Cửa hàng biến thể, Import `.xlsx` Dry-run chạy được trên mobile; thử nghiệm Crawler & cache embedding `768`d. |
| **S3** | 3 | Luồng mua hàng hoàn chỉnh trên app (giỏ, giữ kho 15p, ví demo/VietQR webhook sandbox/`funding_source`, mốc `DELIVERED`, trả hàng + xóa EXIF) + Web Admin P1a + Nhận diện mặt demo & liveness. |
| **S4** | 4 | Hiệu chỉnh ngưỡng khuôn mặt ảnh mẫu (FAR/FRR), chấm công mặt + giải trình `MISSING_CHECKOUT`, ca trực 24/7 qua `00:00`, đệm di chuyển 30–45p, lọc Phường/Xã + phường liền kề, chào đơn tuần tự 60–90s qua **FCM** và `StaffLayout` (ca trực + chào đơn). |
| **S5** | 5 | Luồng dịch vụ hiện trường phía Backend & Khách: khóa 1–1, PIN 4 số, báo giá 2 bước, ghi nợ phí kiểm tra/no-show, thanh toán `CASH`, ngoại lệ (`@Scheduled` Timeout, nhả đơn, đổi lịch) và Mobile Đặt lịch/Duyệt báo giá. |
| **S6** | 6 | `StaffLayout` hiện trường (PIN, báo giá, `CASH`, ảnh Sau), hậu mãi (`WARRANTY 0đ` không thưởng đơn, đánh giá 1–5★, `disputes`), chốt lương tháng, `admin_audit_logs`, Dashboard gộp 2 mảng tách `funding_source` và Web Admin hoàn chỉnh. |
| **S7** | 7 | Trợ lý AI hoàn chỉnh: Crawler chính thống, đồng bộ `.xlsx`, RAG + `available_stock > 0`, Guardrail 4 phần, Vision SSE, xác thực lại `item_id` và giao diện Chat AI + Web Admin AI. |
| **S8** | 8 | Hardening & Kiểm thử: chính sách lưu giữ & API xóa dữ liệu cá nhân, script backup/restore Postgres, kiểm thử bảo mật (RBAC, Gateway, upload, `Idempotency-Key`), E2E máy Android thật qua `adb` và rà UI 375–430px. |
| **S9** | 9 | Deploy Docker Compose + Nginx HTTPS lên VPS (task thường), build `.apk` release (FCM/Camera/Play Closed Testing), đệm sửa lỗi, hoàn thiện tài liệu bàn giao & **Bonus:** Demo thực tế qua 4G/Wi-Fi kèm video dự phòng. |

**Phương án cắt giảm khi trễ tiến độ:** Cắt đổi lịch tối đa 2 lần, cắt màn hình thống kê `My Stats`, tạm hoãn tính năng chốt bảng lương tháng (giữ lại phần chấm công khuôn mặt), gộp 5 ca trực thành 3 ca (Sáng/Chiều/Đêm), và tạm hoãn luồng bảo hành `WARRANTY 0đ`. **Không cắt** bảo mật CCCD/consent, khóa 1–1, kho 2 lớp, chống âm ví, báo giá 2 bước và xác thực giá AI.

---

## 12. Rủi ro và câu hỏi còn mở

### Rủi ro chính

| Rủi ro | Mức | Hướng giảm thiểu |
|---|---|---|
| Tranh đơn, trùng giờ do di chuyển hoặc âm ví/kho | Cao | Cộng `estimated_minutes` + đệm 30–45p, DB Locking `FOR UPDATE`, `CHECK (balance >= 0)` và concurrency test. |
| Ngưỡng mặt sai lệch hoặc giả mạo bằng ảnh/video | Cao | Hiệu chỉnh ngưỡng trên ảnh mẫu thử thực tế (đo FAR/FRR), bắt buộc kiểm tra liveness nháy mắt/quay đầu và giữ cờ `NEED_REVIEW`. |
| Lộ CCCD, ảnh chứa GPS hoặc nhầm tiền demo vào doanh thu | Cao | Mã hóa cột CCCD, xóa EXIF/GPS khi upload, tách `funding_source` khỏi `ADMIN_CREDIT`. |
| Hết hạn mức miễn phí Gemini Embedding / 429 | Trung bình | Embed bằng `gemini-embedding-001` (`768`/`1536`d) một lần lúc crawl rồi cache DB; giữ `AI_PROVIDER=mock`. |
| Khó cài APK trên máy người dùng ngoài (quy tắc Android 2027) | Trung bình | Demo nội bộ bằng `adb`; phát hành thử nghiệm bên ngoài qua Google Play Closed Testing. |
| Đệm SSE trên Nginx hoặc thiếu đối soát VietQR | Trung bình | Tắt `proxy_buffering off;` cho `/api/ai/`, tích hợp webhook sandbox (SePay/Casso/payOS) kèm chế độ demo Admin. |

### Cần chốt trước khi code

Xem danh sách chi tiết tại [Mục 1.4 của SRS](docs/Tai_lieu_dac_ta.md#14-các-điểm-chưa-chốt-open-questions) (bộ `.xlsx` mẫu, 1–2 nguồn web Crawler, bảng gom `service_zones`, kênh webhook VietQR sandbox và bộ ảnh mẫu thử thực tế để hiệu chỉnh ngưỡng khuôn mặt).

---

## 13. Tài liệu

| Tài liệu | Đường dẫn |
|---|---|
| Đặc tả dự án SRS (Word) | [docs/Tai_lieu_dac_ta.docx](docs/Tai_lieu_dac_ta.docx) |
| Đặc tả dự án SRS (Markdown) | [docs/Tai_lieu_dac_ta.md](docs/Tai_lieu_dac_ta.md) |
| Danh sách 45 Task (9 Sprint) | [docs/Danh_sach_task.xlsx](docs/Danh_sach_task.xlsx) |
| Hợp đồng dùng chung | `contracts/` |
| Script DB, Backup & Nginx | `infra/` |

---

## 14. Đóng góp

1. Tạo nhánh từ `develop`: `git checkout -b feature/T-<stt>-<mô-tả>`.
2. Commit theo Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`).
3. Đảm bảo CI pass và đáp ứng [Definition of Done](#definition-of-done).
4. Mở Pull Request vào `develop` với tiêu đề `[T-<STT>] ...`, tự rà soát thay đổi và kiểm tra CI xanh trước khi merge.
