# TÀI LIỆU ĐẶC TẢ DỰ ÁN: HOMESOS 247

- **Tên đề tài:** Hệ thống Lắp đặt, Bảo dưỡng, Sửa chữa Đồ điện tử Gia dụng 24/7 và Mua sắm Linh kiện tích hợp Trợ lý AI (**HomeSOS 247**)
- **Phiên bản:** Bản nháp 2.0
- **Ngày cập nhật:** 17/12/2026
- **Người thực hiện:** Nguyễn Đức Hồng Quân
- **Phạm vi thiết bị:** Tivi (`TV`), Điều hòa (`AIR_CONDITIONER`), Máy giặt (`WASHING_MACHINE`), Tủ lạnh (`FRIDGE`), Cửa cuốn (`ROLLING_DOOR`)

---

## 1. Tổng quan, Giả định và Phạm vi

### 1.1. Bối cảnh và mục tiêu hệ thống

HomeSOS 247 gồm ứng dụng Android (`.apk`) cho khách hàng và kỹ thuật viên, đi kèm giao diện Web Admin cho người quản trị. Hệ thống giải quyết năm nhóm nhu cầu: lắp đặt mới, bảo dưỡng định kỳ, sửa chữa 24/7, mua sắm thiết bị/linh kiện giao tận nhà và tư vấn kỹ thuật bằng AI cho 5 nhóm đồ điện tử gia dụng phổ biến.

Kiến trúc hướng tới vận hành gọn trên **một VPS cấu hình 4 GB RAM**, chủ động tránh các dịch vụ phát sinh chi phí thuê bao hàng tháng: dùng chung một máy chủ PostgreSQL có `pgvector`, tạo ảnh VietQR miễn phí, dùng ví nội bộ ở chế độ demo, gửi thông báo đẩy qua FCM miễn phí, và dùng mã PIN 4 số cùng ảnh hiện trường thay cho theo dõi GPS liên tục.

Hành trình tổng thể của khách hàng diễn ra theo các bước:

1. Cài đặt ứng dụng Android hoặc đăng ký tài khoản (tự động khởi tạo ví demo số dư 0 đ).
2. Tra cứu bảng giá công khai, hoặc hỏi Trợ lý AI bằng văn bản/ảnh chụp tem máy để nhận chẩn đoán nguyên nhân và báo giá từ dữ liệu `.xlsx`.
3. Đặt lịch thợ theo khung giờ 24/7 hoặc đặt mua thiết bị/linh kiện giao tận nhà.
4. Nhận thông báo đẩy khi có thợ nhận đơn; xác minh thợ bằng ảnh chân dung.
5. Duyệt báo giá chi tiết trước khi thợ thi công, thanh toán (tiền mặt `CASH`, VietQR hoặc ví demo), đánh giá 1–5 sao và kích hoạt bảo hành điện tử nếu có.

### 1.2. Giả định vận hành

- Hệ thống triển khai thử nghiệm trong phạm vi đô thị (mặc định Hà Nội), phân chia địa bàn theo cấp **Phường/Xã** phù hợp mô hình chính quyền địa phương 2 cấp; tên quận/huyện cũ chỉ giữ ở trường nhãn hiển thị phụ nếu người dùng quen tìm kiếm.
- Mọi ảnh sự cố và ảnh nghiệm thu đều được ứng dụng nén qua Canvas và **xóa siêu dữ liệu EXIF/GPS** trước khi tải lên máy chủ.
- Hệ thống cần Internet qua HTTPS (hoặc tunnel HTTPS khi phát triển nội bộ) để đồng bộ đặt lịch, nhận thông báo FCM và tải ảnh.

### 1.3. Phạm vi không làm (Out of Scope)

- **Chưa tích hợp đơn vị vận chuyển ngoài (`shipping-service`):** Không kết nối API hãng giao nhận hay bản đồ shipper; chỉ quản lý vòng đời trạng thái đơn hàng nội bộ.
- **Chưa làm ví điện tử thương mại thật hoặc rút tiền về ngân hàng:** Theo Nghị định 52/2024, dịch vụ ví điện tử cho người dùng thật đòi hỏi ngân hàng hoặc tổ chức trung gian thanh toán được cấp phép. Hệ thống hiện chạy chế độ **ví demo**; tiền hoàn chỉ cộng lại vào ví demo để chi tiêu tiếp trên nền tảng.
- **Chưa theo dõi GPS thời gian thực:** Thay bằng 3 mốc tiến độ một chạm, mã PIN 4 số xác nhận đến nhà và ảnh Trước/Sau.
- **Chưa phân phối đại trà trên Play Store công khai:** Theo lộ trình xác minh nhà phát triển Android của Google (áp dụng rộng từ đầu năm 2027), việc cài đặt `.apk` ngoài cửa hàng đối với người dùng phổ thông đòi hỏi quy trình phức tạp. Trong phạm vi dự án, tác giả cài thử nghiệm bằng `adb` hoặc phát hành qua Google Play Closed Testing nếu mở cho người dùng thử nghiệm bên ngoài.
- **Chưa dùng mô hình AI/Vision thương mại có thu phí bản quyền:** Các mô hình nhận diện mặt như InsightFace (`buffalo_l`) chỉ dùng cho bản demo nghiên cứu; nếu triển khai thương mại cần xin giấy phép hoặc thay bằng mô hình giấy phép mở như YuNet và AuraFace.

### 1.4. Các điểm chưa chốt (Open Questions)

1. Bộ file `.xlsx` mẫu chuẩn hóa (tên sheet, cột bắt buộc: SKU, hãng, công suất, chỉ số tiết kiệm điện, màu, đơn vị tính, giá, thời gian ước tính `estimated_minutes`, `warranty_months`) cho cả 5 nhóm thiết bị.
2. Danh sách 1–2 nguồn web kỹ thuật chính thống ổn định để Crawler lấy dữ liệu nguyên nhân hỏng hóc.
3. Bảng gom **Khu vực phục vụ (`service_zones`)** gồm các phường/xã liền kề dùng để điều phối đơn thử nghiệm.
4. Kênh webhook ngân hàng sandbox (SePay, Casso hoặc payOS) và chính sách chi phí nếu thử nghiệm ngoài môi trường giả lập.
5. Bộ ảnh khuôn mặt mẫu thử thực tế để hiệu chỉnh thực nghiệm ngưỡng từ chối và ngưỡng `NEED_REVIEW` trước khi khóa cấu hình.

