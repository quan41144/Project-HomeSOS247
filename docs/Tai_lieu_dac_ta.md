# TÀI LIỆU ĐẶC TẢ DỰ ÁN: HOMESOS 247

- **Phiên bản:** v2.4 (Solo Microservices — Nguồn gốc duy nhất / Single Source of Truth; xuất `.docx` bằng `pandoc`)
- **Ngày cập nhật:** 21/12/2026
- **Người thực hiện:** Nguyễn Đức Hồng Quân (Solo Developer)
- **Phạm vi thiết bị:** Tivi (`TV`), Điều hòa (`AIR_CONDITIONER`), Máy giặt (`WASHING_MACHINE`), Tủ lạnh (`FRIDGE`), Cửa cuốn (`ROLLING_DOOR`)
- **Quy ước kỹ thuật:** Tiền tệ dùng số nguyên `BIGINT` (VND); thời điểm lưu `TIMESTAMPTZ` (UTC), mọi mốc ngày/ca/tháng tính theo `Asia/Ho_Chi_Minh` (UTC+7).

---

## 1. Tổng quan dự án

HomeSOS 247 là hệ thống kết nối hộ gia đình với kỹ thuật viên cho dịch vụ lắp đặt, bảo dưỡng, sửa chữa 24/7 và bán linh kiện giao tận nhà cho 5 nhóm đồ điện tử gia dụng, tích hợp Trợ lý AI tư vấn. Hệ thống gồm ứng dụng Android (`.apk` đóng gói bằng Capacitor) cho khách hàng và kỹ thuật viên, cùng Web Admin (PC) cho quản trị viên.

Kiến trúc áp dụng Polyglot Microservices (5 dịch vụ / 4 PostgreSQL DB) gồm Java 21 (Spring Boot 4.1.x + Spring Cloud 2025.1.2+ WebFlux) và Python 3.12 (FastAPI, không dùng nhận diện khuôn mặt ONNX/InsightFace) để chạy trong giới hạn 1 VPS 4 GB RAM.

**Hành trình tổng thể của khách hàng:**
`Hỏi AI (An toàn điện & Tự kiểm tra 60s)` -> `Đặt thợ ASAP / Mua linh kiện` -> `Xác minh PIN & Duyệt báo giá` -> `Ảnh Sau & Thanh toán` -> `Đánh giá & Bảo hành`

**Phạm vi ngoài đề tài (Out of Scope):**
- Không tính lương hay chi trả thu nhập tự động cho kỹ thuật viên (chỉ lưu lịch sử ca trực và số đơn hoàn thành).
- Không dùng nhận diện khuôn mặt sinh trắc học / Liveness và không theo dõi GPS liên tục.
- Không tích hợp SMS OTP xác minh số điện thoại (ràng buộc `phone_number` duy nhất ở DB và chấp nhận giới hạn ở bản đồ án).
- Không tích hợp đơn vị vận chuyển ngoài (`shipping-service`), không làm COD cho đơn mua và không hỗ trợ rút tiền từ ví nội bộ ra ngân hàng thật.
- Không làm tổng đài ẩn số VoIP, phụ phí ca đêm động, Sổ Y Bạ Thiết Bị và phát hành đại trà trên Play Store.

**Lộ trình thực hiện (Solo — 8 Sprint / 40 ngày làm việc / 29 task):**
- Khối `MUST`: 21 task / 63 điểm (75,9% điểm thường) bám đường chạy chính: Chat AI (tri thức seed + danh mục thật) -> đặt `ASAP` -> PIN 4 số -> báo giá miễn phí kiểm tra khi sửa -> ảnh Sau -> thanh toán Ví/VietQR -> đánh giá -> Web Admin 3 màn hình.
- Khối `SHOULD` / `COULD`: 7 task độc lập / 20 điểm (24,1% điểm thường) đặt vào ngày thứ 5 của Sprint 2–7 và đệm Sprint 8, tạo **6 ngày đệm thật trước Tết + 3 ngày đệm/demo sau Tết = 9 ngày**.
- Các mốc lịch (tính từ Ngày 1 = `14/12/2026`, nghỉ `01/01/2027` và Tết `04/02–10/02/2027`): Task 5 (Ngày 7–8) là mốc đo tốc độ thật (nếu mất 4 ngày thay vì 2 ngày thì cắt ngay `SHOULD`/`COULD`); E2E lần 1 & Feature Freeze `MUST` vào Ngày 31 (`26/01/2027`); phát hành bản cuối trước Tết vào Ngày 36–37 (`02–03/02/2027`, sẵn sàng hạn chính `10/02/2027`); đệm sau Tết & Demo vào Ngày 38–40 (`11–15/02/2027`).

---

## 2. Năm Miền chức năng cốt lõi

