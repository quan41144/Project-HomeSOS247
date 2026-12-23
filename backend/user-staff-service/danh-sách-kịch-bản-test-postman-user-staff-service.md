# Danh sách Kịch bản Test Postman — `user-staff-service` (Task 5)

Tài liệu tổng hợp toàn bộ kịch bản kiểm thử thủ công trên Postman cho **`user-staff-service`** (`:8081`), đã đồng bộ với cấu hình `.env` mới nhất, tích hợp **Cloudinary** (Avatar & Selfie) và module **`privacy/`** (xóa/ẩn danh dữ liệu theo Luật 91/2025/QH15).

---

## 1. Cấu hình môi trường & Header chung

* **Base URL:** `http://localhost:8081`
* **Header bắt buộc trên mọi API** (trừ `GET /actuator/health`):
  * `X-Internal-Token`: `daylachuoidinhdanhchukydocquyencuanguyenduchongquan`
* **Header giả lập người dùng từ Gateway** (dùng cho các API yêu cầu đăng nhập):
  * `X-User-Id`: `<UUID lấy từ response Login / Register>`
  * `X-User-Role`: `ADMIN` | `CUSTOMER` | `STAFF`

> **Mẹo nhanh nếu DB đã từng boot trước đó:** Nếu tài khoản `ADMIN` (`0900000000`) đã đổi mật khẩu từ lần chạy cũ, chạy nhanh câu SQL sau trong `user_db` rồi khởi động lại service để test lại từ bước 2.1:
>
> ```sql
> UPDATE users
> SET password_hash = '!LOCKED_INIT_REQUIRED!', must_change_password = true
> WHERE phone_number = '0900000000';
> ```

---

## 2. Nhóm 1 — Security & Health

### \[ \] 1.1. Health Check (không cần token)

* **Request:** `GET {{baseUrl}}/actuator/health`
* **Headers:** Không cần
* **Kỳ vọng:** `200 OK` — `{"status": "UP"}`.

### \[ \] 1.2. Chặn Bypass Gateway (thiếu `X-Internal-Token`)

* **Request:** `POST {{baseUrl}}/api/v1/auth/login`
* **Headers:** `Content-Type: application/json` *(cố tình bỏ `X-Internal-Token`)*
* **Body:**

```json
{
  "phoneNumber": "0900000000",
  "password": "Quanhandsome@321"
}
```

* **Kỳ vọng:** `403 Forbidden` — `errorCode: "FORBIDDEN_BYPASS"`.

---

## 3. Nhóm 2 — Auth, Đổi mật khẩu ADMIN & Xoay vòng Refresh Token

### \[ \] 2.1. Đăng nhập `ADMIN` lần đầu

* **Request:** `POST {{baseUrl}}/api/v1/auth/login`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "phoneNumber": "0900000000",
  "password": "Quanhandsome@321"
}
```

* **Kỳ vọng:** `200 OK`, `data.user.role = "ADMIN"`, `data.user.mustChangePassword = true`.
* **Lưu biến:** `adminUserId = data.user.id`.

### \[ \] 2.2. `ADMIN` đổi mật khẩu bắt buộc

* **Request:** `POST {{baseUrl}}/api/v1/auth/change-password`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body:**

```json
{
  "currentPassword": "Quanhandsome@321",
  "newPassword": "AdminNew@2026!"
}
```

* **Kỳ vọng:** `200 OK`, `data.user.mustChangePassword = false`, cấp cặp token mới và thu hồi toàn bộ token cũ.

### \[ \] 2.3. Đăng ký `CUSTOMER` mới

* **Request:** `POST {{baseUrl}}/api/v1/auth/register`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "phoneNumber": "0912345678",
  "email": "khoi.tran@example.com",
  "password": "Customer@123",
  "fullName": "Trần Minh Khôi"
}
```

* **Kỳ vọng:** `201 Created`, trả về `accessToken`, `refreshToken`, `user.role = "CUSTOMER"`.
* **Lưu biến:** `customerUserId`, `customerOldRefreshToken = data.refreshToken`, `customerRefreshToken = data.refreshToken`.

### \[ \] 2.4. Đăng ký trùng SĐT

* **Request:** `POST {{baseUrl}}/api/v1/auth/register`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "phoneNumber": "0912345678",
  "email": "other@example.com",
  "password": "Customer@123",
  "fullName": "Người Dùng Trùng SĐT"
}
```

* **Kỳ vọng:** `409 Conflict` (ràng buộc `phone_number` UNIQUE).

### \[ \] 2.5. Xoay vòng Refresh Token (lần 1)

* **Request:** `POST {{baseUrl}}/api/v1/auth/refresh`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "refreshToken": "{{customerRefreshToken}}"
}
```