---

## 2. Bảy Module chức năng cốt lõi

Mỗi module dưới đây trình bày rõ phạm vi xử lý, đối tượng sử dụng và ranh giới không đảm nhiệm.

### 2.1. Tài khoản, Pháp lý dữ liệu, Xác minh Thợ, Chấm công & Lương

- **Làm gì:**
  - Đăng ký, đăng nhập JWT (Access Token + Refresh Token), đổi mật khẩu băm BCrypt; tự khởi tạo ví demo số dư 0 đ cho khách hàng mới.
  - Quản lý sổ đa địa chỉ khách hàng chuẩn hóa theo **Phường/Xã** (có nhãn phụ quận cũ nếu cần).
  - Hiển thị **màn hình đồng ý (consent) riêng biệt** cho dữ liệu CCCD và dữ liệu sinh trắc học khuôn mặt (không đánh dấu sẵn) theo Luật Bảo vệ dữ liệu cá nhân 2025 và Nghị định 356/2025; hỗ trợ yêu cầu xóa/ẩn danh hóa dữ liệu cá nhân và chính sách lưu giữ dữ liệu.
  - Tách `StaffVerifyDto` (ảnh chân dung thật, mã NV, họ tên, Level, chuyên môn, khu vực phục vụ hiện tại, điểm sao, số đơn) khỏi `StaffPrivateDto` (chứa CCCD); **mã hóa số CCCD ở mức cột cơ sở dữ liệu**.
  - Chấm công Check-in/Check-out bằng camera trước có kiểm tra **liveness** (nháy mắt hoặc quay đầu) và so khớp `pgvector`; xử lý quên Check-out (`MISSING_CHECKOUT` kèm giải trình), duyệt cờ `NEED_REVIEW`, và chốt khóa bảng lương tháng.
- **Ai dùng:** Khách hàng (đăng ký, sổ địa chỉ, yêu cầu xóa dữ liệu), Nhân viên (xác minh hồ sơ, chấm công, giải trình, xem phiếu lương), Quản trị viên (cấp tài khoản thợ, duyệt CCCD, duyệt chấm công, chốt lương).
- **Không làm gì:** Không tích hợp định danh điện tử quốc gia (VNeID) hay tự động chuyển khoản chi trả lương qua ngân hàng.

### 2.2. Sản phẩm biến thể, Kho 2 lớp & Import `.xlsx`

- **Làm gì:**
  - Quản lý danh mục thiết bị điện tử (hãng, công suất, chỉ số tiết kiệm điện cho AI), biến thể (màu sắc, đơn vị tính), linh kiện và bảng giá dịch vụ (vệ sinh, sửa chữa, lắp đặt, phí kiểm tra nền, thời lượng ước tính `estimated_minutes`, `warranty_months`).
  - Vận hành kho 2 lớp tách `physical_stock` (tồn vật lý), `reserved_stock` (giữ tạm), `available_stock` bằng hiệu hai giá trị trên; cảnh báo tồn thấp, nhập kho (`IMPORT`), kiểm kê có lý do (`AUDIT_ADJUST`) và nhật ký biến động.
  - Nhập dữ liệu hàng loạt từ file `.xlsx` theo 2 bước: **Dry-run** (Apache POI đọc kiểm tra lỗi từng dòng/cột) trước khi xác nhận nạp đồng bộ sang `catalog_db` và `ai_db`.
- **Ai dùng:** Khách hàng và Nhân viên (tra cứu bảng giá và tồn khả dụng), Quản trị viên (CRUD danh mục, nhập/kiểm kê kho, import `.xlsx`).
- **Không làm gì:** Không quản lý đa kho chi nhánh hoặc nhập xuất hóa đơn thuế điện tử.

### 2.3. Bán hàng giao tận nhà & Trả hàng hoàn kho

- **Làm gì:**
  - Giỏ hàng đồng bộ DB; kiểm tra tồn khả dụng trước khi giữ tạm `reserved_stock` (tự hủy và nhả kho sau 15 phút nếu chưa thanh toán); sao chép cứng (snapshot) địa chỉ và đơn giá tại thời điểm đặt.
  - Quản lý vòng đời đơn hàng có mốc **`DELIVERED` (`delivered_at`)**; tự động hoàn thành sau 7 ngày kể từ `delivered_at` (chặn tự động hoàn thành nếu đơn đang có yêu cầu trả hàng mở).
  - Cho phép hủy đơn trước khi vận chuyển (bắt buộc nhập lý do) và yêu cầu trả một phần hoặc toàn bộ món hàng trong 7 ngày từ `delivered_at` kèm ảnh; Admin kiểm nhận nhập kho (`RESTOCK_RETURN` hoặc `DAMAGED_RETURN`) và kích hoạt hoàn tiền về ví demo.
- **Ai dùng:** Khách hàng (đặt hàng, theo dõi trạng thái, xác nhận đã nhận, hủy/trả hàng), Quản trị viên (cập nhật trạng thái giao nhận, duyệt và kiểm nhận trả hàng).
- **Không làm gì:** Không giao vận chặng cuối tự động hay tính cước vận chuyển theo khoảng cách thực tế.

### 2.4. Thanh toán VietQR, Tiền mặt (`CASH`), Ví demo & Báo cáo Doanh thu