### 2.1. Tài khoản, Pháp lý & 5 Ca trực 24/7 (`user-staff-service`)
- **[MUST]** Đăng ký/đăng nhập JWT (Access ngắn hạn + Refresh Token xoay vòng lưu băm), mật khẩu băm BCrypt, ràng buộc `phone_number` duy nhất. Tài khoản `ADMIN` đầu tiên tạo qua Flyway không chứa mật khẩu, nạp từ `INITIAL_ADMIN_PASSWORD` khi boot lần đầu và bắt buộc đổi mật khẩu.
- **[MUST]** Màn hình Consent riêng (không chọn sẵn) lưu `policy_version`, `accepted_at`, `revoked_at` cho CCCD, ảnh Check-in Selfie, tọa độ 1 lần khi bấm Đã tới cửa (lưu 90 ngày) và ảnh hiện trường nghiệm thu (lưu theo `max(90 ngày, warranty_expires_at)`). Hỗ trợ yêu cầu xóa/ẩn danh hóa dữ liệu cá nhân.
- **[MUST]** Lưu `cccd_encrypted` + `cccd_hmac` (`UNIQUE`); mặc định che số CCCD khi hiển thị; ảnh CCCD lưu tạm ở vùng riêng mã hóa ngoài `/uploads` và ngoài backup, tự xóa sau duyệt/từ chối hoặc tối đa 7 ngày.
- **[MUST]** Dữ liệu Phường/Xã Hà Nội 2 cấp (`wards`, `service_zones`), sổ đa địa chỉ khách hàng (có nhãn phụ quận cũ); 5 ca cố định 24/7 (`06–11`, `11–14`, `14–18`, `18–22`, `22–06`) với **Check-in Selfie 1 lần cho chuỗi ca liền kề** (mục đích làm bằng chứng trực quan hậu kiểm cho Admin, không phải xác thực danh tính tự động); API `GET /internal/shifts/covering?start=&end=`; khóa tài khoản thợ cơ bản bằng `is_active = false` kèm thu hồi Refresh Token.
- **[SHOULD]** Offboarding tự động (`TERMINATED`) chặn đơn đang hoạt động và hủy hàng loạt `order_offers`/đơn tương lai; bảng phường liền kề `ward_adjacency`.
- **[COULD]** Màn hình lịch sử Consent, quản lý phiên đăng nhập và tổng hợp ca tháng.

### 2.2. Catalog, Kho 2 lớp & Bán hàng (`commerce-service` — Phần 1)
- **[MUST]** CRUD thiết bị biến thể (hãng, công suất, chỉ số tiết kiệm điện), linh kiện và dịch vụ (`estimated_minutes`, `warranty_months`, `inspection_fee`, `travel_compensation_fee`).
- **[MUST]** Kho 2 lớp ACID (`physical_stock`, `reserved_stock`, `available_stock >= 0`) dùng chung cho cả đơn mua hàng và linh kiện trong phiếu báo giá sửa chữa, kèm nhật ký `inventory_logs`.
- **[MUST]** Import `.xlsx` 2 bước (Dry-run -> Confirm upsert theo `SKU`, lưu `import_batches`) sử dụng **Apache POI chế độ streaming** (giới hạn `<= 2 MB` / `2.000` dòng) để tránh tràn heap `-Xmx224m`.
- **[MUST]** Giỏ hàng DB, giữ `reserved_stock` 15 phút (tự hủy và nhả kho nếu quá hạn), **Đơn mua giao tận nhà chỉ nhận thanh toán trả trước (`WALLET` / `VIETQR`, không COD)**, các trạng thái kết thúc độc lập `DELIVERY_FAILED` và `REFUNDED`.

