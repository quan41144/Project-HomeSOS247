# TÀI LIỆU ĐẶC TẢ DỰ ÁN: HOMESOS 247 - Nền tảng lắp đặt, bảo dưỡng, sửa chữa đồ điện tử gia dụng 24/7, mua sắm linh kiện tích hợp AI

- **Người thực hiện:** Nguyễn Đức Hồng Quân
- **Phạm vi thiết bị:** Tivi (`TV`), Điều hòa (`AIR_CONDITIONER`), Máy giặt (`WASHING_MACHINE`), Tủ lạnh (`FRIDGE`), Cửa cuốn (`ROLLING_DOOR`)
- **Quy ước chung:** Tiền tệ lưu `BIGINT` (VND); thời điểm lưu `TIMESTAMPTZ` (UTC), mọi mốc nghiệp vụ ngày/ca/tháng tính theo **`Asia/Ho_Chi_Minh` (UTC+7)**.

---

## 1. Tổng quan dự án

**HomeSOS 247** là nền tảng kết nối hộ gia đình với đội ngũ kỹ thuật viên cho dịch vụ lắp đặt, bảo dưỡng, sửa chữa 24/7 và mua sắm thiết bị/linh kiện giao tận nhà cho 5 nhóm đồ điện tử gia dụng cốt lõi, tích hợp **Trợ lý AI tư vấn**.

Hệ thống được thiết kế theo kiến trúc **Microservices (5 dịch vụ triển khai / 4 PostgreSQL DB)** gồm Java 21 (Spring Boot 4.1.x + Spring Cloud Gateway WebFlux) và Python 3.12 (FastAPI), tối ưu chạy gọn trên **1 VPS 4 GB RAM** (~2,34 GB dự kiến). Mọi quy trình đều xoay quanh tính minh bạch chi phí, an toàn điện (`Safety-First`), bảo vệ dữ liệu cá nhân và giảm tối đa ma sát thao tác cho cả khách hàng lẫn thợ.

**Hành trình tổng thể của khách hàng:**
`Hỏi AI (An toàn & Tự kiểm tra 60s)` $\rightarrow$ `Đặt thợ 24/7 / Mua linh kiện` $\rightarrow$ `Xác minh PIN & Duyệt báo giá` $\rightarrow$ `Ảnh nghiệm thu & Thanh toán` $\rightarrow$ **`Đánh giá & Bảo hành`**

**Phạm vi MVP & Lộ trình (8 Sprint — 40 ngày làm việc):**
* **Lõi demo `MUST` (21 task — 63/83 điểm thường = 75,9%):** Chạy trọn mạch *Hỏi AI Safety-First/60s $\rightarrow$ Đặt `ASAP` $\rightarrow$ Đã tới cửa/PIN 4 số $\rightarrow$ Báo giá miễn phí kiểm tra khi sửa $\rightarrow$ Ảnh Sau $\rightarrow$ Thanh toán Ví 2 túi / VietQR thật $\rightarrow$ Đánh giá/Khiếu nại $\rightarrow$ Web Admin tối giản + Bảo mật + APK*.
* **Phần mở rộng có đệm thật `SHOULD`/`COULD` (7 task độc lập — 20/83 điểm = 24,1%):** Mỗi Sprint từ S2 đến S7 chỉ xếp tối đa 4 ngày `MUST` và chừa trọn ngày thứ 5 làm đệm thật cho đúng 1 task mở rộng (`CASH` 3 bước, `SCHEDULED`, In-App Chat nhẹ, `WAITING_FOR_PARTS` & Claim Bảo hành, Đặt hộ Bố Mẹ & Đặt lại thợ cũ, tiện ích tài khoản).

---

## 2. Chức năng chính

