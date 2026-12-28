# Rà soát & báo cáo Task Ngày 10 — Tiện ích tài khoản mở rộng (Lịch sử Consent, quản lý phiên đăng nhập và tổng hợp ca tháng)

- **Ngày rà soát & cập nhật:** 28/12/2026 (lượt 1: rà soát; lượt 2: triển khai nhóm P1 + bổ sung test + cập nhật báo cáo)
- **Task:** STT 7 (Ngày 10) — `[FE] [Đệm S2] Tiện ích tài khoản mở rộng: Lịch sử Consent, quản lý phiên đăng nhập và tổng hợp ca tháng` — COULD, 2 điểm
- **Lịch kế hoạch:** Ngày 10 (`25/12/2026`, 1 ngày đệm thật S2). Ngày cập nhật `28/12/2026` đã sang Ngày 11 (đầu Sprint 3, chuẩn bị vào Task 8 `payment-service`).
- **Nhánh & mốc code:** `feat/infra-p0`, HEAD `3032a66`; các thay đổi lượt 2 đang ở working tree **chưa commit** (xem mục 6 để chia commit).
- **Yêu cầu nộp:** Link — cụm màn hình tiện ích tài khoản và lịch sử ca hoạt động trên staging HTTPS / APK
- **Điều kiện kiểm soát nhịp:** `[Mục tiêu] Hiển thị lịch sử đồng ý chính sách và thống kê ca (cắt ngay nếu Task 4–6 trễ để bảo vệ nhịp S3).`

---

## 1. Tóm tắt trạng thái sau rà soát & triển khai P1

Lượt 1 rà soát ghi nhận cả 3 tiểu mục của Task Ngày 10 **đã có khung code lõi** từ các commit trước (`25b9aaf`, `4ae980d`, `39db961`, `3032a66`) nhưng còn lỗi hiển thị/UX, thiếu test và chưa nghiệm thu Link. Lượt 2 (28/12/2026) đã triển khai toàn bộ nhóm **P1** (trừ các hạng mục P3 chủ động defer), bổ sung **17 test mới** (11 backend + 6 frontend helper, nâng 32 test FE) và kiểm chứng lại toàn bộ typecheck/lint/test/build.

| Phạm vi | Kết quả sau lượt 2 |
|---|---|
| 1. Danh sách phiên bản chính sách đã đồng ý/thu hồi | **Đạt (code + test)** — `ConsentHistoryPage` đã tách nhánh loading/error/empty, có nút làm mới & "Thử lại", bộ lọc `Tất cả / Đang hiệu lực / Đã thu hồi` kèm số lượng, badge `Phiên bản hiện hành`/`Phiên bản cũ` theo `CURRENT_POLICY_VERSION`, `Dialog` xác nhận trước khi thu hồi; helper thuần `lib/consentHistory.ts` + 6 test; backend +4 test cho `listMyConsents`/`revoke`. |
| 2. Nút đăng xuất mọi thiết bị & quản lý phiên đăng nhập | **Đạt (code + test)** — `LogoutDialog` tái sử dụng cho `AccountPage` (nút riêng "Đăng xuất khỏi mọi thiết bị"), `AdminLayout` (mở dialog chọn thiết bị này / mọi thiết bị) và `AdminSessionsPage` (nút "Đăng xuất khỏi mọi thiết bị"); sửa nợ `LogoutRequest.@NotBlank` để `logoutAll=true` chạy được khi thiếu `refreshToken`, fallback thu hồi theo `X-Session-Id`; `AuthContext.logout` chỉ gọi API khi có token hoặc `allDevices`; backend +2 test service +3 test controller. |
| 3. Màn hình thợ xem số ca đã trực trong tháng | **Đạt (code + test)** — `StaffShiftsPage` dùng helper thuần `lib/shiftStats.ts`: thẻ hero "Số ca đã trực trong tháng" (`COMPLETED + CHECKED_IN`), đủ 5 thẻ (Sắp trực/Tổng/Đã hoàn thành/Đang trực/Đã hủy), phân bổ theo 5 khung ca (kể cả NIGHT qua 00:00), bộ lọc trạng thái, nút "Tháng này"/làm mới/"Thử lại"; xoá dữ liệu tháng cũ khi đổi tháng hoặc lỗi API; bỏ map `REGISTERED` không tồn tại; FE +9 test helper; BE +2 test `listMyShifts` (gồm validate `fromDate <= toDate`). |
| 4. Đầu ra "Cụm màn hình tiện ích tài khoản và lịch sử ca" | **Đạt** — đủ 5 màn (`AccountPage`, `ConsentHistoryPage`, `DeviceSessionsPanel`, `StaffShiftsPage`, `AdminSessionsPage`); `AccountPage` có thêm link nhanh "Lịch ca & thống kê tháng" cho `STAFF` trỏ `/staff`. |
| 5. Yêu cầu nộp: Link nghiệm thu staging HTTPS / APK | **Chưa đạt** — chưa có link staging HTTPS, chưa chạy E2E/ghi biên bản ảnh chụp cho luồng Ngày 10; các nợ runtime của Task 4–6 (SMTP thật, staging HTTPS, build/cài APK) vẫn còn; Docker Desktop daemon không khả dụng trong lượt này nên chưa kiểm chứng lại cụm container. |
| **Tổng ước lượng Task Ngày 10** | **Code + unit test: ~95%** (typecheck/lint/build xanh, 32 test FE + 115 test BE xanh); **nghiệm thu Link/E2E: 0%** → **tổng thể ~85–90%**, còn nợ duy nhất phần nghiệm thu runtime/Link. |