### 2.3. Điều phối 24/7, Hiện trường & Hậu mãi (`commerce-service` — Phần 2)
- **[MUST]** Hạ tầng FCM (`device_tokens`) + `in_app_notifications`; điều phối `ASAP` trong cùng `service_zones` qua hàng đợi bền vững `order_offers` (90 giây/thợ, tối đa 30 phút), khóa 1-1 nguyên tử, thợ nhả đơn và xử lý hết ca khi đang `BUSY`.
- **[MUST]** Đơn dịch vụ vào thẳng `SEARCHING_STAFF` khi khách xác nhận đặt (bỏ `PENDING_CONFIRM` và `BASIC_QUOTE_PENDING`); mốc Đã tới cửa (`STAFF_AT_DOOR` ghi `arrived_at_door_at` phía server + tọa độ 1 lần `arrived_lat`/`arrived_lng` + ảnh trước cửa); mã PIN 4 số (sai 5 lần khóa 15 phút + `PIN_LOCKED`) mở `ARRIVED_SURVEY`.
- **[MUST]** Phiếu báo giá chi tiết (**miễn phí kiểm tra nếu khách đồng ý sửa**, nhắc ở phút 20 trước khi hết hạn phút 30), giữ kho linh kiện ACID, chụp **Ảnh Sau (+ linh kiện cũ/mới) trước `PAYMENT_PENDING`**, thanh toán Ví/VietQR và ghi nợ `customer_debts` chặn đơn mới. Nếu đơn từng phát sinh `PIN_LOCKED`, chặn ghi nợ `CANCELLED_NO_SHOW` tự động và chuyển hàng chờ Admin duyệt thủ công.
- **[MUST]** Đánh giá 1–5 sao trong 7 ngày + Thẻ khen ngợi, Thẻ bảo hành điện tử, Khiếu nại (`disputes`) hỗ trợ hoàn toàn phần hoặc một phần về đúng túi, và **1 bảng `audit_logs` gọn** ghi 4 thao tác nhạy cảm nhất (xem CCCD, `ADMIN_CREDIT`, phân xử khiếu nại, khóa tài khoản).
- **[MUST]** Web Admin tinh gọn còn **3 màn hình lõi**: (1) Nhân sự/CCCD & ảnh Check-in, (2) Danh mục/Kho/Import `.xlsx` & cập nhật Đơn mua, (3) Dashboard doanh thu 2 dòng, Khiếu nại, `ADMIN_CREDIT`, `unmatched_bank_transfers` & `audit_logs`.
- **[SHOULD]** Điều phối `SCHEDULED` (hẹn giờ, đệm 30/45 phút), In-App Chat nhẹ (`order_messages` + Quick Replies + nút `tel:`), `WAITING_FOR_PARTS` (lưu `resume_scheduled_at`) & Claim Bảo hành (`warranty_of_order_id`).
- **[COULD]** Đặt hộ Bố Mẹ (`contact_name`/`contact_phone` + chia sẻ Thẻ thợ & PIN) và Chọn lại Thợ Ruột (`preferred_staff_id`).

### 2.4. Thanh toán & Doanh thu (`payment-service`)
- **[MUST]** Ví 2 túi khởi tạo lười (`real_balance >= 0`, `demo_balance >= 0`), trừ `demo_balance` trước rồi `real_balance`, sổ cái `wallet_transactions` append-only, `payment_allocations`, `SELECT ... FOR UPDATE`, `Idempotency-Key` cho lệnh gọi liên dịch vụ, `ADMIN_CREDIT` vào `demo_balance`.
- **[MUST]** VietQR (`payment_code` hạn 14 phút < giữ kho 15 phút) + webhook ngân hàng thật (payOS/SePay), **chống trùng theo `provider_tx_id` (`UNIQUE`)** của nhà cung cấp; bảng **`unmatched_bank_transfers` tối thiểu** ghi nhận chuyển khoản sai tiền/nội dung để không mất dấu dòng tiền thật; thanh toán trễ hoàn `real_balance` (`LATE_PAYMENT_REFUND`); nạp phần thiếu.
- **[MUST]** Thống kê Dashboard hiển thị **2 dòng tách biệt**: (1) Doanh thu thực thu ghi nhận khi sử dụng (`REAL_PAYMENT`) và (2) Giá trị đơn thanh toán bằng số dư demo (`DEMO_CREDIT`).
- **[SHOULD]** Luồng `CASH` 3 bước (**chỉ áp dụng cho Đơn dịch vụ**, hoàn tiền khiếu nại vào `real_balance`).

### 2.5. Trợ lý AI Tư vấn (`ai-assistant-service`)
- **[MUST]** Dịch vụ Python FastAPI (dưới 200 MB RAM, không ONNX) nạp **bộ tri thức kỹ thuật seed sẵn cho 5 nhóm thiết bị** và nhận `POST /internal/ai/sync-catalog` chạy **bất đồng bộ theo lô** theo `SHA-256 content_hash` (chỉ gọi `gemini-embedding-001` 768d + L2-normalize cho dòng thay đổi).
- **[MUST]** Endpoint `POST /api/v1/ai/chat` (SSE + Vision đọc ảnh lỗi, rate limit, thông báo gửi dữ liệu ra nước ngoài, lọc PII, fallback `mock` khi lỗi 429) với Prompt 2 lớp: (1) Safety-First (cảnh báo ngắt cầu dao ngay dòng đầu nếu có mùi khét/rò điện) và (2) Tự kiểm tra miễn phí 60 giây trước khi khuyên gọi thợ. Xác thực tồn kho (`available_stock > 0`) và giá thật qua `POST /internal/catalog/verify-items` trước khi phát `action_card`.
- **[SHOULD]** Crawler web tự động (cách ly dữ liệu thô chống prompt injection) và tab quản trị chunk AI trên Web Admin.

---

## 3. Vai trò người dùng, Xác thực và Phân quyền

### 3.1. Xác thực & Bảo vệ cổng nội bộ
- **JWT & Refresh Token:** Access Token ngắn hạn + Refresh Token xoay vòng lưu băm trong `refresh_tokens`; đổi mật khẩu, khóa tài khoản hoặc yêu cầu xóa dữ liệu sẽ thu hồi toàn bộ Refresh Token.
- **Chống bypass Gateway:** `api-gateway` verify JWT, xóa mọi header `X-User-*` giả do client gửi rồi ghi đè từ token, đồng thời **gắn `X-Internal-Token` cho mọi request chuyển tiếp vào các service**. Các service trả `403` cho mọi request thiếu `X-Internal-Token` hợp lệ; Nginx và Gateway chặn `/internal/**` từ ngoài Internet.