| STT | Miền chức năng (Service) | Chi tiết chức năng và thành phần (gắn tầng ưu tiên) |
| :--- | :--- | :--- |
| **1** | **Tài khoản, Pháp lý & 5 Ca 24/7** (`user-staff-service`) | - **[MUST]** Đăng ký/đăng nhập JWT (Access ngắn + Refresh xoay vòng lưu băm), BCrypt; `ADMIN` khởi tạo không mật khẩu nạp từ `INITIAL_ADMIN_PASSWORD` (bắt đổi lần đầu).<br>- **[MUST]** Màn hình Consent riêng (`policy_version`, `accepted_at`, `revoked_at`) cho CCCD, ảnh Selfie và tọa độ 1 lần khi bấm Đã tới cửa (lưu 90 ngày) và ảnh hiện trường nghiệm thu (lưu theo `max(90 ngày, warranty_expires_at)`); mã hóa cột `cccd_encrypted` + `cccd_hmac` (`UNIQUE`), ảnh CCCD vùng tạm mã hóa tự xóa sau duyệt/7 ngày; yêu cầu xóa/ẩn danh dữ liệu; **Offboarding thợ nghỉ việc** (`TERMINATED`).<br>- **[MUST]** Địa bàn Hà Nội 2 cấp (`wards`, `service_zones`, `ward_adjacency`), sổ đa địa chỉ, 5 ca trực cố định 24/7 & **Check-in Selfie** (1 lần cho chuỗi ca liền kề trong ngày), API `GET /internal/shifts/covering?start=&end=`.<br>- **[COULD]** Lịch sử Consent, quản lý phiên đăng nhập & bảng tổng hợp ca tháng. |
| **2** | **Catalog, Kho 2 lớp & Bán hàng** (`commerce-service` — Phần 1) | - **[MUST]** CRUD thiết bị biến thể (hãng, công suất, chỉ số tiết kiệm điện), linh kiện, bảng giá dịch vụ (`estimated_minutes`, `warranty_months`, `inspection_fee`, `travel_compensation_fee`).<br>- **[MUST]** Kho 2 lớp ACID (`physical_stock`, `reserved_stock`, `available_stock >= 0`) dùng chung cho cả đơn mua và linh kiện phiếu báo giá sửa chữa; `inventory_logs`; Import `.xlsx` Dry-run (upsert SKU, `import_batches`).<br>- **[MUST]** Giỏ hàng DB, giữ kho 15 phút, **Đơn mua giao tận nhà chỉ thanh toán trả trước (`WALLET`/`VIETQR`, không COD)**, các mốc `DELIVERED`, kết thúc độc lập `DELIVERY_FAILED` và `REFUNDED`. |
| **3** | **Điều phối 24/7, Hiện trường & Hậu mãi** (`commerce-service` — Phần 2) | - **[MUST]** FCM + `in_app_notifications`; điều phối `ASAP` (`order_offers` 90s, khóa 1–1, thợ nhả đơn, xử lý hết ca khi `BUSY`); đơn dịch vụ bỏ `BASIC_QUOTE_PENDING`, mốc **Đã tới cửa (`STAFF_AT_DOOR` + timestamp server + tọa độ 1 lần)**, PIN 4 số (sai 5 lần khóa 15p), báo giá chi tiết (**miễn phí kiểm tra nếu sửa**, nhắc phút 20 trước hết hạn), **Ảnh Sau (+ linh kiện cũ/mới) trước `PAYMENT_PENDING`**, Job ngoại lệ, thanh toán Ví/VietQR & nợ phí `customer_debts`.<br>- **[MUST]** Đánh giá 1–5 sao trong 7 ngày + Thẻ khen ngợi, Thẻ bảo hành điện tử, Khiếu nại (`disputes`) hoàn tiền đúng túi.<br>- **[SHOULD]** Điều phối `SCHEDULED` (đệm `30p/45p`), In-App Chat nhẹ (`order_messages` + Quick Replies + `tel:`), `WAITING_FOR_PARTS` (khóa lịch `resume_scheduled_at`) & luồng **Claim Bảo hành** (`warranty_of_order_id`).<br>- **[COULD]** Đặt hộ Bố Mẹ (chia sẻ Thẻ thợ & PIN) và Chọn lại Thợ Ruột (`preferred_staff_id`). |
| **4** | **Thanh toán & Doanh thu** (`payment-service`) | - **[MUST]** Ví 2 túi tạo lười (`real_balance >= 0`, `demo_balance >= 0`), trừ `demo_balance` trước, `wallet_transactions` append-only, `payment_allocations`, `Idempotency-Key`, `SELECT ... FOR UPDATE`; VietQR 14 phút + webhook thật (payOS/SePay), `LATE_PAYMENT_REFUND`, nạp phần thiếu, `ADMIN_CREDIT`; báo cáo **Doanh thu thực thu ghi nhận khi sử dụng**.<br>- **[SHOULD]** Luồng **`CASH` 3 bước (chỉ áp dụng cho Đơn dịch vụ**, hoàn tiền khiếu nại vào `real_balance`) & hàng chờ `unmatched_bank_transfers`. |
| **5** | **Trợ lý AI Tư vấn** (`ai-assistant-service`) | - **[MUST]** Đồng bộ danh mục bất đồng bộ theo lô (`POST /internal/ai/sync-catalog` kèm `SHA-256 content_hash`, chỉ embed dòng thay đổi bằng `gemini-embedding-001` `768d` L2-norm); Crawler 1–2 nguồn chính thống chống prompt injection; `POST /api/v1/ai/chat` (SSE + Vision, rate limit, thông báo gửi dữ liệu ra nước ngoài); Prompt **Safety-First + Tự kiểm tra miễn phí 60 giây**; xác thực tồn kho & giá thật qua `POST /internal/catalog/verify-items`. |

---

## 3. Vai trò người dùng, Xác thực và Phân quyền

### 3.1. Phương thức đăng nhập & Xác thực (Authentication)
* **Khách hàng (`CUSTOMER`):** Tự đăng ký trên ứng dụng Android APK / PWA; đăng nhập bằng JWT (**Access Token ngắn hạn + Refresh Token xoay vòng** lưu băm trong `refresh_tokens`); mật khẩu băm BCrypt; đổi mật khẩu hoặc yêu cầu xóa dữ liệu sẽ thu hồi toàn bộ Refresh Token.
* **Kỹ thuật viên (`STAFF`):** Do `ADMIN` cấp tài khoản. Trước khi được bật `AVAILABLE`, thợ bắt buộc đồng ý màn hình Consent riêng (CCCD, ảnh Selfie, tọa độ 1 lần khi bấm Đã tới cửa lưu 90 ngày và ảnh hiện trường lưu theo `max(90 ngày, warranty_expires_at)`), được `ADMIN` duyệt CCCD (ảnh CCCD vùng tạm tự xóa sau duyệt/7 ngày) và đã Check-in Selfie đầu chuỗi ca hiện tại.
* **Quản trị viên (`ADMIN`):** Tài khoản `ADMIN` đầu tiên tạo bởi migration Flyway không chứa mật khẩu; mật khẩu khởi tạo lấy từ `INITIAL_ADMIN_PASSWORD` khi boot lần đầu và bị buộc đổi ở lần đăng nhập đầu tiên.
* **Zero-Trust chống bypass Gateway:** `api-gateway` verify JWT, xóa mọi header `X-User-*` giả từ client rồi ghi đè từ token, đồng thời **gắn `X-Internal-Token` cho mọi request chuyển tiếp vào các service**. Mọi microservice đều từ chối request thiếu `X-Internal-Token` hợp lệ; Nginx và Gateway chặn tuyệt đối `/internal/**` từ ngoài Internet.