- **Làm gì:**
  - Duy trì **ví demo** khởi đầu 0 đ với ràng buộc không âm ở tầng DB và sổ cái giao dịch chỉ ghi thêm (`append-only`).
  - Hỗ trợ 3 phương thức thanh toán: **Tiền mặt (`CASH`)** cho đơn sửa chữa tại nhà (thợ xác nhận thu, khách xác nhận, Admin đối soát), **VietQR** (hiển thị QR miễn phí, đối soát qua webhook sandbox hoặc nút mô phỏng Admin ở chế độ demo), và **Ví demo** (kèm nút nạp đúng phần thiếu qua VietQR).
  - Cho phép Admin cộng số dư demo (`ADMIN_CREDIT` kèm lý do và audit log) và gắn nhãn `funding_source` (`REAL_PAYMENT` hoặc `DEMO_CREDIT`) cho mọi giao dịch thanh toán để tách bạch doanh thu thực.
  - Thống kê doanh thu theo hai nguồn độc lập, số lượng đơn theo trạng thái, tỷ lệ thành công tách riêng mảng dịch vụ và bán hàng, kèm Top 3 lý do hủy/trả hàng. Web Admin gọi đồng thời hai endpoint thống kê nội bộ của `catalog-store-service` và `schedule-order-service` để hợp nhất hiển thị.
- **Ai dùng:** Khách hàng (nạp ví demo, thanh toán đơn, nhận hoàn tiền), Nhân viên (xác nhận thu tiền mặt), Quản trị viên (cộng demo, đối soát VietQR/CASH, xem Dashboard).
- **Không làm gì:** Không cho phép rút tiền từ ví demo ra tài khoản ngân hàng thật và không kết nối cổng thẻ quốc tế.

### 2.5. Ca trực 24/7, Khu vực phục vụ & Điều phối tuần tự

- **Làm gì:**
  - Quản lý 5 khung ca trực (`Sáng`, `Trưa`, `Chiều`, `Tối`, `Đêm` qua mốc `00:00`), chống đăng ký trùng ca. Chỉ cho phép chuyển sang `SẴN SÀNG` khi đã Check-in khuôn mặt hợp lệ trong ca, và khóa không cho tự `NGHỈ CA` khi đang `ĐANG BẬN`.
  - Áp dụng bộ lọc cứng: đúng chuyên môn, đã duyệt CCCD và đồng ý xử lý dữ liệu, đang `SẴN SÀNG`, không trùng lịch khi tính theo `estimated_minutes` cộng thêm **khoảng đệm di chuyển 30–45 phút**, và không nằm trong danh sách đã nhả đơn.
  - Xếp hạng theo thứ tự: cùng phường/xã trong khu vực phục vụ (mở rộng dự phòng sang phường liền kề nếu cần), điểm sao hiệu chỉnh (thợ có dưới 3 đánh giá mặc định 4.5), và ít đơn hơn trong ngày.
  - **Chào đơn tuần tự:** Đẩy thông báo chào đơn cho ứng viên hạng 1 trong **60–90 giây** qua FCM; hết thời gian hoặc bị từ chối mới chuyển sang ứng viên tiếp theo trong giới hạn 30 phút tìm thợ. Khi hết thợ, quét quỹ ca 24–72 giờ tới gợi ý khung giờ trống gần nhất.
- **Ai dùng:** Nhân viên (đăng ký ca, bật trạng thái, nhận/từ chối chào đơn), Khách hàng (xem khung giờ gợi ý), Quản trị viên (giám sát và điều chỉnh ca).
- **Không làm gì:** Không dùng mô hình tính điểm trọng số phức tạp hoặc định tuyến bản đồ trong phiên bản MVP.

### 2.6. Đơn dịch vụ, Báo giá 2 bước, Nợ/Ngoại lệ, Khiếu nại & Hậu mãi

- **Làm gì:**
  - Ghép cứng 1 khách – 1 thợ bằng khóa giao dịch DB; sinh mã PIN 4 số xác nhận đến nhà; cập nhật 3 mốc hiện trường và ảnh Trước/Sau (đã xóa EXIF).
  - Thực hiện báo giá 2 bước (Báo giá kiểm tra cơ bản, rồi Phiếu báo giá chi tiết snapshot giá và `warranty_months`), khóa nút thi công trước khi khách duyệt.
  - Xử lý ngoại lệ tự động qua `@Scheduled`: hết hạn tìm thợ (30 phút) hoặc hết hạn duyệt kiểm tra (15–20 phút); hủy có lý do; khách vắng mặt từ 15 phút kèm ảnh (`CANCELLED_NO_SHOW`, có phí bù đi lại cho thợ); thợ nhả đơn; khách đổi lịch tối đa 2 lần.
  - **Xử lý công nợ:** Nếu khách từ chối báo giá chi tiết hoặc vắng mặt khi ví đang 0 đ, hệ thống ghi nhận công nợ phí kiểm tra/phí đi lại và **chặn đặt đơn mới** cho đến khi thanh toán xong.
  - Hậu mãi và quản trị sự cố: tự giải phóng thợ khi đóng đơn; đánh giá 1–5 sao trong 7 ngày; tạo đơn bảo hành `WARRANTY 0đ` (thợ miễn công khắc phục lỗi kỹ thuật, nền tảng/kho xử lý linh kiện theo cấu hình, **không tính thưởng đơn** cho thợ); tiếp nhận **khiếu nại/tranh chấp (`disputes`)** kèm bằng chứng; gửi thông báo qua **FCM** kết hợp Smart Polling khi app mở.
- **Ai dùng:** Khách hàng, Nhân viên, Quản trị viên.
- **Không làm gì:** Không tự động bồi thường bảo hiểm tài sản ngoài quy trình kiểm duyệt của Admin.

### 2.7. Trợ lý AI Tư vấn & Nhận diện khuôn mặt

- **Làm gì:**
  - Trợ lý AI tư vấn có guardrail: chỉ trả lời chủ đề 5 nhóm đồ điện tử; hỏi làm rõ tối đa 1 lượt nếu thiếu diện tích phòng hoặc ngân sách; kết hợp nguyên nhân hỏng từ web chính thống (đã embed và cache sẵn) với sản phẩm/linh kiện còn hàng (`available_stock > 0`) từ `.xlsx` / `catalog_db`.
  - Hỗ trợ đọc ảnh phòng/tem máy/đèn lỗi, stream câu trả lời 4 phần qua SSE (`Nguyên nhân`, `Đề xuất`, `Báo giá thật`, `Hướng dẫn đặt thợ`), đối chiếu lại `item_id` và giá thật trước khi phát `action_card`.
  - Lưu vector mặt trong `ai_db` (`pgvector`) phục vụ chấm công nội bộ có kiểm tra liveness và hiệu chỉnh ngưỡng thực nghiệm.