* **Kỳ vọng:** `200 OK`, trả về `refreshToken` mới khác token cũ.
* **Cập nhật biến:** `customerRefreshToken = data.refreshToken` *(giữ nguyên `customerOldRefreshToken`)*.

### \[ \] 2.6. Phát hiện Reuse Refresh Token cũ

* **Request:** `POST {{baseUrl}}/api/v1/auth/refresh`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "refreshToken": "{{customerOldRefreshToken}}"
}
```

* **Kỳ vọng:** `401 Unauthorized` — hệ thống tự động thu hồi toàn bộ phiên đang hoạt động của `CUSTOMER`.

### \[ \] 2.7. Xác nhận Token mới cũng đã bị thu hồi sau sự cố Reuse

* **Request:** `POST {{baseUrl}}/api/v1/auth/refresh`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "refreshToken": "{{customerRefreshToken}}"
}
```

* **Kỳ vọng:** `401 Unauthorized`.

### \[ \] 2.8. Đăng nhập lại `CUSTOMER` lấy phiên mới

* **Request:** `POST {{baseUrl}}/api/v1/auth/login`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "phoneNumber": "0912345678",
  "password": "Customer@123"
}
```

* **Kỳ vọng:** `200 OK`. Cập nhật lại `customerRefreshToken`.

### \[ \] 2.9. Lấy thông tin cá nhân `/auth/me`

* **Request:** `GET {{baseUrl}}/api/v1/auth/me`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Kỳ vọng:** `200 OK`, trả về đúng thông tin `Trần Minh Khôi`.

### \[ \] 2.10. Đăng xuất `CUSTOMER` (1 thiết bị)

* **Request:** `POST {{baseUrl}}/api/v1/auth/logout`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Body:**

```json
{
  "refreshToken": "{{customerRefreshToken}}",
  "logoutAll": false
}
```

* **Kỳ vọng:** `200 OK`.

---

## 4. Nhóm 3 — Địa bàn Hà Nội & Sổ đa địa chỉ

### \[ \] 3.1. Lấy danh sách 6 cụm phục vụ

* **Request:** `GET {{baseUrl}}/api/v1/service-zones`
* **Headers:** `X-Internal-Token`
* **Kỳ vọng:** `200 OK`, trả về 6 cụm (`id` 1 → 6).

### \[ \] 3.2. Tra cứu Phường/Xã theo quận cũ (`q=Hà Đông`)

* **Request:** `GET {{baseUrl}}/api/v1/wards?q=Hà Đông`
* **Headers:** `X-Internal-Token`
* **Kỳ vọng:** `200 OK`, trả về các phường thuộc cụm `HN_HA_DONG` kèm `oldDistrictLabel`.

### \[ \] 3.3. Tạo địa chỉ 1 (tự động lên mặc định)

* **Request:** `POST {{baseUrl}}/api/v1/addresses`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Body:**

```json
{
  "wardId": 17,
  "streetDetail": "Số 128 Quang Trung, tòa CT2 căn 1205",
  "recipientName": "Trần Minh Khôi",
  "recipientPhone": "0912345678",
  "isDefault": false
}
```

* **Kỳ vọng:** `201 Created`, vì là địa chỉ đầu tiên nên `isDefault = true`. Lưu `addressId1`.

### \[ \] 3.4. Tạo địa chỉ 2 (đổi mặc định, không đụng unique index)

* **Request:** `POST {{baseUrl}}/api/v1/addresses`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Body:**

```json
{
  "wardId": 23,
  "streetDetail": "Ngõ 68 Cầu Giấy, số nhà 14",
  "recipientName": "Lê Thị Thu Hà",
  "recipientPhone": "0987654321",
  "isDefault": true
}
```

* **Kỳ vọng:** `201 Created`, địa chỉ 2 là `isDefault = true`, địa chỉ 1 tự chuyển `false`. Lưu `addressId2`.

### \[ \] 3.5. Xem sổ địa chỉ của `CUSTOMER`

* **Request:** `GET {{baseUrl}}/api/v1/addresses`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Kỳ vọng:** `200 OK`, trả về 2 địa chỉ, địa chỉ mặc định xếp trên cùng.

### \[ \] 3.6. Cập nhật địa chỉ 1

* **Request:** `PUT {{baseUrl}}/api/v1/addresses/{{addressId1}}`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Body:**

```json
{
  "wardId": 17,
  "streetDetail": "Số 128 Quang Trung, tòa CT2 căn 1206 (cửa xanh)",
  "recipientName": "Trần Minh Khôi",
  "recipientPhone": "0912345678",
  "isDefault": false
}
```

* **Kỳ vọng:** `200 OK`, `streetDetail` được cập nhật.

### \[ \] 3.7. Internal: Lấy `address_snapshot` cho `commerce-service`

* **Request:** `GET {{baseUrl}}/internal/users/{{customerUserId}}/addresses/{{addressId2}}`
* **Headers:** `X-Internal-Token`
* **Kỳ vọng:** `200 OK`, trả về đầy đủ thông tin phường/cụm và địa chỉ chi tiết.

### \[ \] 3.8. Xóa địa chỉ mặc định

* **Request:** `DELETE {{baseUrl}}/api/v1/addresses/{{addressId2}}`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Kỳ vọng:** `200 OK`. Gọi lại `3.5` sẽ thấy `addressId1` tự động chuyển về `isDefault = true`.

---

## 5. Nhóm 4 — Consent (Luật 91/2025/QH15 & NĐ 356/2025/NĐ-CP)

### \[ \] 4.1. `CUSTOMER` đồng ý `ONE_TIME_LOCATION`

* **Request:** `POST {{baseUrl}}/api/v1/consents`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Body:**

```json
{
  "consentType": "ONE_TIME_LOCATION",
  "policyVersion": "v2.4-2026-12"
}
```

* **Kỳ vọng:** `201 Created`, `active = true`, có `acceptedAt`.

### \[ \] 4.2. `CUSTOMER` đồng ý `FIELD_PHOTO`

* **Request:** `POST {{baseUrl}}/api/v1/consents`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Body:**

```json
{
  "consentType": "FIELD_PHOTO",
  "policyVersion": "v2.4-2026-12"
}
```

* **Kỳ vọng:** `201 Created`.

### \[ \] 4.3. Xem lịch sử Consent

* **Request:** `GET {{baseUrl}}/api/v1/consents?activeOnly=false`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Kỳ vọng:** `200 OK`, trả về 2 bản ghi.

### \[ \] 4.4. Thu hồi Consent `ONE_TIME_LOCATION`

* **Request:** `POST {{baseUrl}}/api/v1/consents/ONE_TIME_LOCATION/revoke`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Kỳ vọng:** `200 OK`. Bản ghi vẫn giữ nguyên trong DB, có thêm `revokedAt`.

### \[ \] 4.5. Internal: `commerce-service` kiểm tra trạng thái Consent

* **Request:** `GET {{baseUrl}}/internal/consents/status?userId={{customerUserId}}&consentType=FIELD_PHOTO`
* **Headers:** `X-Internal-Token`
* **Kỳ vọng:** `200 OK`, `data.granted = true`.

---

## 6. Nhóm 5 — Nhân sự Thợ, Cloudinary Avatar & Bảo mật CCCD

### \[ \] 5.1. `ADMIN` tạo kỹ thuật viên `STF-HN-001`

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body:**

```json
{
  "phoneNumber": "0966112233",
  "email": "bao.pham.tech@homesos247.local",
  "initialPassword": "StaffInit@2026",
  "fullName": "Phạm Quốc Bảo",
  "staffCode": "STF-HN-001",
  "level": "SENIOR",
  "cccdNumber": "001095012345",
  "avatarUrl": null,
  "specialties": ["AIR_CONDITIONER", "WASHING_MACHINE", "FRIDGE"],
  "zoneIds": [3, 4]
}
```

* **Kỳ vọng:** `201 Created`, chỉ trả `cccdMasked: "********2345"`. Lưu `staffUserId = data.userId`.

### \[ \] 5.1b. `ADMIN` upload ảnh đại diện thật cho thợ (Cloudinary)

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/avatar`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body (`form-data`):** Key `file` (kiểu `File`) → chọn 1 ảnh JPG/PNG/WEBP ≤ 5 MB.
* **Kỳ vọng:** `200 OK`, `data.avatarUrl` là link `https://res.cloudinary.com/dnsheem26/.../homesos247/avatars/<uuid>.jpg`.