### 3.2. Ma trận phân quyền chi tiết (Authorization)
*Lưu ý thiết kế hệ thống: Mọi quyền hạn phải kiểm tra trực tiếp ở tầng API (Backend), không chỉ ẩn nút trên giao diện. Ghi rõ phạm vi thanh toán: **Đơn mua chỉ dùng `WALLET`/`VIETQR` trả trước; `CASH` (`SHOULD`) chỉ áp dụng cho Đơn dịch vụ.***

| Nghiệp vụ / Chức năng | Khách hàng (`CUSTOMER`) | Kỹ thuật viên (`STAFF`) | Quản trị (`ADMIN`) |
| :--- | :--- | :--- | :--- |
| **Đăng ký, đăng nhập, Refresh Token & `device_tokens`** | Của mình | Của mình | Cấp / khóa / Offboarding |
| **Consent (`policy_version`) & Yêu cầu xóa/ẩn danh dữ liệu** | Của mình | Của mình | Xem & xử lý xóa |
| **Xem số CCCD đầy đủ (`cccd_encrypted` + `cccd_hmac`)** | Bị chặn (`403`) | Chỉ xem dạng che | Duyệt & xem đầy đủ (ghi audit) |
| **Xem Thẻ xác minh thợ (`StaffVerifyDto`)** | Khi được ghép đơn | Của mình | Toàn bộ |
| **Sổ đa địa chỉ Phường/Xã Hà Nội** | Của mình | — | Xem theo đơn |
| **5 ca trực 24/7 & Check-in Selfie (1 lần/chuỗi ca liền)** | — | Của mình | Xem ảnh Selfie & lịch ca |
| **Tra cứu sản phẩm, dịch vụ, bảng giá & tồn khả dụng** | Công khai | Có | Có |
| **CRUD danh mục, Kho 2 lớp & Import `.xlsx` Dry-run** | — | — | Có |
| **Giỏ hàng & Đơn mua trả trước (`WALLET`/`VIETQR`, không COD)** | Đơn của mình | — | Cập nhật `SHIPPING`/`DELIVERED`/`DELIVERY_FAILED` |
| **Ví 2 túi (`WALLET`), VietQR & `ADMIN_CREDIT`** | Nạp & xem của mình | — | Cộng `demo_balance`, đối soát QR/lệch |
| **Thanh toán `CASH` 3 bước (`SHOULD` — chỉ cho Đơn dịch vụ)** | Xác nhận đã trả | Xác nhận đã thu | Đối soát `CASH` (cả quá hạn) |
| **Đặt lịch `ASAP` (`SCHEDULED` `SHOULD`), Đã tới cửa & PIN 4 số** | Tạo đơn & cấp PIN | Nhận/nhả đơn, bấm Đã tới cửa, nhập PIN | Giám sát / điều phối |
| **Phiếu báo giá chi tiết, Ảnh Sau (trước thanh toán) & Nợ phí** | Duyệt / từ chối, trả nợ | Lập phiếu, chụp ảnh Sau | Xem & đối soát |
| **In-App Chat (`SHOULD`), `WAITING_FOR_PARTS` & Claim Bảo hành (`SHOULD`)** | Đơn của mình | Đơn đang nhận | Xem khi phân xử tranh chấp |
| **Đánh giá 1–5 sao, Thẻ khen ngợi & Khiếu nại (`disputes` → `REFUNDED`)** | Đơn của mình | Phản hồi khiếu nại | Phân xử & hoàn tiền đúng túi |
| **Chat AI (SSE + Vision) & Quản trị tri thức / Crawler** | Chat AI (rate limit) | — | CRUD chunk & chạy Crawler |
| **Nhật ký `*_audit_logs` bất biến & Dashboard Doanh thu** | — | — | Toàn quyền quản trị |

---

## 4. Bốn luồng nghiệp vụ chính & Chu trình trạng thái

### 4.1. Luồng 1: Tư vấn AI Thiên hướng Con người (`Safety-First` & Tự kiểm tra 60s)
1. **Đồng bộ tri thức tiết kiệm hạn mức:** Khi Admin Import `.xlsx` hoặc CRUD danh mục, `commerce-service` đẩy sự kiện/lệnh `POST /internal/ai/sync-catalog` chạy **bất đồng bộ theo lô**. `ai-assistant-service` tính **`SHA-256 content_hash`** và chỉ gọi `gemini-embedding-001` (`768d` + L2-normalize) cho các dòng mới hoặc có nội dung thay đổi. Song song, Crawler lấy tri thức từ 1–2 trang chính thống (cách ly dữ liệu thô chống prompt injection).
2. **Tiếp nhận & Guardrail:** Màn hình Chat AI hiển thị rõ thông báo gửi câu hỏi/ảnh tới Google Gemini (ra nước ngoài), không gửi PII. Khách gửi mô tả hoặc ảnh lỗi (server re-encode xóa EXIF).
3. **Stream SSE 4 phần & Xác thực giá thật:** AI truy vấn `pgvector` và gọi `POST /internal/catalog/verify-items` sang `commerce-service` để lọc đúng ứng viên có `available_stock > 0` và lấy giá thật hiện hành. Kết quả stream qua `POST /api/v1/ai/chat`: **(1) Cảnh báo an toàn điện (`Safety-First` — ngắt cầu dao nếu có mùi khét/rò điện) & Hướng dẫn tự kiểm tra miễn phí 60 giây**, **(2) Chẩn đoán nguyên nhân**, **(3) Đề xuất & Báo giá thật**, **(4) Thẻ `action_card`** nối thẳng tới Đặt thợ hoặc Giỏ hàng.