### 3.2. Ma trận phân quyền (Authorization)
*Mọi quyền kiểm tra trực tiếp ở tầng API. Đơn mua chỉ nhận `WALLET`/`VIETQR` trả trước; `CASH` (`SHOULD`) chỉ áp dụng cho Đơn dịch vụ.*

| Nghiệp vụ / Chức năng | Khách hàng (`CUSTOMER`) | Kỹ thuật viên (`STAFF`) | Quản trị (`ADMIN`) |
| :--- | :--- | :--- | :--- |
| Đăng ký, đăng nhập, Refresh Token & `device_tokens` | Của mình | Của mình | Cấp / khóa tài khoản |
| Consent (`policy_version`) & Yêu cầu xóa dữ liệu | Của mình | Của mình | Xem & xử lý xóa |
| Xem số CCCD đầy đủ (`cccd_encrypted` + `cccd_hmac`) | Bị chặn (`403`) | Chỉ xem dạng che | Duyệt & xem đầy đủ (ghi audit) |
| Thẻ xác minh thợ (`StaffVerifyDto`) | Khi được ghép đơn | Của mình | Toàn bộ |
| Sổ đa địa chỉ Phường/Xã Hà Nội | Của mình | — | Xem theo đơn |
| 5 ca trực 24/7 & Check-in Selfie hậu kiểm | — | Của mình | Xem ảnh & lịch ca |
| Tra cứu sản phẩm, dịch vụ, bảng giá & tồn khả dụng | Công khai | Có | Có |
| CRUD danh mục, Kho 2 lớp & Import `.xlsx` streaming | — | — | Có |
| Giỏ hàng & Đơn mua trả trước (`WALLET`/`VIETQR`, không COD) | Đơn của mình | — | Cập nhật `SHIPPING`/`DELIVERED`/`DELIVERY_FAILED` |
| Ví 2 túi (`WALLET`), VietQR & `ADMIN_CREDIT` | Nạp & xem của mình | — | Cộng `demo_balance`, đối soát `unmatched_bank_transfers` |
| Thanh toán `CASH` 3 bước (`SHOULD` — chỉ cho Đơn dịch vụ) | Xác nhận đã trả | Xác nhận đã thu | Đối soát `CASH` |
| Đặt lịch `ASAP` (`SCHEDULED` `SHOULD`), Đã tới cửa & PIN 4 số | Tạo đơn & cấp PIN | Nhận/nhả đơn, bấm Đã tới cửa, nhập PIN | Giám sát / duyệt no-show khi từng khóa PIN |
| Phiếu báo giá chi tiết, Ảnh Sau & Nợ phí | Duyệt/từ chối, trả nợ | Lập phiếu, chụp ảnh Sau | Xem & xử lý hủy giữa chừng |
| In-App Chat, `WAITING_FOR_PARTS`, Claim Bảo hành (`SHOULD`) | Đơn của mình | Đơn đang nhận | Xem khi phân xử tranh chấp |
| Đánh giá 1–5 sao, Thẻ khen ngợi & Khiếu nại (`disputes`) | Đơn của mình | Phản hồi khiếu nại | Phân xử & hoàn tiền toàn/một phần |
| Chat AI (SSE + Vision) | Chat AI (rate limit) | — | Quản trị chunk/Crawler (`SHOULD`) |
| Bảng `audit_logs` gọn & Dashboard doanh thu 2 dòng | — | — | Toàn quyền |

---

## 4. Bốn luồng nghiệp vụ chính & Chu trình trạng thái

### 4.1. Luồng 1: Tư vấn AI (`Safety-First` & Tự kiểm tra 60s)
1. Hệ thống nạp sẵn bộ tri thức kỹ thuật seed cho 5 nhóm thiết bị vào `ai_knowledge`; mỗi khi Admin Import `.xlsx` hoặc CRUD danh mục, `commerce-service` gọi `POST /internal/ai/sync-catalog` chạy bất đồng bộ theo lô, chỉ re-embed các dòng có `SHA-256 content_hash` thay đổi bằng `gemini-embedding-001` (768d, L2-normalize).
2. Màn hình Chat AI hiển thị rõ thông báo gửi câu hỏi/ảnh tới Google Gemini (ra nước ngoài) và lọc bỏ PII trước khi gọi LLM.
3. `ai-assistant-service` truy vấn `pgvector`, gọi `POST /internal/catalog/verify-items` sang `commerce-service` để lọc `available_stock > 0` và lấy giá thật hiện hành, rồi stream SSE 4 phần: (1) Cảnh báo an toàn điện & Tự kiểm tra miễn phí 60 giây, (2) Chẩn đoán nguyên nhân, (3) Đề xuất & Báo giá thật, (4) Thẻ `action_card` dẫn thẳng tới Đặt thợ hoặc Giỏ hàng.