- **Ai dùng:** Khách hàng (chat AI, gửi ảnh), Quản trị viên (quản trị kho tri thức và chạy lại Crawler), Hệ thống chấm công (gọi nội bộ từ `auth-user-service`).
- **Không làm gì:** Không tự thực thi đặt đơn/trừ tiền thay khách hàng và không dùng InsightFace cho mục đích thương mại khi chưa có giấy phép.

---

## 3. Vai trò người dùng, Xác thực và Phân quyền

### 3.1. Phương thức đăng nhập, Xác thực và Đồng ý dữ liệu

- **Khách hàng (`CUSTOMER`):** Tự đăng ký và đăng nhập trên Android APK qua `api-gateway`; tài khoản mới tự động tạo ví demo 0 đ. Dùng JWT (Access Token + Refresh Token), đổi mật khẩu băm một chiều bằng BCrypt. Nếu khách sử dụng chức năng tải ảnh sự cố, hệ thống tự động xóa EXIF/GPS ở phía ứng dụng trước khi gửi lên server.
- **Nhân viên kỹ thuật (`STAFF`) & Quản trị viên (`ADMIN`):** Tài khoản do `ADMIN` tạo hoặc duyệt phân quyền. `STAFF` thao tác trên Android APK (`StaffLayout`), `ADMIN` thao tác trên Web Admin PC (`AdminLayout`). Trước khi được bật trạng thái `SẴN SÀNG`, `STAFF` phải hoàn thành hai bước độc lập: đồng ý thu thập dữ liệu CCCD và sinh trắc học trên màn hình consent không tick sẵn, sau đó được `ADMIN` duyệt hồ sơ CCCD, gán mã NV, Level, chuyên môn, khu vực phục vụ và đơn giá lương.
- **Xác thực tập trung tại Gateway:** `api-gateway` xác minh chữ ký và thời hạn JWT, xóa mọi header `X-User-Id` hoặc `X-User-Role` do client tự gửi lên, rồi ghi đè giá trị thật từ token trước khi chuyển vào mạng nội bộ.

### 3.2. Ma trận phân quyền chi tiết (Authorization)

Mọi quyền hạn phải được kiểm tra trực tiếp ở tầng API (`api-gateway` và từng microservice); `ProtectedRoute` trên giao diện chỉ phục vụ điều hướng.

| Nghiệp vụ / Chức năng | Khách hàng (`CUSTOMER`) | Nhân viên (`STAFF`) | Quản trị (`ADMIN`) |
| :--- | :--- | :--- | :--- |
| Đăng ký tài khoản (tạo ví demo 0 đ) | Có | — | Tạo / cấp tài khoản |
| Đồng ý thu thập dữ liệu cá nhân / sinh trắc & yêu cầu xóa dữ liệu | Của mình | Của mình | Xem & xử lý xóa |
| Xem số CCCD đầy đủ (mã hóa cột DB) | Bị chặn (`403` / Ẩn) | Chỉ xem của mình | Xem & xác minh |
| Xem thẻ xác minh thợ (`StaffVerifyDto`) | Khi được ghép đơn | Xem của mình | Xem toàn bộ |
| Sổ đa địa chỉ chuẩn Phường/Xã | Của mình | — | Xem theo đơn |
| Chấm công khuôn mặt (Liveness) & giải trình `MISSING_CHECKOUT` | — | Của mình (Camera trước) | Duyệt `NEED_REVIEW` & giải trình |
| Cấu hình đơn giá lương & chốt bảng lương tháng | — | Xem phiếu lương của mình | Tính, chốt, khóa kỳ |
| Tra cứu sản phẩm, biến thể, dịch vụ & tồn khả dụng | Công khai | Có | Có |
| CRUD danh mục, kho 2 lớp & Import `.xlsx` Dry-run | — | — | Có |
| Giỏ hàng, đặt đơn giao tận nhà & xác nhận `DELIVERED` | Của mình | — | Cập nhật trạng thái |
| Hủy đơn & yêu cầu trả hàng từng món (trong 7 ngày) | Đơn của mình | — | Duyệt & kiểm nhận kho |
| Ví demo 0 đ, nạp VietQR & đối soát / cộng `ADMIN_CREDIT` | Nạp & xem của mình | — | Đối soát QR & cộng demo |
| Thanh toán đơn (Ví demo / VietQR / `CASH`) | Đơn của mình | Xác nhận thu `CASH` | Đối soát `CASH` |
| Đăng ký ca 24/7, nhận chào đơn tuần tự (60–90s) & PIN 4 số | Đặt lịch & cấp PIN | Nhận/nhả đơn & nhập PIN | Giám sát / điều phối |
| Báo giá 2 bước, chụp ảnh Sau & xử lý no-show | Duyệt / từ chối báo giá | Lập phiếu & chụp ảnh | Xem & kiểm tra |
| Đánh giá 1–5 sao, bảo hành `WARRANTY 0đ` & khiếu nại (`disputes`) | Gửi cho đơn của mình | Phản hồi khiếu nại | Phân xử & đóng khiếu nại |
| Xem `audit_logs`, Dashboard 2 mảng (tách `funding_source`) & quản trị AI | Chat AI (rate limit) | My Stats & thông báo | Toàn quyền quản trị |

---

## 4. Bốn luồng nghiệp vụ chính & Chu trình trạng thái

### 4.1. Luồng 1: Trợ lý AI hỏi đáp đồ điện tử