### 4.2. Luồng 2: Đặt lịch 24/7, Điều phối & Nghiệm thu Hiện trường
1. **Mở ca & Check-in Selfie:** Thợ đăng ký trong 5 khung ca cố định (`06–11`, `11–14`, `14–18`, `18–22`, `22–06`). Với nhiều ca liền kề trong ngày, thợ chỉ cần chụp **Check-in Selfie 1 lần** (mở sớm 15 phút trước ca đầu chuỗi) để được bật `AVAILABLE` tại `commerce_db`.
2. **Đặt lịch & Điều phối (`ASAP` `MUST`, `SCHEDULED` `SHOULD`):** Khách chọn dịch vụ, xác nhận mức phí kiểm tra công khai ngay lúc đặt (bỏ bước `BASIC_QUOTE_PENDING`), tải ảnh Trước. Hệ thống lọc thợ đủ điều kiện, gọi `GET /internal/shifts/covering?start=&end=` kiểm tra ca phủ trọn thời lượng ước tính (+ đệm `30p/45p` nếu dùng `SCHEDULED`), xếp hạng theo khu vực `service_zones` (dự phòng `ward_adjacency`) $\rightarrow$ `effective_rating` (`4.5` nếu `< 3` đánh giá) $\rightarrow$ ít đơn trong ngày (`UTC+7`), rồi chào tuần tự 90s qua FCM (`order_offers`, tối đa 30 phút).
3. **Khóa 1–1, Đã tới cửa & PIN 4 số:** Thợ nhận đơn -> khóa nguyên tử 1–1 (`STAFF_ASSIGNED`, thợ được phép nhả đơn về `SEARCHING_STAFF`). Khi xuất phát bấm `ON_THE_WAY`; tới cửa bấm **"Đã tới cửa"** kèm ảnh trước cửa -> server tự ghi **`arrived_at_door_at`** và lưu **tọa độ 1 lần (`arrived_lat`, `arrived_lng`)** phía thợ, bắn thông báo **`STAFF_AT_DOOR`** (bắt đầu đồng hồ 15 phút no-show, tách biệt hoàn toàn với `ARRIVED_SURVEY`). Nhập đúng PIN 4 số khách đọc (sai 5 lần khóa 15p + `PIN_LOCKED`) mới mở mốc **`ARRIVED_SURVEY`**. *(Chống xung đột khóa PIN và No-Show: trong suốt 15 phút bị `PIN_LOCKED`, đồng hồ đếm 15 phút No-Show bị **tạm dừng và cộng bù** vào `no_show_eligible_at`, đồng thời cấm kích hoạt tự động `CANCELLED_NO_SHOW`; nếu đơn từng phát sinh `PIN_LOCKED`, mọi báo cáo vắng mặt sau đó bắt buộc chuyển hàng chờ Admin kiểm chứng bằng chứng trước khi ghi nợ khách.)* *(Với tùy chọn `COULD` Đặt hộ Bố Mẹ, chủ tài khoản dùng nút gửi nhanh Thẻ thợ & mã PIN qua Zalo/SMS cho người nhà.)*
4. **Báo giá, Ảnh Sau trước thanh toán & Đóng đơn:** Thợ lập Phiếu báo giá chi tiết (`DETAIL_QUOTE_PENDING`). Nếu khách không phản hồi, hệ thống gửi **1 lần nhắc chủ động ở phút thứ 20** (ghi rõ hệ quả phí kiểm tra) trước khi hết hạn ở phút 30 (`CANCELLED_QUOTE_EXPIRED`). Khi khách duyệt, hệ thống kiểm tra & giữ `reserved_stock` linh kiện **ACID ngay trong `commerce_db`** (trả lỗi `INSUFFICIENT_STOCK` nếu thiếu linh kiện) -> mở `IN_PROGRESS` (mở rộng `SHOULD`: cho phép tạm dừng `WAITING_FOR_PARTS` kèm `resume_scheduled_at` khóa lịch quay lại). Khi sửa xong, thợ bắt buộc chụp **1–2 Ảnh Sau (+ ảnh linh kiện cũ đã tháo đặt cạnh thiết bị)** $\rightarrow$ chuyển **`PAYMENT_PENDING`** $\rightarrow$ khách thanh toán (`WALLET`/`VIETQR`, mở rộng `CASH`) $\rightarrow$ **`COMPLETED`** (trừ `physical_stock`, cấp Thẻ bảo hành điện tử; nếu thợ đã quá giờ kết thúc ca khi đang `BUSY` thì tự chuyển về **`OFF_SHIFT`**, ngược lại về `AVAILABLE`).