### \[ \] 5.2. `ADMIN` tạo thợ trùng CCCD (kiểm tra `cccd_hmac` UNIQUE)

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body:**

```json
{
  "phoneNumber": "0966998877",
  "email": "hung.do.tech@homesos247.local",
  "initialPassword": "StaffInit@2026",
  "fullName": "Đỗ Văn Hùng",
  "staffCode": "STF-HN-002",
  "level": "JUNIOR",
  "cccdNumber": "001095012345",
  "avatarUrl": null,
  "specialties": ["TV"],
  "zoneIds": [1]
}
```

* **Kỳ vọng:** `409 Conflict`.

### \[ \] 5.3. `STAFF` đăng nhập lấy phiên

* **Request:** `POST {{baseUrl}}/api/v1/auth/login`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "phoneNumber": "0966112233",
  "password": "StaffInit@2026"
}
```

* **Kỳ vọng:** `200 OK`. Lưu `staffRefreshToken`.

### \[ \] 5.3b. `STAFF` tự đổi ảnh đại diện (Cloudinary + xóa ảnh cũ)

* **Request:** `POST {{baseUrl}}/api/v1/staff/me/avatar`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Body (`form-data`):** Key `file` (kiểu `File`) → chọn 1 ảnh khác ≤ 5 MB.
* **Kỳ vọng:** `200 OK`, trả về `avatarUrl` mới trên Cloudinary; ảnh cũ ở bước 5.1b bị xóa khỏi Cloudinary.

### \[ \] 5.4. `STAFF` upload ảnh CCCD khi CHƯA đồng ý Consent

* **Request:** `POST {{baseUrl}}/api/v1/staff/me/cccd/photos/FRONT`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Body (`form-data`):** Key `file` (kiểu `File`).
* **Kỳ vọng:** `428 Precondition Required`.

### \[ \] 5.5. `STAFF` đồng ý Consent `CCCD`

* **Request:** `POST {{baseUrl}}/api/v1/consents`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Body:** `{"consentType": "CCCD", "policyVersion": "v2.4-2026-12"}`
* **Kỳ vọng:** `201 Created`.

### \[ \] 5.6. `STAFF` đồng ý Consent `SELFIE`

* **Request:** `POST {{baseUrl}}/api/v1/consents`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Body:** `{"consentType": "SELFIE", "policyVersion": "v2.4-2026-12"}`
* **Kỳ vọng:** `201 Created`.

### \[ \] 5.7. `STAFF` upload ảnh CCCD mặt trước (`FRONT`)

* **Request:** `POST {{baseUrl}}/api/v1/staff/me/cccd/photos/FRONT`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Body (`form-data`):** Key `file` (kiểu `File`).
* **Kỳ vọng:** `200 OK`. Kiểm tra ổ đĩa `./data/cccd-tmp/` có file `<staffUserId>_front.enc` (không đẩy lên Cloudinary).

### \[ \] 5.8. `STAFF` upload ảnh CCCD mặt sau (`BACK`)

* **Request:** `POST {{baseUrl}}/api/v1/staff/me/cccd/photos/BACK`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Body (`form-data`):** Key `file` (kiểu `File`).
* **Kỳ vọng:** `200 OK`. Có file `<staffUserId>_back.enc` trong `./data/cccd-tmp/`.

### \[ \] 5.9. Test `403`: `CUSTOMER` gọi giải mã CCCD

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/cccd/reveal`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Body:** `{"reason": "Thử truy cập trái phép"}`
* **Kỳ vọng:** `403 Forbidden`.