1. **Chuẩn bị tri thức và cache vector:** Admin nạp file `.xlsx` qua bước Dry-run vào `catalog_db` và đồng bộ sang `ai_db`. Song song, Crawler lấy nội dung từ 1–2 trang web chính thống, cắt đoạn, gọi `gemini-embedding-001` (`output_dimensionality` đặt 768 hoặc 1536) **một lần lúc crawl và lưu cache** trong `ai_knowledge` (`pgvector`) để tránh vượt hạn mức miễn phí.
2. **Tiếp nhận & Guardrail (`POST /api/ai/chat`):** Khách gửi câu hỏi chữ hoặc ảnh (đã xóa EXIF). AI chỉ trả lời các câu hỏi thuộc 5 nhóm đồ điện tử gia dụng; nếu thiếu thông số diện tích hoặc ngân sách thì hỏi làm rõ tối đa 1 lượt.
3. **Truy xuất RAG, kiểm tồn kho & stream SSE:** Hệ thống kết hợp kết quả `pgvector` với danh sách sản phẩm/linh kiện còn tồn khả dụng (`available_stock > 0`, gắn nhãn *"Tạm hết hàng"* nếu hết). Kết quả stream qua `event: delta` theo bố cục 4 phần: nguyên nhân/nhu cầu, đề xuất phương án, báo giá thật từ `.xlsx`, và hướng dẫn đặt lịch.
4. **Thẻ hành động xác thực giá:** Trước khi phát `event: action_card`, Backend tra ngược lại `title`, `price` và tồn kho từ `catalog-store-service` bằng `item_id`.

### 4.2. Luồng 2: Đặt lịch 24/7, Chào đơn tuần tự & Xác minh tại nhà

1. **Check-in khuôn mặt có liveness:** Đầu ca, thợ mở camera trước thực hiện động tác kiểm tra người thật (nháy mắt hoặc quay đầu) và đối chiếu vector mặt trong `ai_db`. Thành công mới được bật trạng thái `SẴN SÀNG`.
2. **Đặt lịch, kiểm tra khoảng đệm & xếp hạng:** Khách chọn dịch vụ (có `estimated_minutes`), nhập ảnh sự cố (xóa EXIF), chọn địa chỉ chuẩn **Phường/Xã** và khung giờ. Hệ thống lọc cứng chuyên môn, hồ sơ đã duyệt CCCD + consent, không trùng lịch khi đã cộng **30–45 phút đệm di chuyển** quanh `estimated_minutes`, rồi xếp hạng theo: cùng phường/xã thuộc khu vực phục vụ (mở rộng dự phòng sang phường liền kề), điểm sao hiệu chỉnh (mặc định 4.5 với thợ dưới 3 đánh giá), và ít đơn hơn trong ngày. Nếu hết thợ, hệ thống quét quỹ ca 24–72 giờ tới để gợi ý khung giờ trống.
3. **Chào đơn tuần tự 60–90 giây & Khóa 1–1:** Hệ thống gửi thông báo **FCM** chào đơn lần lượt từng thợ từ hạng 1 trở xuống, mỗi người có 60–90 giây phản hồi trước khi chuyển sang người kế tiếp (giới hạn tìm thợ tối đa 30 phút). Khi thợ bấm nhận, PostgreSQL dùng khóa giao dịch ghép cứng 1–1, sinh mã PIN 4 số và hiển thị thẻ `StaffVerifyDto` cho khách.
4. **Hiện trường, báo giá 2 bước, thanh toán & hậu mãi:** Thợ bấm *Đang đi*, đến nhà khách xác minh bằng cách nhập đúng mã PIN 4 số khách đọc, sau đó gửi báo giá kiểm tra cơ bản (hết hạn sau 15–20 phút) và phiếu báo giá chi tiết (snapshot giá, thời lượng và `warranty_months`). Sau khi khách duyệt báo giá và thanh toán qua Ví demo, VietQR hoặc `CASH` (nếu từ chối báo giá hoặc vắng mặt khi ví 0 đ sẽ ghi nhận công nợ chặn đơn mới), thợ chụp 1–2 ảnh Sau để đóng đơn. Hệ thống lập tức trả thợ về `SẴN SÀNG`, mở đánh giá 7 ngày và bảo hành điện tử.

### 4.3. Luồng 3: Đặt hàng giao tận nhà, Kho 2 lớp & Trả hàng

1. **Giữ tồn kho 15 phút:** Khách chọn biến thể, hệ thống kiểm tra `available_stock >= qty`, khóa dòng kho tăng `reserved_stock` và snapshot địa chỉ, đơn giá. Quá 15 phút chưa thanh toán, tác vụ định kỳ tự hủy đơn và nhả `reserved_stock`.
2. **Giao nhận đến mốc `DELIVERED`:** Khi chuyển `Đang vận chuyển`, hệ thống trừ `physical_stock` và `reserved_stock`, ghi `inventory_logs`. Đơn chuyển sang `DELIVERED` (`delivered_at`) khi giao thành công. Nếu không có khiếu nại hay yêu cầu trả hàng đang mở, đơn tự động `Hoàn thành` sau 7 ngày kể từ `delivered_at`.
3. **Hủy & trả hàng từng món:** Hủy trước lúc vận chuyển (bắt buộc nhập lý do) tự động nhả kho và hoàn tiền vào ví demo nếu đã trả. Trong 7 ngày kể từ `delivered_at`, khách được chọn trả từng món kèm ảnh (đã xóa EXIF); Admin kiểm nhận nhập kho (`RESTOCK_RETURN` hoặc `DAMAGED_RETURN`) và kích hoạt hoàn tiền về ví demo.

### 4.4. Luồng 4: Thanh toán VietQR, Tiền mặt (`CASH`) & Ví demo

1. **Ví demo 0 đ & đối soát VietQR:** Khách khởi đầu với số dư 0 đ. Nạp ví demo hoặc thanh toán qua VietQR sinh mã QR kèm `payment_code` hết hạn sau 15 phút; chuyển trạng thái `PENDING` sang `PAID` đúng một lần thông qua webhook sandbox (hoặc nút đối soát Admin ở chế độ demo). Mọi khoản Admin cộng demo (`ADMIN_CREDIT`) được ghi vào `admin_audit_logs`.
2. **Thanh toán 3 kênh & tách `funding_source`:** Đơn dịch vụ hỗ trợ Ví demo, VietQR (kèm nút nạp đúng phần thiếu nếu ví không đủ) và tiền mặt `CASH` (thợ xác nhận đã thu, khách xác nhận trên app, Admin đối soát). Mỗi giao dịch ghi nhận rõ `funding_source` (`REAL_PAYMENT` hoặc `DEMO_CREDIT`) và gắn `Idempotency-Key` chống trừ đúp.