### 4.3. Luồng 3: Mua sắm Linh kiện Giao tận nhà (Trả trước)
1. Khách thêm biến thể vào giỏ -> checkout giữ `reserved_stock` **15 phút** (`payment_code` VietQR hạn **14 phút**), chỉ hỗ trợ thanh toán trả trước **`WALLET`/`VIETQR` (không COD)**; quá 15 phút chưa thanh toán, job tự hủy (`CANCELLED`) và nhả kho.
2. Khi chuyển `SHIPPING`, trừ `physical_stock` + `reserved_stock`. Giao thành công -> `DELIVERED` (`delivered_at`), tự `COMPLETED` sau 7 ngày (`UTC+7`) nếu không có khiếu nại mở. Giao thất bại -> trạng thái kết thúc độc lập **`DELIVERY_FAILED`** (nhập lại kho + hoàn tiền đúng túi).
3. Khách hủy trước `SHIPPING` (có lý do) -> nhả kho + hoàn đúng túi. Hàng lỗi sau nhận đi qua **Khiếu nại (`disputes`)** kèm ảnh -> Admin duyệt hoàn tiền đúng túi và chuyển đơn mua sang trạng thái kết thúc **`REFUNDED`**.

### 4.4. Luồng 4: Thanh toán Ví 2 túi, VietQR thật & Công nợ
1. Ví 2 túi tạo lười (`real_balance = 0`, `demo_balance = 0`); tiêu `demo_balance` trước rồi `real_balance` (hỗ trợ nút nạp đúng phần thiếu qua VietQR). Mọi thanh toán ghi `payment_allocations` để hoàn tiền đúng túi nguồn.
2. Webhook VietQR thật (payOS/SePay) đối soát đúng 1 lần qua `Idempotency-Key`; nếu webhook `PAID` đến trễ sau khi đơn tự hủy thì luôn hoàn về `real_balance` (`LATE_PAYMENT_REFUND`, không giữ kho, không tính doanh thu).
3. Với `CASH` (`SHOULD` — chỉ cho Đơn dịch vụ): thợ xác nhận thu -> khách xác nhận -> Admin đối soát (khách không xác nhận quá hạn chuyển hàng chờ Admin); hoàn tiền khiếu nại đơn đã trả `CASH` cộng về **`real_balance`**. Khi khách từ chối báo giá chi tiết, hết hạn báo giá, hủy sau `ON_THE_WAY` hoặc no-show mà ví `0 đ` -> ghi `customer_debts` chặn đơn mới tới khi thanh toán dứt điểm.

---

### 4.5. Chi tiết các chu trình trạng thái (State Machines)

* **Đơn dịch vụ (`ServiceOrderStatus`):**
  * *Luồng chính:* `PENDING_CONFIRM` $\rightarrow$ `SEARCHING_STAFF` (30p hết thợ $\rightarrow$ `EXPIRED_NO_STAFF`) $\rightarrow$ `STAFF_ASSIGNED` *(cạnh nhả đơn: $\rightarrow$ `SEARCHING_STAFF`)* $\rightarrow$ `ON_THE_WAY` *(thợ bấm Đã tới cửa $\rightarrow$ ghi `arrived_at_door_at`, bắn `STAFF_AT_DOOR`)* $\rightarrow$ nhập PIN 4 số $\rightarrow$ `ARRIVED_SURVEY` $\rightarrow$ `DETAIL_QUOTE_PENDING` $\rightarrow$ `IN_PROGRESS` *(mở rộng `SHOULD`: $\leftrightarrow$ `WAITING_FOR_PARTS` kèm `resume_scheduled_at`)* $\rightarrow$ **Chụp Ảnh Sau** $\rightarrow$ `PAYMENT_PENDING` $\rightarrow$ **`COMPLETED`**.
  * *Nhánh kết thúc & ngoại lệ:*
    * `CANCELLED_BY_CUSTOMER`: miễn phí từ `PENDING_CONFIRM` đến `STAFF_ASSIGNED`; sau `ON_THE_WAY` (trước `ARRIVED_SURVEY`) thu phí bù đi lại (`travel_compensation_fee`); **từ `IN_PROGRESS`/`WAITING_FOR_PARTS` trở đi khóa tự hủy trực tiếp**, chuyển yêu cầu sang Admin xử lý qua `disputes` (nhả `reserved_stock`, quyết định phần công đã làm).
    * `CANCELLED_REJECTED_DETAIL_QUOTE`: thu phí kiểm tra cơ bản (hoặc ghi nợ).
    * `CANCELLED_QUOTE_EXPIRED`: quá 30p khách không duyệt báo giá (đã nhắc chủ động ở phút 20) $\rightarrow$ thu phí kiểm tra (hoặc ghi nợ) và giải phóng thợ.
    * `CANCELLED_NO_SHOW`: khách vắng từ 15p tính từ `arrived_at_door_at` (**tạm dừng cộng thời gian trong mọi khoảng khóa PIN `PIN_LOCKED`**; nếu đơn từng bị `PIN_LOCKED` thì chuyển Admin đối soát trước khi ghi nợ) $\rightarrow$ ghi phí bù đi lại cho thợ, tạo nợ nếu ví `0 đ`.
  * *Luồng Claim Bảo hành (`SHOULD`):* Từ Thẻ bảo hành còn hạn (`now <= warranty_expires_at`), khách tạo đơn dịch vụ mới gắn `warranty_of_order_id` (`is_warranty = true`), miễn phí kiểm tra và miễn công khắc phục lỗi cũ.