### Đã kiểm chứng trong môi trường local (28/12/2026 — sau khi triển khai P1)

- `cd client-app; npm.cmd run typecheck` → **exit 0** (`tsc -b`).
- `npm.cmd run lint` (`oxlint .`) → **0 lỗi, 2 cảnh báo** (chỉ còn 2 cảnh báo export biến thể shadcn `button.tsx`, `badge.tsx` có sẵn từ Ngày 9; 3 cảnh báo react-compiler phát sinh khi sửa page đã được xử lý).
- `npm.cmd run test` (Vitest 5.1.2) → **5 file, 32/32 test pass**: `env` (5), `imageCompressor` (6), `addressFormat` (6), `shiftStats` (9), `consentHistory` (6).
- `npm.cmd run build:staging` → **exit 0** cả `dist/mobile` và `dist/admin` (còn cảnh báo chunk admin ~610,2 kB > 500 kB, nợ Phase 2 từ Ngày 9).
- `cd backend; .\gradlew.bat :user-staff-service:test --console=plain` → **BUILD SUCCESSFUL**, **26 suite / 115 test, 0 failure, 0 error, 1 skipped** (tăng 11 test so với 104 trước lượt 2; test skip là test cần Postgres/Testcontainers có sẵn từ trước).
- **Chưa chạy lại cụm Docker local** trong lượt này vì Docker Desktop daemon không khả dụng (`failed to connect to the docker API at npipe:////./pipe/dockerDesktopLinuxEngine`); chưa kiểm chứng E2E UI, SMTP thật, staging HTTPS hay APK.

---

## 2. Đối chiếu từng yêu cầu chi tiết Task Ngày 10