### \[ \] 5.10. Test `403`: `STAFF` xem ảnh CCCD qua API Admin

* **Request:** `GET {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/cccd/photos/FRONT`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Kỳ vọng:** `403 Forbidden`.

### \[ \] 5.11. `ADMIN` xem ảnh CCCD tạm mặt trước

* **Request:** `GET {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/cccd/photos/FRONT`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Kỳ vọng:** `200 OK`, trả về `image/jpeg` đã giải mã hiển thị được trên Postman.

### \[ \] 5.12. `ADMIN` giải mã xem số CCCD gốc (có lý do audit)

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/cccd/reveal`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body:** `{"reason": "Đối chiếu hồ sơ tuyển dụng đợt 12/2026"}`
* **Kỳ vọng:** `200 OK`, `data.cccdNumber = "001095012345"`. Log console ghi nhận `AUDIT_EVENT action=VIEW_CCCD`.

### \[ \] 5.13. `ADMIN` duyệt CCCD (`APPROVED`) → tự xóa ảnh tạm

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/cccd/review`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body:**

```json
{
  "decision": "APPROVED",
  "note": "Ảnh rõ nét, khớp thông tin"
}
```

* **Kỳ vọng:** `200 OK`, `cccdStatus = "APPROVED"`, 2 file `.enc` trong `./data/cccd-tmp/` biến mất ngay lập tức.