* **Đơn mua hàng (`PurchaseOrderStatus`):**
  `PENDING_PAYMENT` (quá 15p $\rightarrow$ `CANCELLED`) $\rightarrow$ `CONFIRMED` $\rightarrow$ `SHIPPING` $\rightarrow$ `DELIVERED` $\rightarrow$ `COMPLETED` (xác nhận hoặc tự động sau 7 ngày).
  * *Hai trạng thái kết thúc độc lập:* **`DELIVERY_FAILED`** (giao thất bại: nhập kho + hoàn tiền đúng túi, **không** chuyển `COMPLETED`) và **`REFUNDED`** (từ `DELIVERED`/`COMPLETED` sau khi Admin duyệt khiếu nại hoàn tiền).
* **Trạng thái thợ (`StaffStatus` tại `commerce_db`):**
  `OFF_SHIFT` $\rightarrow$ (Check-in Selfie) $\rightarrow$ `AVAILABLE` $\rightarrow$ `BUSY` (khi nhận `ASAP`, hoặc khi bấm `ON_THE_WAY` cho `SCHEDULED`). Khi đóng đơn (hoặc chuyển `WAITING_FOR_PARTS`), hệ thống kiểm tra giờ ca hiện tại: nếu đã quá giờ kết thúc ca (và không có ca kế tiếp đã check-in) thì tự về **`OFF_SHIFT`**, ngược lại về `AVAILABLE`.
* **Offboarding thợ (`TERMINATED`):**
  * **Chặn chuyển `TERMINATED`** nếu thợ đang có đơn ở bất kỳ trạng thái hiện trường/giao dịch đang diễn ra nào: **`ON_THE_WAY`, `ARRIVED_SURVEY`, `DETAIL_QUOTE_PENDING`, `IN_PROGRESS`, `PAYMENT_PENDING`** (buộc hoàn tất hoặc Admin xử lý thủ công trước).
  * **Tự động giải phóng** khi chuyển `TERMINATED`: xóa ảnh Selfie, thu hồi toàn bộ Refresh Token, `CANCELLED` mọi `order_offers` đang `PENDING` (nối thật ở S4), tự động giải phóng các đơn **`STAFF_ASSIGNED`** (chưa xuất phát) và đơn `SCHEDULED` tương lai (`SHOULD`) về `SEARCHING_STAFF` chào lại thợ khác (kèm thông báo cho khách); nếu có đơn `WAITING_FOR_PARTS` (`SHOULD`) thì gắn cờ yêu cầu Admin chỉ định thợ thay thế.
* **Phiếu báo giá (`QuoteStatus`):** `DRAFT` $\rightarrow$ `PENDING_APPROVAL` $\rightarrow$ `APPROVED` | `REJECTED` | `EXPIRED`.
* **Chào đơn (`OrderOfferStatus`):** `PENDING` $\rightarrow$ `ACCEPTED` | `REJECTED` | `EXPIRED` | `CANCELLED`.
* **Khiếu nại (`DisputeStatus`):** `OPEN` $\rightarrow$ `INVESTIGATING` $\rightarrow$ `RESOLVED` | `REJECTED`.

---

## 5. Logic Dữ liệu: Kho 2 lớp, Ví 2 túi, Báo giá & Doanh thu

### 5.1. Thông số vận hành & Quy tắc ca trực

| Thành phần | Quy tắc chuẩn hóa & Thông số mặc định |
| :--- | :--- |
| **5 khung ca 24/7 (`UTC+7`)** | `06:00–11:00`, `11:00–14:00`, `14:00–18:00`, `18:00–22:00`, `22:00–06:00` (qua `00:00`: `TimeSlotUtils` cộng 1 ngày cho `shiftEnd`). Check-in Selfie mở sớm `15 phút`, **1 lần/chuỗi ca liền kề** trong ngày. |
| **Kiểm tra phủ ca (`shifts/covering`)** | `GET /internal/shifts/covering?start=&end=` kiểm tra 1 ca đơn hoặc chuỗi ca liên tiếp phủ trọn khoảng `[start, end]`, phục vụ cả `ASAP` (xử lý hết ca khi `BUSY`) và `SCHEDULED` (`SHOULD`, kèm đệm `30p/45p`). |
| **Chào đơn & Ngoại lệ** | `order_offers` bền vững: timeout `90 giây`/thợ, job quét `5–10s`, cửa sổ tìm thợ `30 phút`; sai PIN `5 lần` khóa `15 phút`; đồng hồ no-show `15 phút` tính từ `arrived_at_door_at` (server timestamp, **tạm dừng và cộng bù trong khoảng khóa PIN**; đơn từng `PIN_LOCKED` phải qua Admin đối soát); nhắc duyệt báo giá ở phút `20`, hết hạn ở phút `30`. |
| **Đồng bộ AI & Embedding** | `POST /internal/ai/sync-catalog` chạy bất đồng bộ theo lô, dùng `SHA-256 content_hash` để chỉ gọi `gemini-embedding-001` (`768d` + L2-normalize) khi nội dung thay đổi; dữ liệu Crawler cách ly hoàn toàn khỏi system prompt. |

### 5.2. Công thức Kho 2 lớp, Ví 2 túi, Báo giá & Doanh thu

* **Kho hàng 2 lớp (`commerce_db` — ACID dùng chung cho mua hàng & linh kiện dịch vụ):**
  $$\text{available\_stock} = \text{physical\_stock} - \text{reserved\_stock} \ge 0$$
* **Ví 2 túi & Phân bổ nguồn (`payment_db`):**
  $$\text{demo\_part} = \min(\text{amount},\; \text{demo\_balance}), \quad \text{real\_part} = \text{amount} - \text{demo\_part}$$
  *(Mọi thanh toán lưu vào `payment_allocations`; hoàn tiền trả về đúng túi nguồn; hoàn tiền đơn dịch vụ đã trả `CASH` cộng vào `real_balance`.)*