### 4.2. Luồng 2: Đặt lịch 24/7, Điều phối & Hiện trường
1. Đầu chuỗi ca liền kề trong ngày (sớm tối đa 15 phút trước ca đầu), thợ chụp 1 ảnh Check-in Selfie (làm bằng chứng hậu kiểm cho Admin, không xác thực danh tính tự động) để bật `AVAILABLE`.
2. Khách chọn dịch vụ, tick đồng ý mức phí kiểm tra công khai ngay trên màn hình đặt và tải ảnh Trước -> đơn tạo thẳng ở trạng thái `SEARCHING_STAFF`. Hệ thống lọc thợ đúng chuyên môn, đang `AVAILABLE` trong cùng `service_zones`, gọi `GET /internal/shifts/covering?start=&end=` kiểm tra ca phủ thời lượng ước tính, xếp hạng theo `effective_rating` rồi số đơn trong ngày (`UTC+7`), và chào tuần tự 90 giây qua FCM (`order_offers`, cửa sổ 30 phút).
3. Thợ nhận đơn -> khóa nguyên tử 1-1 (`STAFF_ASSIGNED`, thợ được phép nhả đơn về `SEARCHING_STAFF`). Khi xuất phát bấm `ON_THE_WAY`; tới cửa bấm Đã tới cửa kèm ảnh trước cửa -> server ghi `arrived_at_door_at` và lưu tọa độ 1 lần (`arrived_lat`, `arrived_lng`), gửi FCM `STAFF_AT_DOOR` (bắt đầu đồng hồ 15 phút no-show, tách biệt với `ARRIVED_SURVEY`). Nhập đúng PIN 4 số (sai 5 lần khóa 15 phút + `PIN_LOCKED`) mở `ARRIVED_SURVEY`.
4. Thợ lập Phiếu báo giá chi tiết (`DETAIL_QUOTE_PENDING`; có 1 lần nhắc ở phút 20 trước khi hết hạn ở phút 30 -> `CANCELLED_QUOTE_EXPIRED`). Khi khách duyệt, hệ thống giữ `reserved_stock` linh kiện ACID trong `commerce_db` (trả lỗi `INSUFFICIENT_STOCK` nếu thiếu) -> mở `IN_PROGRESS`. Sửa xong, thợ bắt buộc chụp 1–2 Ảnh Sau (+ ảnh linh kiện cũ đặt cạnh thiết bị) -> chuyển `PAYMENT_PENDING` -> khách thanh toán `WALLET`/`VIETQR` (mở rộng `CASH`) -> `COMPLETED` (trừ `physical_stock`, cấp Thẻ bảo hành điện tử; nếu đã quá giờ kết thúc ca khi đang `BUSY` thì tự chuyển về `OFF_SHIFT`, ngược lại về `AVAILABLE`).

### 4.3. Luồng 3: Mua linh kiện giao tận nhà (Trả trước)
1. Checkout giữ `reserved_stock` 15 phút (`payment_code` VietQR hạn 14 phút), chỉ dùng `WALLET`/`VIETQR` (không COD); quá 15 phút chưa thanh toán tự hủy (`CANCELLED`) và nhả kho.
2. Chuyển `SHIPPING` trừ `physical_stock` + `reserved_stock`; giao thành công -> `DELIVERED` (tự `COMPLETED` sau 7 ngày theo `UTC+7` nếu không có khiếu nại mở); giao thất bại -> trạng thái kết thúc độc lập `DELIVERY_FAILED` (tự động nhập lại `physical_stock` và hoàn tiền đúng túi).
3. Khách hủy trước `SHIPPING` (có lý do) -> nhả kho và hoàn đúng túi. Hàng lỗi sau giao đi qua Khiếu nại (`disputes`) kèm ảnh: Admin duyệt hoàn toàn phần (đơn chuyển `REFUNDED`) hoặc hoàn một phần (ghi `refunded_amount > 0`, giữ `COMPLETED`) về đúng túi theo `payment_allocations`; không tự động nhập lại kho hàng lỗi (xử lý bằng `AUDIT_ADJUST` nếu tái sử dụng được).

### 4.4. Luồng 4: Thanh toán Ví 2 túi, VietQR thật & Công nợ
1. Ví 2 túi khởi tạo lười (`real_balance = 0`, `demo_balance = 0`); tiêu `demo_balance` trước rồi `real_balance` (có nút nạp đúng phần thiếu qua VietQR). Mọi thanh toán ghi `payment_allocations` để hoàn tiền đúng túi nguồn.
2. Webhook ngân hàng thật (payOS/SePay) không gửi `Idempotency-Key`, nên chống trùng bằng `provider_tx_id` (`UNIQUE`). Giao dịch sai tiền hoặc sai nội dung ghi vào `unmatched_bank_transfers` (`MUST`) để Admin đối soát; thanh toán trễ sau khi đơn tự hủy luôn hoàn `real_balance` (`LATE_PAYMENT_REFUND`).
3. Với `CASH` (`SHOULD` — chỉ cho Đơn dịch vụ), hoàn tiền khiếu nại cộng về `real_balance`. Khi khách từ chối báo giá chi tiết, hết hạn báo giá, hủy sau `ON_THE_WAY` hoặc no-show mà ví `0 đ` -> ghi `customer_debts` chặn đặt đơn mới tới khi thanh toán xong.