| # | Yêu cầu | Trạng thái | Minh chứng & khoảng trống còn lại |
|---|---|---|---|
| 1 | Danh sách các phiên bản chính sách đã đồng ý/thu hồi | **Đạt (code + test)** | **BE:** `ConsentController.listMine` (`GET /api/v1/consents?activeOnly=false`) → `ConsentServiceImpl.listMyConsents` lấy `findByUserIdOrderByAcceptedAtDesc`; `accept` khi nâng `policy_version` đóng bản cũ bằng `revokedAt = now` (không xoá chứng cứ); `revoke` đặt `revokedAt` cho bản active. Đã bổ sung test `listMyConsents` (giữ bản ghi đã thu hồi, truy vấn activeOnly) và `revoke` (có/không có bản active).<br>**FE:** `ConsentHistoryPage` (`/customer/consents/history`, `/staff/consents/history`) tách rõ nhánh loading / error (có "Thử lại") / empty / filtered-empty; hiển thị `CONSENT_TITLES`, badge `Đang hiệu lực`/`Đã thu hồi`, `policyVersion`, thời điểm xác nhận/thu hồi; bộ lọc `Tất cả / Đang hiệu lực / Đã thu hồi` kèm số lượng (`summarizeConsents`), badge `Phiên bản hiện hành`/`Phiên bản cũ` (`isCurrentPolicyVersion` so khớp `CURRENT_POLICY_VERSION`), `Dialog` xác nhận trước khi thu hồi; helper `lib/consentHistory.ts` + `tests/consentHistory.test.ts` (6 test).<br>**Còn nợ (P3 defer):** chưa có cột lý do thu hồi (`revoke_reason`) để phân biệt thu hồi chủ động vs đóng do nâng `policy_version`; chưa có component test DOM (không thêm jsdom/RTL). |
| 2 | Nút đăng xuất mọi thiết bị | **Đạt (code + test)** | **BE:** `AuthController.logout` (`POST /api/v1/auth/logout`, body `{refreshToken, logoutAll}`) → `AuthServiceImpl.logout`: `logoutAll=true` gọi `revokeAllSessionsAndTokens(currentUserId, now, LOGGED_OUT, USER_LOGOUT_ALL, USER_LOGOUT_ALL)`; đã bỏ `@NotBlank` trên `LogoutRequest.refreshToken`, chỉ hash/tra token khi không blank và fallback thu hồi theo `currentSessionId` (header `X-Session-Id`); ngoài ra có `GET /api/v1/auth/devices` và `POST /api/v1/auth/devices/{sessionId}/logout`. Test mới: `logoutAll` thu hồi mọi phiên/token, logout không có refresh token vẫn thu hồi phiên hiện tại, controller test xác nhận body `{"logoutAll":true}` và refresh token rỗng trả 200 (không còn 400) + chặn thiếu `X-Internal-Token` 403.<br>**FE:** `LogoutDialog` tái sử dụng (`choose`/`single`/`all`, spinner đúng nút đang xử lý); `AccountPage` có 2 nút rõ ràng "Đăng xuất khỏi thiết bị này" và "Đăng xuất khỏi mọi thiết bị"; `AdminLayout` mở `LogoutDialog` chọn chế độ; `AdminSessionsPage` có nút "Đăng xuất khỏi mọi thiết bị"; `AuthContext.logout` chỉ gọi `authApi.logout` khi `refreshToken || allDevices`, tránh 400 âm thầm; `DeviceSessionsPanel` vẫn hiển thị phiên hiện tại, đăng xuất từ xa từng phiên và lịch sử phiên kèm lý do (`USER_LOGOUT_ALL` = "Đăng xuất mọi thiết bị").<br>**Còn nợ nhỏ:** chưa bổ sung unit test backend cho `listDevices` (sắp xếp active trước, cờ `current`); chưa có component test FE và chưa E2E 2 thiết bị thật. |
| 3 | Màn hình thợ xem số ca đã trực trong tháng | **Đạt (code + test)** | **BE:** `StaffShiftController.listMine` (`GET /api/v1/staff/me/shifts?fromDate=&toDate=`, `@PreAuthorize("hasRole('STAFF')")`) → `ShiftServiceImpl.listMyShifts` trả `WorkShiftResponse(id, shiftDate, shiftSlot, startAt, endAt, status, checkinId)` theo `shiftDate` trong khoảng inclusive, đã validate `fromDate <= toDate` (400 nếu ngược). Test mới: map đúng `shiftSlot/status/startAt/endAt/checkinId`, chặn khoảng ngày ngược.<br>**FE:** `StaffShiftsPage` tại `/staff` dùng helper thuần `lib/shiftStats.ts`: chọn tháng trước/sau, nút "Tháng này" khi không ở tháng hiện tại, nút làm mới; xoá `shifts` và hiển thị `—` cho mọi chỉ số khi đang tải/lỗi (không giữ số liệu tháng cũ); thẻ hero **"Số ca đã trực trong tháng"** = `COMPLETED + CHECKED_IN` (`stats.worked`) kèm dòng tổng hợp; đủ 5 thẻ `Sắp trực (đã đăng ký)` / `Tổng ca đăng ký` / `Đã hoàn thành` / `Đang trực` / `Đã hủy`; bảng phân bổ ca đã trực theo 5 khung ca (`Sáng/Trưa/Chiều/Tối/Đêm`, ca Đêm 22:00–06:00 ghi `(qua 00:00)`); bộ lọc trạng thái `Tất cả / Đã trực / Sắp trực / Đã hủy` kèm số lượng; tách nhánh loading / error (có "Thử lại") / empty / filtered-empty; danh sách ca cuối tháng ca đêm vẫn hiển thị `(Qua 00:00 hôm sau)`; `STATUS_META` chỉ còn 4 trạng thái thực (`SCHEDULED, CHECKED_IN, COMPLETED, CANCELLED`). Helper + `tests/shiftStats.test.ts` (9 test: `getMonthRange` tháng 12/2026, tháng 2 nhuận/không nhuận, tháng 1; `formatMonthLabel`, `formatShiftDateVN`, `mapShift` ca NIGHT + chuẩn hoá lowercase, `computeMonthlyShiftStats` rỗng/đủ trạng thái, `filterShifts`). |
| 4 | Đầu ra: Cụm màn hình tiện ích tài khoản và lịch sử ca | **Đạt** | Cụm màn hình gồm `AccountPage`, `ConsentHistoryPage`, `DeviceSessionsPanel`, `StaffShiftsPage`, `AdminSessionsPage`; điều hướng qua bottom nav/sidebar admin; `AccountPage` đã thêm lối tắt riêng cho `STAFF`: "Lịch ca & thống kê tháng" → `/staff` (guard theo `isStaff`), gắn cụm tiện ích tài khoản với lịch sử ca. |
| 5 | Yêu cầu nộp: Link (staging HTTPS / APK) & E2E | **Chưa đạt** | Chưa có link staging HTTPS và biên bản/ảnh chụp E2E cho Ngày 10. Ngày 9 cũng còn nợ staging HTTPS thật, SMTP thật, build/cài APK; lượt này Docker daemon không chạy nên chưa kiểm chứng lại cụm 6 container. |