* **Báo giá dịch vụ công bằng (`BIGINT` VND):**
  * Khi khách **đồng ý sửa (`APPROVED`)**: $\text{Tổng thanh toán} = \sum (\text{Đơn giá niêm yết}_i \times \text{Số lượng}_i)$ *(miễn phí kiểm tra cơ bản)*.
  * Khi khách **từ chối sửa (`CANCELLED_REJECTED_DETAIL_QUOTE`)** hoặc **hết hạn báo giá (`CANCELLED_QUOTE_EXPIRED`)**: $\text{Tổng thanh toán} = \text{Phí kiểm tra cơ bản (inspection\_fee)}$.
* **Doanh thu thực thu ghi nhận khi sử dụng (Real-Money Recognized Revenue — `Asia/Ho_Chi_Minh`):**
  $$\text{Doanh thu thực thu} = \sum \text{Thanh toán REAL\_PAYMENT đã ghi nhận trong kỳ} - \sum \text{Hoàn tiền nguồn REAL\_PAYMENT phát sinh trong kỳ}$$
  *Giải thích kế toán:* Tiền khách nạp vào ví (`TOPUP_VIETQR`) và tiền Admin cấp (`ADMIN_CREDIT`) là số dư trả trước / khoản phải trả, **không** tính là doanh thu khi nạp. Doanh thu chỉ được ghi nhận tại thời điểm tiền thật được tiêu cho đơn hàng (`real_balance` chi trả đơn, thanh toán trực tiếp qua VietQR đã đối soát, hoặc `CASH` đã đối soát Admin), và loại trừ hoàn toàn `LATE_PAYMENT_REFUND`.

### 5.3. Xếp hạng thợ & Xác thực giá AI
* **Điểm sao hiệu chỉnh:** $\text{effective\_rating} = 4.5$ nếu $\text{total\_reviews} < 3$, ngược lại bằng $\text{avg\_rating}$.
* **Thứ tự xếp hạng:** *(0 — `COULD`: `preferred_staff_id` Thợ Ruột 90s đầu)* $\rightarrow$ (1) cùng khu vực `service_zones` (dự phòng `ward_adjacency`) $\rightarrow$ (2) `effective_rating` giảm dần $\rightarrow$ (3) số đơn trong ngày (`UTC+7`) tăng dần.
* **AI chống bịa giá:** LLM chỉ chọn `item_id` từ tri thức đã đồng bộ; trước khi phát `event: action_card`, `ai-assistant-service` bắt buộc gọi `POST /internal/catalog/verify-items` sang `commerce-service` để lọc `available_stock > 0` và lấy `title`/`price` thật.

---

## 6. Kiến trúc hệ sinh thái & Giao tiếp nội bộ

Hệ thống triển khai bằng Docker Compose trên **1 VPS 4 GB RAM** (ngân sách RAM thực tế dự kiến **~2,34 GB**, đo `docker stats` từ Sprint 2) gồm 5 dịch vụ và 4 database PostgreSQL tách quyền logic:

1. **Nginx Reverse Proxy (`:80/:443`):** Cổng public duy nhất; bảo vệ `/uploads/**` qua `auth_request` / `X-Accel-Redirect`, chặn `/internal/**`, tắt buffering (`proxy_buffering off;`) cho `/api/v1/ai/`.
2. **`api-gateway` (`:8080`, WebFlux):** Verify JWT, tẩy `X-User-*`, **gắn `X-Internal-Token` cho mọi request chuyển tiếp**, chặn `/internal/**`, rate limit AI, gắn `traceId`, route SSE.
3. **`user-staff-service` (`:8081` $\rightarrow$ `user_db`):** Danh tính, Consent, CCCD mã hóa + HMAC, địa bàn Hà Nội, 5 ca, Check-in Selfie, Offboarding, `shifts/covering`, `user_audit_logs`.
4. **`commerce-service` (`:8082` $\rightarrow$ `commerce_db`):** Coarse-grained Domain Service (Catalog, Kho 2 lớp ACID, Import `.xlsx`, Đơn mua trả trước, `staff_dispatch_profiles` Local Projection, Điều phối, Đơn dịch vụ, Hậu mãi, FCM, `commerce_audit_logs`).
5. **`payment-service` (`:8083` $\rightarrow$ `payment_db`):** Nguồn sự thật dòng tiền độc lập (Ví 2 túi, `payment_allocations`, VietQR 14p + webhook thật, `LATE_PAYMENT_REFUND`, Doanh thu ghi nhận khi sử dụng, `payment_audit_logs`; mở rộng `SHOULD`: `CASH` 3 bước & `unmatched_bank_transfers`).
6. **`ai-assistant-service` (`:8090` $\rightarrow$ `ai_db` `pgvector`):** Python FastAPI siêu nhẹ (~160 MB, không ONNX); `sync-catalog` theo lô `content_hash`, Crawler, RAG Safety-First/60s + Vision + SSE.