### 4.5. Chu trình trạng thái (State Machines)

- **Đơn dịch vụ:**
  - *Luồng chính:* `PENDING_CONFIRM` (chờ xác nhận) sang `SEARCHING_STAFF` (chào đơn tuần tự 60–90s/người, tối đa 30 phút -> `EXPIRED_NO_STAFF`), sang `STAFF_ASSIGNED` (khóa 1–1, cho đổi lịch tối đa 2 lần hoặc thợ nhả đơn về `SEARCHING_STAFF`), sang `BASIC_QUOTE_PENDING` (chờ duyệt báo giá kiểm tra 15–20 phút -> `CANCELLED_TIMEOUT`), sang `ON_THE_WAY`, nhập PIN 4 số sang `ARRIVED_SURVEY`, sang `DETAIL_QUOTE_PENDING`, sang `IN_PROGRESS`, sang `PAYMENT_PENDING` (kèm ảnh Sau) và kết thúc ở `COMPLETED`.
  - *Rẽ nhánh:* Khách vắng từ 15 phút kèm ảnh -> `CANCELLED_NO_SHOW` (tạo công nợ phí đi lại nếu ví 0 đ, không trừ uy tín thợ). Khách từ chối phiếu báo giá chi tiết -> thu phí kiểm tra nền cố định (hoặc ghi nợ) và đóng đơn. Mọi trạng thái kết thúc tự động đưa thợ về `SẴN SÀNG`.
- **Đơn mua hàng:** `PENDING_PAYMENT` (quá 15 phút -> `CANCELLED`) sang `CONFIRMED`, sang `SHIPPING` (trừ `physical_stock`), sang `DELIVERED` (lưu `delivered_at`), sang `COMPLETED` (khách xác nhận hoặc tự động sau 7 ngày khi không có trả hàng mở); nhánh trả hàng đi từ `DELIVERED` sang `RETURN_REQUESTED`, `RETURN_INSPECTING` và `RETURNED_REFUNDED`.
- **Phiếu báo giá:** `DRAFT` sang `PENDING_APPROVAL` (khóa thi công), rồi sang `APPROVED` hoặc `REJECTED`.
- **Trạng thái thợ (`STAFF`):** `OFF_SHIFT` qua Check-in khuôn mặt (kèm liveness) sang `AVAILABLE`, chuyển sang `BUSY` khi nhận đơn và tự động về `AVAILABLE` khi đóng đơn (cấm tự chuyển `OFF_SHIFT` khi đang `BUSY`).
- **Chấm công & Bảng lương:** Chấm công đi từ `CHECKED_IN` đến `VALID_ON_TIME`, `VALID_LATE`, `NEED_REVIEW` hoặc `MISSING_CHECKOUT` (quá 2 giờ sau ca -> giải trình -> `ADMIN_APPROVED` hoặc `REJECTED`). Bảng lương đi từ `DRAFT` sang `CONFIRMED` (khóa sửa chấm công tháng) và `PAID`.
- **Khiếu nại (`disputes`):** `OPEN` sang `INVESTIGATING`, rồi sang `RESOLVED` hoặc `REJECTED`.

---

## 5. Logic Dữ liệu: Điều phối 24/7, Kho – Ví – Lương & Trí tuệ nhân tạo

### 5.1. Thời gian, Ca xuyên đêm, Đệm di chuyển & Nguồn dữ liệu

| Thành phần / Nguồn | Quy tắc chuẩn hóa & Điều kiện hợp lệ |
| :--- | :--- |
| Thời gian & Đệm di chuyển | Lưu `TIMESTAMPTZ` (UTC), giao tiếp ISO-8601; mỗi dịch vụ có `estimated_minutes` và khoảng đệm di chuyển 30–45 phút. Nếu `shiftEnd <= shiftStart` (VD ca đêm 22:00–06:00), `TimeSlotUtils` cộng 1 ngày cho `shiftEnd`. Hai khoảng `[A_start, A_end)` và `[B_start, B_end)` trùng khi `A_start < B_end` và `B_start < A_end`. |
| File `.xlsx` (Catalog & AI) | Bắt buộc qua Dry-run kiểm tra lỗi từng dòng trước khi nạp `catalog_db` và `ai_db`; là nguồn duy nhất cho đơn giá, thông số tiết kiệm điện, `estimated_minutes` và `warranty_months`. |
| Web chính thống & Embedding | Cào 1–2 nguồn tĩnh theo lịch hoặc nút Admin (không cào khi khách đang chat). Embed bằng `gemini-embedding-001` với `output_dimensionality` 768 hoặc 1536 một lần lúc crawl và lưu cache trong `ai_db`. |
| Chấm công & Liveness | Thực hiện kiểm tra liveness (nháy mắt/quay đầu) trên camera trước rồi đối chiếu vector trong `staff_face_embeddings`. Ngưỡng từ chối và `NEED_REVIEW` được hiệu chỉnh bằng ảnh mẫu thử thực tế (đo FAR/FRR) thay vì chọn cảm tính. |

### 5.2. Công thức Kho 2 lớp, Báo giá, Lương & Doanh thu

- **Kho hàng 2 lớp (`catalog_db`):**
  - `available_stock = physical_stock - reserved_stock` (ràng buộc luôn >= 0).
- **Báo giá dịch vụ (Snapshot địa chỉ, đơn giá & `warranty_months`):**
  - `Tổng thanh toán = Phí kiểm tra nền (0 đ nếu WARRANTY) + Tổng(Đơn giá niêm yết_i × Số lượng_i)`.
- **Bảng lương tháng nhân viên (Snapshot khi `CONFIRMED` & khóa kỳ):**
  - `Tổng lương tháng = (Số ca hợp lệ × Lương cứng/ca) + (Số đơn COMPLETED thường × Thưởng/đơn) - Phạt đi muộn/vắng`.
  - Lưu ý: Đơn `WARRANTY 0đ` không cộng vào số đơn tính thưởng của thợ.