### \[ \] 5.14. Xác nhận ảnh CCCD đã bị xóa sau khi duyệt

* **Request:** `GET {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/cccd/photos/FRONT`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Kỳ vọng:** `404 Not Found`.

### \[ \] 5.15. Internal: Lấy `StaffDispatchProjection` (không chứa CCCD)

* **Request:** `GET {{baseUrl}}/internal/staff/{{staffUserId}}/dispatch-profile`
* **Headers:** `X-Internal-Token`
* **Kỳ vọng:** `200 OK`, trả về `specialties`, `zoneIds`, `cccdApproved = true`, tuyệt đối không có bất kỳ trường CCCD nào.

---

## 7. Nhóm 6 — 5 Ca trực 24/7, Check-in Selfie (Cloudinary) & Qua `00:00`

### \[ \] 6.1. `STAFF` đăng ký chuỗi ca liền & ca qua đêm

* **Request:** `POST {{baseUrl}}/api/v1/staff/me/shifts`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Body:**

```json
{
  "shifts": [
    { "shiftDate": "2026-12-23", "shiftSlot": "MORNING" },
    { "shiftDate": "2026-12-23", "shiftSlot": "NOON" },
    { "shiftDate": "2026-12-23", "shiftSlot": "EVENING" },
    { "shiftDate": "2026-12-23", "shiftSlot": "NIGHT" },
    { "shiftDate": "2026-12-24", "shiftSlot": "AFTERNOON" }
  ]
}
```

*(Lưu ý: nếu chạy sau `11:00` giờ VN ngày `23/12`, bỏ dòng `MORNING` đi và bắt đầu từ ca hiện tại đang diễn ra để check-in được ở bước 6.3.)*

* **Kỳ vọng:** `201 Created`. Lưu `shiftIdToCancel` là ID của ca `AFTERNOON` ngày `2026-12-24`.

### \[ \] 6.2. `STAFF` xem lịch ca trực của mình

* **Request:** `GET {{baseUrl}}/api/v1/staff/me/shifts?fromDate=2026-12-23&toDate=2026-12-25`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Kỳ vọng:** `200 OK`, liệt kê đầy đủ các ca vừa đăng ký kèm `startAt`/`endAt` chuẩn UTC.

### \[ \] 6.3. `STAFF` Check-in Selfie (1 lần gắn cho cả chuỗi ca liền)

* **Request:** `POST {{baseUrl}}/api/v1/staff/me/shifts/check-in`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Body (`form-data`):** Key `selfie` (kiểu `File`) → chọn 1 ảnh JPG/PNG/WEBP ≤ 5 MB.
* **Kỳ vọng:** `200 OK`, `selfiePhotoUrl` là link Cloudinary (`homesos247/checkins`), `retentionExpiresAt` = hiện tại + 90 ngày, `linkedShifts` gồm tất cả các ca nối đuôi nhau liên tiếp có chung `checkinId`.

### \[ \] 6.4. Internal: Covering chuỗi ca liền đã check-in (`10:00–12:30` VN)

* **Request:** `GET {{baseUrl}}/internal/shifts/covering?start=2026-12-23T03:00:00Z&end=2026-12-23T05:30:00Z&requireCheckedIn=true`
* **Headers:** `X-Internal-Token`
* **Kỳ vọng:** `200 OK`, `data.staffIds` chứa `{{staffUserId}}`.

### \[ \] 6.5. Internal: Covering vắt qua mốc `00:00` (`21:30` → `00:30` VN)

* **Request:** `GET {{baseUrl}}/internal/shifts/covering?start=2026-12-23T14:30:00Z&end=2026-12-23T17:30:00Z&requireCheckedIn=false`
* **Headers:** `X-Internal-Token`
* **Kỳ vọng:** `200 OK`, `data.staffIds` chứa `{{staffUserId}}` (nối `EVENING` + `NIGHT`).

### \[ \] 6.6. `STAFF` hủy ca tương lai (`SCHEDULED` → `CANCELLED`)

* **Request:** `DELETE {{baseUrl}}/api/v1/staff/me/shifts/{{shiftIdToCancel}}`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Kỳ vọng:** `200 OK`.

### \[ \] 6.7. `STAFF` Check-out ca trực