### 4.5. Chu trình trạng thái (State Machines)

- **Đơn dịch vụ (`ServiceOrderStatus`):**
  - Luồng chính: `SEARCHING_STAFF` (30p hết thợ -> `EXPIRED_NO_STAFF`) -> `STAFF_ASSIGNED` *(nhả đơn -> `SEARCHING_STAFF`)* -> `ON_THE_WAY` *(bấm Đã tới cửa -> ghi `arrived_at_door_at`, bắn `STAFF_AT_DOOR`)* -> nhập PIN 4 số -> `ARRIVED_SURVEY` -> `DETAIL_QUOTE_PENDING` -> `IN_PROGRESS` *(mở rộng `SHOULD`: qua lại `WAITING_FOR_PARTS` kèm `resume_scheduled_at`)* -> chụp Ảnh Sau -> `PAYMENT_PENDING` -> `COMPLETED`.
  - Nhánh hủy & ngoại lệ:
    - `CANCELLED_BY_CUSTOMER`: miễn phí từ `SEARCHING_STAFF` tới `STAFF_ASSIGNED`; hủy sau `ON_THE_WAY` (trước `ARRIVED_SURVEY`) thu phí bù đi lại; từ `IN_PROGRESS`/`WAITING_FOR_PARTS` trở đi khóa tự hủy trực tiếp, chuyển Admin phân xử qua `disputes`.
    - `CANCELLED_REJECTED_DETAIL_QUOTE` và `CANCELLED_QUOTE_EXPIRED` (quá 30p, đã nhắc ở phút 20): thu phí kiểm tra cơ bản hoặc ghi nợ.
    - `CANCELLED_NO_SHOW`: khách vắng từ 15p sau `arrived_at_door_at` -> bù đi lại cho thợ, ghi nợ nếu ví `0 đ`. Nếu đơn từng phát sinh `PIN_LOCKED`, chặn ghi nợ tự động và chuyển hàng chờ Admin duyệt thủ công.
- **Đơn mua hàng (`PurchaseOrderStatus`):**
  - Luồng chính: `PENDING_PAYMENT` (quá 15p -> `CANCELLED`) -> `CONFIRMED` -> `SHIPPING` -> `DELIVERED` -> `COMPLETED` (xác nhận hoặc tự động sau 7 ngày; hoàn một phần giữ `COMPLETED` kèm `refunded_amount > 0`).
  - Trạng thái kết thúc độc lập: `DELIVERY_FAILED` (nhập kho + hoàn tiền đúng túi) và `REFUNDED` (từ `DELIVERED`/`COMPLETED` khi Admin duyệt hoàn toàn phần).
- **Trạng thái thợ (`StaffStatus` tại `commerce_db`):**
  - `OFF_SHIFT` -> (Check-in Selfie) -> `AVAILABLE` -> `BUSY` (nhận `ASAP` hoặc bấm `ON_THE_WAY` cho `SCHEDULED`). Lúc đóng đơn, nếu đã quá giờ kết thúc ca (và không có ca kế tiếp đã check-in) thì tự về `OFF_SHIFT`, ngược lại về `AVAILABLE`.
- **Phiếu báo giá (`QuoteStatus`):** `DRAFT` -> `PENDING_APPROVAL` -> `APPROVED` | `REJECTED` | `EXPIRED`.
- **Chào đơn (`OrderOfferStatus`):** `PENDING` -> `ACCEPTED` | `REJECTED` | `EXPIRED` | `CANCELLED`.
- **Khiếu nại (`DisputeStatus`):** `OPEN` -> `INVESTIGATING` -> `RESOLVED` | `REJECTED`.

---

## 5. Logic dữ liệu và Công thức nghiệp vụ

### 5.1. Thông số vận hành mặc định