---

## 3. Đã thực hiện trong lượt triển khai P1 (28/12/2026)

### 3.1 Frontend (`client-app`)

- **Helper thuần mới:**
  - `src/lib/shiftStats.ts`: metadata 5 khung ca (NIGHT 22:00–06:00 `crossesMidnight: true`), `SHIFT_STATUS_META` (chỉ 4 trạng thái thực), `getMonthRange`, `formatMonthLabel`, `formatShiftDateVN`, `mapShift`, `computeMonthlyShiftStats` (`total/worked/completed/checkedIn/scheduled/cancelled` + `bySlot`), `filterShifts`.
  - `src/lib/consentHistory.ts`: `CONSENT_TITLES`, `getConsentTitle`, `summarizeConsents`, `filterConsentHistory` (`ALL/ACTIVE/REVOKED`), `isCurrentPolicyVersion` (so khớp sau `trim()`), `formatConsentDateTime`.
  - `src/services/staffApi.ts`: chuyển `SLOT_META`/`mapShift`/`StaffShiftItem` sang `lib/shiftStats.ts`, re-export type; giữ nguyên `listMyShifts`.
- **Component & màn hình:**
  - `src/components/LogoutDialog.tsx` (mới): dialog đăng xuất dùng chung, `intent = 'single' | 'all' | 'choose'`, spinner riêng cho từng hành động.
  - `src/pages/staff/StaffShiftsPage.tsx`: viết lại theo mục 2 (#3) — thẻ hero "Số ca đã trực trong tháng", đủ 5 thẻ, phân bổ khung ca, bộ lọc trạng thái, lỗi/thử lại/làm mới, nút "Tháng này", reset dữ liệu khi đổi tháng.
  - `src/pages/privacy/ConsentHistoryPage.tsx`: viết lại theo mục 2 (#1) — tách loading/error/empty, bộ lọc kèm số lượng, badge phiên bản hiện hành/cũ, dialog xác nhận thu hồi, làm mới/thử lại.
  - `src/pages/account/AccountPage.tsx`: 2 nút đăng xuất rõ ràng qua `LogoutDialog`; thêm link "Lịch ca & thống kê tháng" cho `STAFF`.
  - `src/layouts/AdminLayout.tsx`: nút đăng xuất trên header mở `LogoutDialog` (chọn thiết bị này / mọi thiết bị).
  - `src/pages/admin/AdminSessionsPage.tsx`: thêm nút "Đăng xuất khỏi mọi thiết bị" + `LogoutDialog`, giữ `DeviceSessionsPanel`.
  - `src/contexts/AuthContext.tsx`: `logout` chỉ gọi `authApi.logout` khi `refreshToken || allDevices`.
- **Test mới:**
  - `tests/shiftStats.test.ts` (9 test).
  - `tests/consentHistory.test.ts` (6 test).

### 3.2 Backend (`backend/user-staff-service`)

- `src/main/java/com/homesos247/user/auth/dto/AuthDtos.java`: bỏ `@NotBlank` trên `LogoutRequest.refreshToken` (giữ `toString()` che token).
- `src/main/java/com/homesos247/user/auth/service/impl/AuthServiceImpl.java`: `logout` chỉ hash/tra refresh token khi không blank; nếu thiếu token thì fallback thu hồi theo `currentSessionId`; nhánh `logoutAll=true` giữ nguyên.
- `src/main/java/com/homesos247/user/shift/service/impl/ShiftServiceImpl.java`: `listMyShifts` trả 400 khi `fromDate > toDate`.
- **Test mới (11 test):**
  - `src/test/java/.../auth/AuthServiceRotationTest.java` (+2): `logout(logoutAll=true)` thu hồi mọi phiên active + mọi refresh token với `USER_LOGOUT_ALL`; `logout` không có refresh token vẫn thu hồi phiên hiện tại.
  - `src/test/java/.../auth/controller/AuthLogoutControllerTest.java` (mới, +3): `POST /api/v1/auth/logout` với `{"logoutAll":true}` trả 200 & delegate đúng `userId/sessionId`; refresh token rỗng trả 200 thay vì 400; thiếu `X-Internal-Token` trả 403 `FORBIDDEN_BYPASS`.
  - `src/test/java/.../consent/service/ConsentServiceTest.java` (+4): `listMyConsents(false)` giữ bản ghi đã thu hồi; `listMyConsents(true)` dùng truy vấn active; `revoke` đánh dấu `revokedAt` và trả số lượng; `revoke` khi không có bản active trả 0, không lưu.
  - `src/test/java/.../shift/ShiftOvernightAndChainTest.java` (+2): `listMyShifts` map đúng trường ca NIGHT; `fromDate > toDate` ném 400.

---

## 4. Còn nợ / chưa làm được trong lượt này

1. **Nghiệm thu Link & runtime (chặn nộp bài):** chưa có link staging HTTPS, chưa chạy E2E UI, chưa chụp ảnh/ghi biên bản; Docker Desktop daemon không khả dụng nên không chạy lại được cụm 6 container, `infra/scripts/smoke-services.sh`, SMTP thật hay build/cài APK (vẫn thiếu môi trường JDK 21 + Android SDK như báo cáo Ngày 9).
2. **Test chưa bổ sung:** unit test backend cho `listDevices` (thứ tự active trước, đánh dấu `current`); component/DOM test cho các dialog/page phía FE (chủ ý không thêm `jsdom`/`@testing-library/react` để tránh phình dependency — test FE hiện là test helper thuần TypeScript).
3. **Chủ động defer (P3) để bảo vệ nhịp S3:**
   - Không thêm endpoint backend tổng hợp ca tháng riêng (tối đa 155 bản ghi/tháng, tổng hợp ở client).
   - Không thêm cột `revoke_reason` vào `user_consents`, không chuyển `CURRENT_POLICY_VERSION` thành API cấu hình động.
   - Không code-split bundle (admin chunk ~610,2 kB) và không mã hoá token Preferences (nợ Phase 2).
4. **Chưa commit:** toàn bộ thay đổi đang ở working tree chờ commit theo gợi ý mục 6. File `docs/yeu_cau.md` là file chưa track có sẵn từ trước, không thuộc lượt này.

---

## 5. Lưu ý nhịp Sprint 2 → Sprint 3, đề xuất tiếp theo & checklist E2E

### 5.1 Nhịp Sprint 2 → Sprint 3

1. Task Ngày 10 là COULD (2 điểm) trên ngày đệm thật S2; phần code + test đã khép, **không nên mở rộng thêm tính năng** để bảo vệ nhịp S3.
2. **Mốc 28/12/2026:** Ngày 11 (đầu Sprint 3) là mốc bắt đầu Task 8 (`payment-service`: Ví 2 túi, `payment_allocations`, VietQR + webhook thật `provider_tx_id`, API doanh thu 2 dòng) và cần chốt tài khoản webhook payOS/SePay.
3. **Nợ runtime Task 4–6 chưa khép:** staging HTTPS thật, Gmail SMTP thật, build/cài APK, biên bản E2E. Theo tinh thần *"cắt ngay nếu Task 4–6 trễ để bảo vệ nhịp S3"*, ưu tiên chuyển sang Task 8 và chỉ dành một khung giờ giới hạn để khép nợ runtime.

### 5.2 P0 còn lại (làm ngay)

1. Commit các thay đổi lượt 2 theo gợi ý mục 6 và đóng băng phạm vi code Task Ngày 10.
2. Chuyển trọng tâm sang Task 8 (`payment-service`, Ngày 11–12); xác nhận tài khoản webhook payOS/SePay thật.
3. Khép nợ runtime chặn nghiệm thu chung (Ngày 9 + Ngày 10) trong khung giờ giới hạn: bật Docker Compose local + `infra/scripts/smoke-services.sh`; cấu hình `EMAIL_PROVIDER=smtp` thật (hoặc SMTP sandbox), deploy `dist/admin` + kiểm chứng `https://staging.homesos247.vn`; chuẩn bị JDK 21 + Android SDK để build APK; chạy checklist E2E dưới đây và dán Link vào báo cáo nghiệm thu.

### 5.3 Checklist nghiệm thu E2E Ngày 10 (khi staging HTTPS / APK sẵn sàng)

1. **Lịch sử đồng ý chính sách:** đăng nhập Customer/Staff → đồng ý mục Consent → thu hồi → mở **Lịch sử đồng ý chính sách** từ Tài khoản: kiểm tra hiển thị đúng `policyVersion`, `acceptedAt`, `revokedAt`, badge trạng thái/phiên bản; thử whitelist nhiều `policyVersion` để thấy bản cũ được đóng bằng `revokedAt` thay vì bị xoá; kiểm tra dialog xác nhận thu hồi.
2. **Đăng xuất mọi thiết bị:** đăng nhập cùng tài khoản trên 2 phiên/2 client (hoặc 1 Web + 1 APK/thiết bị khác) → ở thiết bị hiện tại bấm **Đăng xuất khỏi mọi thiết bị** → xác nhận thiết bị kia bị đẩy về `/login` khi gọi API kế tiếp hoặc tối đa 30 giây (`AuthContext` poll `auth/me`), lịch sử phiên ghi lý do `USER_LOGOUT_ALL`; kiểm tra tương tự với nút trong `AdminLayout`/`AdminSessionsPage`.
3. **Thống kê ca tháng của thợ:** tạo dữ liệu thợ có ca đủ 4 trạng thái (`SCHEDULED`, `CHECKED_IN`, `COMPLETED`, `CANCELLED`) và 1 ca `NIGHT` ngày cuối tháng (qua 00:00 sang tháng sau) → mở `/staff` (và link từ Tài khoản) kiểm tra số liệu tháng khớp DB, thẻ "Số ca đã trực trong tháng", phân bổ khung ca, nhãn `(Qua 00:00 hôm sau)`, chuyển tháng trước/sau không bị sót/lẫn dữ liệu tháng cũ.
4. Chụp ảnh màn hình + ghi biên bản, lưu link staging/APK làm minh chứng nộp **Link** cho Task Ngày 10 và gộp cùng biên bản Ngày 9.

### 5.4 P3 — Không làm bây giờ (defer Phase 2)

- Không thêm endpoint backend tổng hợp ca tháng riêng.
- Chưa thêm trường lý do thu hồi vào `user_consents` / API config động cho `CURRENT_POLICY_VERSION`.
- Chưa tối ưu code-split bundle ~610 kB và mã hoá token Preferences.

---

## 6. Lệnh kiểm chứng, gợi ý chia commit & tài liệu tham chiếu

```powershell
# Frontend (đã chạy xanh sau lượt 2 — 28/12/2026)
cd client-app
npm.cmd run typecheck          # exit 0
npm.cmd run lint               # 0 lỗi, 2 cảnh báo shadcn (có sẵn)
npm.cmd run test               # 5 file, 32/32 test pass
npm.cmd run build:staging      # exit 0: dist/mobile + dist/admin (cảnh báo chunk ~610.2 kB)

# Backend user-staff-service (đã chạy xanh sau lượt 2 — 28/12/2026)
cd ..\backend
.\gradlew.bat :user-staff-service:test --console=plain   # BUILD SUCCESSFUL: 115 test, 0 lỗi, 1 skip

# Runtime / E2E (cần Docker Desktop + staging HTTPS + SMTP/APK)
docker compose --env-file .env up --build -d
bash infra/scripts/smoke-services.sh
```

**Gợi ý chia commit trên nhánh `feat/infra-p0`:**

```powershell
git add client-app/src/lib/shiftStats.ts client-app/src/lib/consentHistory.ts client-app/src/services/staffApi.ts
git commit -m "refactor(client-app): extract pure shift and consent history helpers"

git add client-app/src/pages/staff/StaffShiftsPage.tsx client-app/src/pages/privacy/ConsentHistoryPage.tsx
git commit -m "feat(client-app): monthly shift stats and consent history evidence UI"

git add client-app/src/components/LogoutDialog.tsx client-app/src/pages/account/AccountPage.tsx client-app/src/pages/admin/AdminSessionsPage.tsx client-app/src/layouts/AdminLayout.tsx client-app/src/contexts/AuthContext.tsx
git commit -m "feat(client-app): logout-all-devices dialog across account and admin"

git add client-app/tests/shiftStats.test.ts client-app/tests/consentHistory.test.ts
git commit -m "test(client-app): cover shift stats and consent history helpers"

git add backend/user-staff-service/src/main/java/com/homesos247/user/auth/dto/AuthDtos.java backend/user-staff-service/src/main/java/com/homesos247/user/auth/service/impl/AuthServiceImpl.java backend/user-staff-service/src/main/java/com/homesos247/user/shift/service/impl/ShiftServiceImpl.java backend/user-staff-service/src/test/java/com/homesos247/user/auth/AuthServiceRotationTest.java backend/user-staff-service/src/test/java/com/homesos247/user/auth/controller/AuthLogoutControllerTest.java backend/user-staff-service/src/test/java/com/homesos247/user/consent/service/ConsentServiceTest.java backend/user-staff-service/src/test/java/com/homesos247/user/shift/ShiftOvernightAndChainTest.java
git commit -m "fix(user-staff): allow logout-all without refresh token and validate shift range"

git add docs/bao_cao_ra_soat_ngay10_tien_ich_tai_khoan.md
git commit -m "docs: update day 10 account utilities review report"

git push origin feat/infra-p0
```

Lưu ý: không commit `.env`, keystore, `dist/`; `docs/yeu_cau.md` đang untracked có sẵn từ trước, không đưa vào commit trừ khi bạn muốn thêm.

**Mã nguồn liên quan đã đối chiếu:**
- `client-app/src/lib/shiftStats.ts`, `client-app/src/lib/consentHistory.ts`, `client-app/tests/shiftStats.test.ts`, `client-app/tests/consentHistory.test.ts`
- `client-app/src/pages/privacy/ConsentHistoryPage.tsx`, `ConsentsPage.tsx`
- `client-app/src/pages/account/AccountPage.tsx`, `client-app/src/components/DeviceSessionsPanel.tsx`, `client-app/src/components/LogoutDialog.tsx`
- `client-app/src/pages/staff/StaffShiftsPage.tsx`, `client-app/src/services/staffApi.ts`
- `client-app/src/contexts/AuthContext.tsx`, `client-app/src/routes/AppRouter.tsx`
- `client-app/src/layouts/{StaffLayout,CustomerLayout,AdminLayout}.tsx`, `client-app/src/pages/admin/AdminSessionsPage.tsx`
- `backend/user-staff-service/src/main/java/com/homesos247/user/consent/controller/ConsentController.java`, `consent/service/impl/ConsentServiceImpl.java`
- `backend/user-staff-service/src/main/java/com/homesos247/user/auth/controller/AuthController.java`, `auth/service/impl/AuthServiceImpl.java`, `auth/dto/AuthDtos.java`
- `backend/user-staff-service/src/main/java/com/homesos247/user/shift/controller/StaffShiftController.java`, `shift/service/impl/ShiftServiceImpl.java`
- `backend/user-staff-service/src/test/java/com/homesos247/user/{auth/AuthServiceRotationTest,auth/controller/AuthLogoutControllerTest,consent/service/ConsentServiceTest,shift/ShiftOvernightAndChainTest}.java`
- `docs/bao_cao_ra_soat_ngay9_client_app.md`, `docs/bao_cao_tien_do_ngay7_8.md`, `README.md`

---

## 7. Kết luận

Sau lượt triển khai P1, phần code và unit test của Task Ngày 10 (`COULD`) đã **đạt ~95%**: cả 3 tiểu mục đều có giao diện/API hoàn chỉnh, đã bổ sung kiểm thử hồi quy (32 test FE + 115 test BE, typecheck/lint/build đều xanh) và khép các lỗi rủi ro chính sách/ca tháng/đăng xuất mọi thiết bị. Điểm chưa đạt duy nhất của yêu cầu nộp là **Link nghiệm thu staging HTTPS / APK + biên bản E2E**, đang bị chặn bởi Docker Desktop không khả dụng và các nợ runtime Task 4–6 (staging HTTPS, SMTP thật, JDK 21 + Android SDK). Ưu tiên hiện tại: commit theo gợi ý mục 6, đóng băng phạm vi code Ngày 10 và chuyển trọng tâm sang Task 8 (`payment-service`, Sprint 3), đồng thời khép nợ E2E/runtime trong khung giờ giới hạn.