- **Doanh thu thực thu & Tỷ lệ thành công (Dashboard Web Admin):**
  - Tách bạch tuyệt đối tiền nạp ví (`TOPUP_VIETQR`, `ADMIN_CREDIT`) khỏi doanh thu. Phân tách thêm trường `funding_source` trên khoản thanh toán đơn để tách doanh thu từ tiền thật (`REAL_PAYMENT`: VietQR/CASH) khỏi tiền tiêu từ số dư cộng demo (`DEMO_CREDIT`).
  - `Doanh thu thực thu = Tổng thu đơn COMPLETED (funding_source = REAL_PAYMENT) - Tổng hoàn trả REFUNDED (nguồn thực)`.
  - `Tỷ lệ thành công (%) = [Số đơn Hoàn thành / (Số đơn Hoàn thành + Số đơn Đã hủy + Số đơn Hoàn trả)] × 100%` (tính riêng cho mảng Dịch vụ và mảng Bán hàng; Web Admin gọi đồng thời hai endpoint thống kê nội bộ của `catalog-store-service` và `schedule-order-service` để hợp nhất).

### 5.3. Xếp hạng thợ MVP & Xác thực giá AI

- **Điểm sao hiệu chỉnh:** `effective_rating = 4.5` nếu thợ có `total_reviews < 3`, ngược lại bằng `avg_rating`.
- **Thứ tự xếp hạng (quyết định chủ đích cho MVP):** (1) Cùng phường/xã trong khu vực phục vụ (`service_zones`); nếu không có thợ rảnh, mở rộng bước dự phòng sang danh sách **phường liền kề**; (2) `effective_rating` giảm dần; (3) số đơn trong ngày tăng dần. Sang Phase 2 sẽ nâng cấp thành điểm trọng số kết hợp khoảng cách và đánh giá.
- **Chào đơn tuần tự:** Gửi thông báo FCM từng người một trong 60–90 giây theo thứ tự bảng xếp hạng.
- **AI chống bịa giá:** Mô hình chỉ chọn `item_id` từ danh sách có `available_stock > 0`; Backend kiểm tra lại `title`, `price` và tồn kho từ `catalog-store-service` trước khi phát `action_card`.

---

## 6. Kiến trúc hệ sinh thái & Giao tiếp nội bộ

Hệ thống triển khai trên một cụm Docker Compose gồm một máy chủ PostgreSQL 16/17 (`pgvector`) chia 5 database và 5 user DB tách quyền, 1 API Gateway, 4 Java Microservices (Java 21, Spring Boot 4.1), 1 Python AI & Vision Service (FastAPI), và 1 `client-app` (React + Vite + Capacitor).

1. **Nginx Reverse Proxy (`infra/nginx/`):** Cửa ngõ HTTPS phục vụ Web Admin (`/`), tệp ảnh đã xóa EXIF (`/uploads/**`), chuyển `/api/**` tới Gateway và cấu hình `proxy_buffering off;` cho `/api/ai/`.
2. **`api-gateway` (`:8080`):** Xác minh JWT, tẩy/ghi đè `X-User-Id` và `X-User-Role`, cấu hình CORS cho Capacitor và Web Admin, gắn `traceId` cho log JSON và định tuyến về 5 service.
3. **`auth-user-service` (`:8081` – `auth_db`):** JWT/BCrypt, consent dữ liệu cá nhân/sinh trắc, mã hóa cột CCCD, xóa/ẩn danh hóa dữ liệu theo yêu cầu, sổ địa chỉ Phường/Xã, `StaffVerifyDto`, chấm công, bảng lương và `admin_audit_logs`.
4. **`catalog-store-service` (`:8082` – `catalog_db`):** Sản phẩm biến thể, bảng giá dịch vụ (`estimated_minutes`, `warranty_months`), kho 2 lớp (`inventory_logs`), Import `.xlsx` Dry-run, giỏ hàng, đơn hàng (có `DELIVERED`), trả từng món và endpoint thống kê bán hàng nội bộ.
5. **`schedule-order-service` (`:8083` – `schedule_db`):** Ca 24/7, khu vực phục vụ và phường liền kề, đệm di chuyển 30–45p, chào đơn tuần tự qua **FCM**, khóa 1–1, PIN 4 số, báo giá 2 bước, ngoại lệ, công nợ phí kiểm tra/no-show, bảo hành `WARRANTY 0đ`, đánh giá, khiếu nại (`disputes`), `in_app_notifications` và endpoint thống kê dịch vụ nội bộ.
6. **`payment-service` (`:8084` – `payment_db`):** Ví demo 0 đ (`CHECK >= 0`), sổ cái `wallet_transactions` chỉ ghi thêm, VietQR + webhook sandbox, `CASH` (xác nhận 2 chiều + đối soát), nạp phần thiếu, `ADMIN_CREDIT` (ghi audit log), `REFUND_CREDIT` kèm `Idempotency-Key`, và phân loại `funding_source`.
7. **`ai-vision-service` (`:8090` – `ai_db` với `pgvector`):** Python FastAPI chạy Crawler + cache embedding `gemini-embedding-001` (`768` hoặc `1536` chiều), RAG + Vision (`google-genai` hoặc `mock`) + SSE, và nhận diện khuôn mặt + liveness chấm công (chế độ demo InsightFace).
8. **Hệ thống ngoài:** Google Gemini API, Firebase Cloud Messaging (FCM miễn phí), 1–2 trang web kỹ thuật chính thống, chuẩn ảnh VietQR và webhook sandbox (SePay/Casso/payOS).

---

## 7. Bảo mật, Pháp lý & Vận hành hệ thống