| Thành phần | Quy tắc chuẩn hóa |
| :--- | :--- |
| 5 khung ca 24/7 (`UTC+7`) | `06:00–11:00`, `11:00–14:00`, `14:00–18:00`, `18:00–22:00`, `22:00–06:00` (qua `00:00`: `TimeSlotUtils` cộng 1 ngày cho `shiftEnd`). Check-in Selfie mở sớm 15 phút, 1 lần/chuỗi ca liền kề. |
| Kiểm tra phủ ca | `GET /internal/shifts/covering?start=&end=` kiểm tra 1 ca đơn hoặc chuỗi ca liên tiếp phủ trọn khoảng `[start, end]`, dùng cho cả `ASAP` và `SCHEDULED` (`SHOULD`). |
| Chào đơn & Ngoại lệ | `order_offers` timeout 90 giây/thợ, job quét 5–10 giây, cửa sổ tìm thợ 30 phút; sai PIN 5 lần khóa 15 phút; đồng hồ no-show 15 phút từ `arrived_at_door_at` (chuyển Admin duyệt nếu đơn từng `PIN_LOCKED`); nhắc báo giá ở phút 20, hết hạn ở phút 30. |
| Giới hạn RAM (`-Xmx224m`) | Ảnh upload `<= 5 MB`, client resize cạnh dài `<= 1600 px`, server giới hạn đầu vào `<= 4000x4000 px` và decode/re-encode tuần tự bằng Semaphore tối đa 2 luồng; file `.xlsx` đọc kiểu streaming, giới hạn `<= 2 MB` và `<= 2.000` dòng. |

### 5.2. Công thức Kho 2 lớp, Ví 2 túi, Báo giá và Doanh thu

```text
1. Kho 2 lớp (commerce_db — ACID):
   available_stock = physical_stock - reserved_stock   (ràng buộc >= 0)

2. Ví 2 túi (payment_db — trừ demo trước, hoàn đúng túi theo payment_allocations):
   demo_part = min(amount, demo_balance)
   real_part = amount - demo_part

3. Báo giá dịch vụ (BIGINT VND):
   - Khách đồng ý sửa (APPROVED):       Tổng thanh toán = Tổng(Đơn giá_i * Số lượng_i)   [miễn phí kiểm tra]
   - Từ chối / Hết hạn báo giá:         Tổng thanh toán = inspection_fee

4. Thống kê Dashboard 2 dòng (Asia/Ho_Chi_Minh):
   - Doanh thu thực thu ghi nhận khi sử dụng = Tổng thanh toán REAL_PAYMENT đã ghi nhận - Tổng hoàn REAL_PAYMENT trong kỳ
     (Tiền nạp ví TOPUP_VIETQR, ADMIN_CREDIT là số dư trả trước, không tính doanh thu; loại trừ LATE_PAYMENT_REFUND)
   - Giá trị đơn trả bằng số dư demo         = Tổng thanh toán DEMO_CREDIT đã ghi nhận - Tổng hoàn DEMO_CREDIT trong kỳ
```

### 5.3. Xếp hạng thợ và Xác thực giá AI
- Điểm sao hiệu chỉnh: `effective_rating = 4.5` nếu `total_reviews < 3`, ngược lại bằng `avg_rating`.
- Thứ tự xếp hạng `MUST`: cùng khu vực `service_zones` -> `effective_rating` giảm dần -> số đơn trong ngày (`UTC+7`) tăng dần *(mở rộng `SHOULD`/`COULD`: ưu tiên `preferred_staff_id` 90s đầu và mở rộng dự phòng `ward_adjacency`)*.
- AI chống bịa giá: LLM chỉ trả `item_id`; `ai-assistant-service` gọi `POST /internal/catalog/verify-items` sang `commerce-service` để lọc `available_stock > 0` và lấy `title`/`price` thật trước khi phát `action_card`.

---

## 6. Kiến trúc hệ sinh thái và Giao tiếp nội bộ

Hệ thống triển khai bằng Docker Compose trên 1 VPS 4 GB RAM (ngân sách RAM dự kiến ~2,34 GB, đo thực tế `docker stats` từ Sprint 2):

1. **Nginx Reverse Proxy (`:80/:443`):** Cổng public duy nhất; bảo vệ `/uploads/**` qua `auth_request` + `location = /internal-auth-media { internal; ... }`, chặn `/internal/**`, đặt `proxy_buffering off` cho `/api/v1/ai/`.
2. **`api-gateway` (`:8080`, WebFlux):** Verify JWT, xóa/ghi đè `X-User-*`, gắn `X-Internal-Token` cho mọi request chuyển tiếp, chặn `/internal/**`, rate limit AI, gắn `traceId`, route SSE.
3. **`user-staff-service` (`:8081` -> `user_db`):** Auth, Consent, CCCD mã hóa + HMAC, địa bàn Hà Nội, 5 ca, Check-in Selfie, `shifts/covering`, khóa tài khoản thợ.
4. **`commerce-service` (`:8082` -> `commerce_db`):** Catalog, kho 2 lớp ACID, Import `.xlsx` streaming, đơn mua trả trước, `staff_dispatch_profiles`, điều phối `ASAP`, đơn dịch vụ, hậu mãi, FCM, bảng `audit_logs` gọn.
5. **`payment-service` (`:8083` -> `payment_db`):** Ví 2 túi, `payment_allocations`, VietQR + webhook thật (`provider_tx_id` duy nhất), `unmatched_bank_transfers` tối thiểu, thống kê doanh thu 2 dòng.
6. **`ai-assistant-service` (`:8090` -> `ai_db` `pgvector`):** Python FastAPI (dưới 200 MB RAM, không ONNX); tri thức seed 5 thiết bị, `sync-catalog` theo lô (`content_hash`), RAG Safety-First/60s, Vision, SSE.