**Ma trận sự kiện thông báo lõi (FCM + In-App):** `ORDER_OFFER_SENT`, `STAFF_ASSIGNED`, `STAFF_ON_THE_WAY`, **`STAFF_AT_DOOR`** *(đứng ngoài cửa, bắt đầu đồng hồ no-show — tách biệt với `ARRIVED_SURVEY`)*, `DETAIL_QUOTE_CREATED`, `DETAIL_QUOTE_REMINDER` *(nhắc phút 20)*, `DETAIL_QUOTE_DECIDED`, `PAYMENT_CONFIRMED`, `ORDER_CANCELLED_OR_EXPIRED`, `PURCHASE_ORDER_STATUS_CHANGED`, `DISPUTE_UPDATED`, `PIN_LOCKED` *(và mở rộng `SHOULD`: `ORDER_MESSAGE_RECEIVED`, `WAITING_FOR_PARTS`, `STAFF_CHECKIN_REMINDER`)*.

---

## 7. Quyền riêng tư, Bảo mật và An toàn dữ liệu

1. **Đồng ý thu thập dữ liệu (`Consent`) & Chính sách lưu giữ phân tầng:** Màn hình consent riêng (không tick sẵn) lưu `policy_version`, `accepted_at`, `revoked_at`, công bố rõ phạm vi và thời hạn lưu giữ riêng biệt: (a) **Tọa độ 1 lần (`arrived_lat`/`arrived_lng`) và ảnh Check-in Selfie đầu ca** lưu tối đa **90 ngày** sau khi đơn/ca kết thúc (hoặc đến khi đóng tranh chấp nếu kéo dài quá 90 ngày); (b) **Ảnh hiện trường nghiệm thu (Ảnh Trước/Sau và ảnh linh kiện cũ/mới)** lưu theo **`max(90 ngày, warranty_expires_at)`** (hoặc đến khi đóng tranh chấp/bảo hành đang mở) để bảo toàn bằng chứng cho các đơn bảo hành dài hơn 90 ngày, sau đó job định kỳ tự động xóa/ẩn danh `[Đối chiếu số hiệu văn bản trên vbpl.vn trước khi nộp báo cáo]`.
2. **Bảo vệ CCCD & Quy trình Offboarding thợ nghỉ việc:** Số CCCD lưu `cccd_encrypted` + `cccd_hmac` (`UNIQUE`), che ký tự khi hiển thị; ảnh CCCD lưu ở vùng tạm riêng mã hóa ngoài `/uploads` và ngoài backup, tự xóa sau khi duyệt/từ chối hoặc tối đa 7 ngày; mọi thao tác ghi `user_audit_logs`. Khi thợ nghỉ việc (`TERMINATED`), chặn nếu đang có đơn `ON_THE_WAY`/`ARRIVED_SURVEY`/`DETAIL_QUOTE_PENDING`/`IN_PROGRESS`/`PAYMENT_PENDING`; tự động xóa ảnh Selfie, thu hồi toàn bộ Refresh Token, hủy mọi `order_offers` đang `PENDING` và đẩy lại đơn `STAFF_ASSIGNED`/`SCHEDULED` về `SEARCHING_STAFF`.
3. **Quyền được xóa dữ liệu (Right to Erasure):** Cho phép người dùng yêu cầu xóa/ẩn danh thông tin cá nhân và thu hồi toàn bộ Refresh Token, chỉ giữ sổ giao dịch kế toán ở dạng ẩn danh; thu hồi consent tự động ngắt quyền nhận đơn của thợ `[Đối chiếu số hiệu văn bản trên vbpl.vn trước khi nộp báo cáo]`.
4. **Chống bypass Gateway & Cô lập mạng:** Production chỉ mở cổng `80/443`; chặn `/internal/**` tại Nginx & Gateway; `api-gateway` gắn `X-Internal-Token` cho **mọi request** chuyển tiếp vào các service, service từ chối mọi request thiếu token hợp lệ.
5. **Xóa EXIF phía Server & Bảo vệ tệp ảnh (`/uploads/**`):** Không tin cậy việc xóa EXIF ở client; `ImageSanitizer` phía server bắt buộc **decode & re-encode** ảnh (loại bỏ hoàn toàn EXIF/payload ẩn), kiểm magic bytes (`JPG`/`PNG`/`WEBP`, cấm `.SVG`/`.HTML`), đổi tên `UUID`; `/uploads/**` phục vụ qua Nginx `auth_request`/`X-Accel-Redirect`.
6. **Toàn vẹn dòng tiền & Định vị pháp lý ví nội bộ:** Ràng buộc DB `CHECK (real_balance >= 0)` và `CHECK (demo_balance >= 0)`, `SELECT ... FOR UPDATE`, `Idempotency-Key`, `payment_allocations`; ví nội bộ không hỗ trợ rút tiền ngân hàng (định hướng thương mại hóa sang mô hình *Closed-loop Credit* chỉ tiêu trực tiếp trên dịch vụ của doanh nghiệp) `[Đối chiếu số hiệu văn bản trên vbpl.vn trước khi nộp báo cáo]`.
7. **Bảo mật AI & Chống XSS:** Lọc bỏ toàn bộ PII trước khi gọi Google Gemini, hiển thị rõ thông báo gửi câu hỏi/ảnh tới nhà cung cấp AI nước ngoài, cách ly dữ liệu Crawler như dữ liệu thô để chống prompt injection, giới hạn tần suất theo user, xóa log tương tác AI sau 90 ngày và render Markdown an toàn bằng `react-markdown`.
8. **Nhật ký quản trị bất biến (Immutable Audit Logs) & Sao lưu:** Mỗi service Java ghi bảng `*_audit_logs` append-only trong cùng transaction nghiệp vụ; sao lưu mã hóa 4 DB bằng `pg_dump`/`pg_restore` định kỳ (loại trừ vùng tạm ảnh CCCD, lưu tách khóa mã hóa) và kiểm thử phục hồi trên staging.