* **Request:** `POST {{baseUrl}}/api/v1/staff/me/shifts/check-out`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{staffUserId}}`, `X-User-Role: STAFF`
* **Kỳ vọng:** `200 OK`, ca đang diễn ra chuyển `COMPLETED`, ca sau chưa tới giờ tự nhả lại `SCHEDULED`.

---

## 8. Nhóm 7 — Khóa & Mở khóa Tài khoản Thợ

### \[ \] 7.1. `ADMIN` khóa tài khoản thợ

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/lock`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body:**

```json
{
  "reason": "Tạm khóa kiểm tra phản ánh khách hàng",
  "terminate": false
}
```

* **Kỳ vọng:** `200 OK`, `active = false`, `employmentStatus = "INACTIVE"`, toàn bộ Refresh Token của thợ bị thu hồi.

### \[ \] 7.2. `STAFF` bị khóa thử Refresh Token

* **Request:** `POST {{baseUrl}}/api/v1/auth/refresh`
* **Headers:** `X-Internal-Token`
* **Body:** `{"refreshToken": "{{staffRefreshToken}}"}`
* **Kỳ vọng:** `401 Unauthorized`.

### \[ \] 7.3. `STAFF` bị khóa thử Login lại

* **Request:** `POST {{baseUrl}}/api/v1/auth/login`
* **Headers:** `X-Internal-Token`
* **Body:**

```json
{
  "phoneNumber": "0966112233",
  "password": "StaffInit@2026"
}
```

* **Kỳ vọng:** `403 Forbidden` (`Tài khoản đã bị khóa`).

### \[ \] 7.4. `ADMIN` mở khóa lại tài khoản thợ

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/unlock`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Kỳ vọng:** `200 OK`, `active = true`, `employmentStatus = "ACTIVE"`.

---

## 9. Nhóm 8 — Privacy (Xóa & Ẩn danh Tài khoản — Luật 91/2025/QH15)

> **Lưu ý:** Chạy Nhóm 8 **cuối cùng** vì thao tác này sẽ ẩn danh vĩnh viễn tài khoản `CUSTOMER` và `STAFF` vừa tạo để test.

### \[ \] 8.1. `CUSTOMER` tự xóa & ẩn danh tài khoản

* **Request:** `DELETE {{baseUrl}}/api/v1/privacy/me`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{customerUserId}}`, `X-User-Role: CUSTOMER`
* **Body:**

```json
{
  "currentPassword": "Customer@123",
  "reason": "Không còn nhu cầu sử dụng dịch vụ"
}
```

* **Kỳ vọng:** `200 OK`, trả về số `revokedRefreshTokens`, `revokedConsents`, `deletedAddresses` đã xử lý; giữ nguyên `userId` trong DB nhưng `phone_number` đổi thành `DEL_<16_hex>`, `email = null`, `full_name = "Người dùng đã xóa"`.

### \[ \] 8.2. Xác nhận `CUSTOMER` đã xóa không thể Login lại

* **Request:** `POST {{baseUrl}}/api/v1/auth/login`
* **Headers:** `X-Internal-Token`
* **Body:** `{"phoneNumber": "0912345678", "password": "Customer@123"}`
* **Kỳ vọng:** `401 Unauthorized` (và SĐT `0912345678` có thể đăng ký mới lại bình thường).

### \[ \] 8.3. `ADMIN` ẩn danh tài khoản `STAFF`

* **Request:** `POST {{baseUrl}}/api/v1/privacy/admin/users/{{staffUserId}}/anonymize`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body:**

```json
{
  "reason": "Nhân sự nghỉ việc và yêu cầu xóa dữ liệu cá nhân"
}
```

* **Kỳ vọng:** `200 OK`, Avatar trên Cloudinary tự bị xóa, các ca `SCHEDULED` tương lai chuyển `CANCELLED`, `cccd_masked = "************"`, toàn bộ Refresh Token bị thu hồi.

### \[ \] 8.4. Xác nhận không thể giải mã CCCD của `STAFF` đã ẩn danh

* **Request:** `POST {{baseUrl}}/api/v1/admin/staff/{{staffUserId}}/cccd/reveal`
* **Headers:** `X-Internal-Token`, `X-User-Id: {{adminUserId}}`, `X-User-Role: ADMIN`
* **Body:** `{"reason": "Kiểm tra sau khi ẩn danh"}`
* **Kỳ vọng:** `410 Gone` (`Dữ liệu CCCD của nhân sự này đã bị ẩn danh`).