1. **Mật khẩu & Xác thực tập trung:** Mật khẩu băm một chiều bằng BCrypt, không xuất hiện ở log hay API response. Gateway là nơi duy nhất giải mã JWT và ghi đè `X-User-Id`/`X-User-Role`; mạng nội bộ Docker cô lập 5 user DB riêng biệt; bản `.apk` release bắt buộc HTTPS.
2. **Tuân thủ dữ liệu nhạy cảm (Luật BVDLCN 2025 & NĐ 356/2025):** Thu thập đồng ý riêng biệt cho CCCD và khuôn mặt (không tick sẵn); **mã hóa cột CCCD** ngay trong `auth_db`; có API và quy trình xóa/ẩn danh hóa dữ liệu cá nhân theo yêu cầu; tự động **xóa EXIF/GPS** khỏi mọi ảnh upload và chỉ nhận tệp `JPG`/`PNG`/`WEBP` đổi tên sang `UUID` (cấm `.svg`, `.html`, tệp thực thi).
3. **Chống giả mạo sinh trắc & minh bạch demo:** Chấm công bắt buộc qua kiểm tra liveness (nháy mắt/quay đầu) và ngưỡng được hiệu chỉnh bằng ảnh thật; ghi rõ InsightFace chỉ dùng bản demo.
4. **Toàn vẹn dòng tiền ví demo & `CASH`:** Ràng buộc `CHECK (balance >= 0)` và `SELECT ... FOR UPDATE`; sổ cái `wallet_transactions` chỉ ghi thêm; bắt buộc `Idempotency-Key`; webhook/đối soát VietQR chỉ chuyển `PENDING -> PAID` một lần; tách `funding_source` trên khoản thanh toán; mọi thao tác nhạy cảm của Admin ghi vào `admin_audit_logs`.
5. **An toàn AI & Chống XSS:** Giữ `GEMINI_API_KEY`, khóa mã hóa CCCD và `JWT_SECRET` trong `.env` phía Backend; không gửi CCCD/PII sang Gemini; cắt lịch sử chat 4–6 tin và rate limit theo user; xác thực lại giá/tồn kho từ `catalog-store-service`; hiển thị Markdown qua `react-markdown` (cấm `dangerouslySetInnerHTML`).
6. **Vận hành & Độ tin cậy:** Trang bị endpoint health check (`/actuator/health`, `/health`), log JSON kèm `traceId`, script sao lưu/khôi phục định kỳ 5 DB (`pg_dump` / `pg_restore`), và pipeline **CI chạy unit/integration test tự động trên mỗi Pull Request**.

---

## Phụ lục A: Quy ước tên bảng & Enum chính

- **5 nhóm thiết bị (`DeviceType`):** `TV`, `AIR_CONDITIONER`, `WASHING_MACHINE`, `FRIDGE`, `ROLLING_DOOR`.
- **3 vai trò (`Role`):** `CUSTOMER`, `STAFF`, `ADMIN`.
- **Phương thức thanh toán (`PaymentMethod`):** `DEMO_WALLET`, `VIETQR`, `CASH`.
- **Nguồn tiền (`FundingSource`):** `REAL_PAYMENT`, `DEMO_CREDIT`.
- **Trạng thái thợ (`StaffStatus`):** `OFF_SHIFT`, `AVAILABLE`, `BUSY`.
- **Trạng thái đơn mua hàng (`PurchaseOrderStatus`):** `PENDING_PAYMENT`, `CONFIRMED`, `SHIPPING`, `DELIVERED`, `COMPLETED`, `CANCELLED`, `RETURN_REQUESTED`, `RETURN_INSPECTING`, `RETURNED_REFUNDED`.
- **Các bảng cốt lõi theo DB:**
  - `auth_db`: `users`, `user_consents`, `customer_addresses`, `wards`, `service_zones`, `staff_profiles` (cột `cccd_encrypted`), `attendances`, `payrolls`, `admin_audit_logs`.
  - `catalog_db`: `products`, `product_variants`, `service_catalog` (`estimated_minutes`, `warranty_months`), `inventory_logs`, `carts`, `cart_items`, `purchase_orders` (`delivered_at`), `purchase_order_items`, `return_requests`, `return_request_items`.
  - `schedule_db`: `work_shifts`, `service_orders`, `order_quotes`, `order_quote_items`, `order_reviews`, `disputes`, `customer_debts`, `in_app_notifications`.
  - `payment_db`: `wallets` (`CHECK (balance >= 0)`), `wallet_transactions`, `payment_transactions` (`funding_source`, `payment_method`), `cash_reconciliations`.
  - `ai_db`: `ai_knowledge` (`vector(768)` hoặc `vector(1536)`), `staff_face_embeddings`.

---

## Phụ lục B: Bảng thuật ngữ thống nhất

| Thuật ngữ | Định nghĩa chuẩn trong hệ thống |
| :--- | :--- |
| **Ví demo** | Tài khoản số dư nội bộ khởi đầu 0 đ phục vụ thử nghiệm và hoàn tiền đơn hàng; không phải ví điện tử thương mại được cấp phép theo NĐ 52/2024 và không hỗ trợ rút tiền mặt. |
| **Khu vực phục vụ (`service_zones`)** | Cụm gồm nhiều Phường/Xã liền kề do Admin cấu hình để làm đơn vị khớp địa bàn ưu tiên cấp 1 cho thợ; dùng thay cho khái niệm quận/huyện cũ. |
| **Nạp phần thiếu** | Thao tác tự động tính hiệu số giữa tổng tiền đơn và số dư ví demo hiện có, sinh mã VietQR đúng bằng phần chênh lệch để hoàn tất thanh toán. |
| **SẴN SÀNG (`AVAILABLE`)** | Trạng thái cho phép thợ nhận chào đơn tuần tự; chỉ mở được sau khi Check-in khuôn mặt có liveness trong ca trực hợp lệ. |
| **Chào đơn tuần tự** | Cơ chế gửi yêu cầu nhận đơn qua FCM từng thợ một theo thứ tự xếp hạng, mỗi lượt chờ phản hồi 60–90 giây trước khi chuyển người kế tiếp. |
| **Khoảng đệm di chuyển** | Quãng thời gian 30–45 phút cộng thêm sau `estimated_minutes` của đơn hiện tại để kiểm tra chống trùng lịch di chuyển giữa hai địa điểm. |
| **Nợ phí kiểm tra / No-show** | Khoản ghi nợ khi khách từ chối báo giá chi tiết hoặc vắng mặt quá 15 phút mà ví demo đang 0 đ; chặn tạo đơn mới đến khi thanh toán dứt điểm. |
| **Bảo hành `WARRANTY 0đ`** | Đơn khắc phục trong hạn `warranty_months` với phí kiểm tra và công thợ 0 đ; không tính vào chỉ tiêu thưởng theo đơn của thợ. |