**Sự kiện thông báo lõi (FCM + In-App):** `ORDER_OFFER_SENT`, `STAFF_ASSIGNED`, `STAFF_ON_THE_WAY`, `STAFF_AT_DOOR`, `DETAIL_QUOTE_CREATED`, `DETAIL_QUOTE_REMINDER` (phút 20), `DETAIL_QUOTE_DECIDED`, `PAYMENT_CONFIRMED`, `ORDER_CANCELLED_OR_EXPIRED`, `PURCHASE_ORDER_STATUS_CHANGED`, `DISPUTE_UPDATED`, `PIN_LOCKED` *(mở rộng `SHOULD`: `ORDER_MESSAGE_RECEIVED`, `WAITING_FOR_PARTS`, `STAFF_CHECKIN_REMINDER`)*.

---

## 7. Quyền riêng tư, Bảo mật và An toàn dữ liệu

1. **Cơ sở pháp lý dữ liệu cá nhân:** Áp dụng **Luật Bảo vệ dữ liệu cá nhân số 91/2025/QH15** (ban hành `26/06/2025`, hiệu lực `01/01/2026`) và **Nghị định 356/2025/NĐ-CP** (ban hành `31/12/2025`, thay Nghị định 13, hiệu lực `01/01/2026`). Màn hình Consent không chọn sẵn, lưu `policy_version`, `accepted_at`, `revoked_at` để kiểm chứng thời điểm và nội dung đồng ý.
2. **Thời hạn lưu giữ phân tầng:** Ảnh CCCD lưu tạm ở vùng riêng mã hóa ngoài `/uploads` và ngoài backup, xóa sau duyệt/từ chối hoặc tối đa 7 ngày (chỉ giữ `cccd_encrypted` + `cccd_hmac`). Tọa độ 1 lần (`arrived_lat`/`arrived_lng`) và ảnh Check-in Selfie tự xóa/ẩn danh sau **90 ngày** (hoặc sau khi đóng tranh chấp). Ảnh hiện trường nghiệm thu (Trước/Sau & linh kiện cũ/mới) lưu theo `max(90 ngày, warranty_expires_at)`.
3. **Quyền xóa dữ liệu:** Người dùng có thể yêu cầu xóa/ẩn danh thông tin cá nhân và thu hồi toàn bộ Refresh Token; hệ thống chỉ giữ sổ giao dịch kế toán ở dạng ẩn danh.
4. **Chống bypass Gateway & Cô lập mạng:** Production chỉ mở cổng `80/443`; chặn `/internal/**` ở Nginx và Gateway; `api-gateway` gắn `X-Internal-Token` cho mọi request chuyển tiếp vào các service, service trả `403` nếu thiếu hoặc sai token.
5. **Xóa EXIF phía server & Bảo vệ `/uploads/**`:** Không tin việc xóa EXIF ở client; `ImageSanitizer` phía server bắt buộc decode và re-encode ảnh (chỉ nhận `JPG`/`PNG`/`WEBP`, cấm `.SVG`/`.HTML`, đổi tên `UUID`, giới hạn `<= 5 MB` và `<= 4000x4000 px`, Semaphore `<= 2` luồng); `/uploads/**` đi qua Nginx `auth_request` (`location = /internal-auth-media`).
6. **Toàn vẹn dòng tiền & Định vị ví nội bộ:** Ràng buộc DB `CHECK (real_balance >= 0)` và `CHECK (demo_balance >= 0)`, `SELECT ... FOR UPDATE`, `payment_allocations`, `Idempotency-Key` cho gọi nội bộ, `provider_tx_id` (`UNIQUE`) cho webhook ngân hàng và `unmatched_bank_transfers` tối thiểu. Ví nội bộ không hỗ trợ rút tiền ngân hàng; khi thương mại hóa chuyển sang mô hình số dư khép kín hoặc thanh toán trực tiếp theo **Nghị định 52/2024/NĐ-CP** *(đối chiếu điều khoản cụ thể trên `vbpl.vn` trong Sprint 2)*.
7. **An toàn AI & Chống XSS:** Lọc bỏ PII trước khi gọi Google Gemini, hiển thị thông báo gửi dữ liệu ra nước ngoài trên giao diện Chat AI, giới hạn tần suất theo user, xóa log tương tác AI sau 90 ngày và render Markdown bằng `react-markdown`.
8. **Nhật ký quản trị bất biến & Sao lưu:** Bảng `audit_logs` append-only ghi trong cùng transaction cho 4 thao tác nhạy cảm (xem CCCD, `ADMIN_CREDIT`, xử lý khiếu nại, khóa tài khoản); sao lưu mã hóa 4 DB bằng `pg_dump`/`pg_restore` định kỳ (loại trừ vùng tạm ảnh CCCD, lưu tách khóa mã hóa) và kiểm thử phục hồi trên staging.
