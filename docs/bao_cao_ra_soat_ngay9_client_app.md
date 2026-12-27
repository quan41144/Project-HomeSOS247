# Rà soát, xử lý khoảng trống & báo cáo Task Ngày 9 — Khung client-app (Mobile APK + Web Admin)

- **Ngày rà soát & cập nhật:** 27/12/2026
- **Task:** `[FE] Khung client-app (React + shadcn/ui + Capacitor) và UI Auth, Consent, Sổ địa chỉ` — MUST, 2 điểm, Ngày 9
- **Nhánh:** `feat/infra-p0` (tiếp sau `4ae980d` và `0467b40`; commit client-app: `39db961`; hotfix khi chạy cụm local: `2cca896`)
- **Yêu cầu nộp:** Link — ứng dụng mở qua HTTPS staging chạy trọn luồng đăng ký, consent và sổ địa chỉ

---

## 1. Tóm tắt trạng thái sau xử lý

| Phạm vi | Trước lượt này | Sau lượt này |
|---|---|---|
| Yêu cầu code/khung chức năng (11 mục) | ~85% | **Đạt 100% phần code** — đủ cả 11 mục (Capacitor Android đã dựng project native) |
| Lint / Test / Build tách cổng | Lint hỏng, 0 test, 1 thư mục `dist` | **Lint 0 lỗi (2 cảnh báo shadcn), 17 test pass, `dist/mobile` + `dist/admin` tách biệt** |
| Nghiệm thu đầu ra staging HTTPS / APK thật | Chưa đạt | **Chưa đạt trọn gói** — cụm backend Docker local đã chạy 6/6 container healthy + Vite dev :5173/:5174 hoạt động; còn thiếu xác minh Gmail SMTP thật, staging HTTPS thật và build/cài APK |
| Tổng ước lượng Task Ngày 9 | ~75% | **~90%** (phần code/config đã xong; runtime local sẵn sàng; còn chạy E2E SMTP/staging HTTPS + build/cài APK thật) |

**Đã kiểm chứng trong môi trường local (27/12/2026):**
- `npm run typecheck` (`tsc -b`) → exit 0.
- `npm run lint` (`oxlint .`) → **0 lỗi, 2 cảnh báo** (`button.tsx`, `badge.tsx` của shadcn export kèm biến thể — không ảnh hưởng chức năng).
- `npm run test` (Vitest 5.1.2) → **3 file, 17 test pass** (`env`, `imageCompressor`, `addressFormat`).
- `npm run build:staging` → `build:mobile` ra `dist/mobile/`, `build:admin` ra `dist/admin/` (không ghi đè nhau; cả hai exit 0).
- `npx cap sync android` → thành công (copy web assets từ `dist/mobile`, cập nhật plugin `@capacitor/preferences@9.0.3`).
- Bundle `dist/mobile` có `VITE_API_BASE_URL=https://staging.homesos247.vn`; `.env.mobile.example`/`.env.admin.example` không bị `.gitignore` bỏ qua.
- Cụm backend Docker local (WSL): **6/6 container healthy** (`homesos-postgres`, `homesos-user-staff`, `homesos-commerce`, `homesos-payment`, `homesos-ai`, `homesos-api-gateway`), `http://localhost:8080/actuator/health` trả `UP`; `dev:mobile` (`http://localhost:5173`) và `dev:admin` (`http://localhost:5174`) trả HTTP 200, proxy `/api/v1/auth/me` trả 401 đúng kỳ vọng.
- Sửa blocker local (`2cca896`): `MailHealthIndicator` của Spring Boot fail khi `EMAIL_PROVIDER=log` (`MAIL_HOST` trống) → đặt `management.health.mail.enabled=${MAIL_HEALTH_ENABLED:false}` trong `application.yml`, `docker-compose.yml`, `.env.example`.
- **Chưa kiểm chứng**: gửi/nhận email xác minh thật qua Gmail SMTP (cần App Password), bấm trọn luồng UI với biên bản/ảnh chụp, build/cài APK, deploy staging HTTPS thật.


---

## 2. Đối chiếu từng yêu cầu Task Ngày 9

| # | Yêu cầu | Trạng thái | Minh chứng & ghi chú |
|---|---|---|---|
| 1 | React + Vite + Tailwind + shadcn/ui | **Đạt** | React 19, Vite 8, Tailwind v4, shadcn `base-nova`/base-ui; đã chuẩn hóa component `Dialog` (center + bottom sheet), `PasswordInput`. |
| 2 | Capacitor Android | **Đạt phần code** | `capacitor.config.ts` (`appId vn.homesos247.app`, `appName HomeSOS 247`, `webDir dist/mobile`, `androidScheme https`, `cleartext false`) + project `client-app/android/` (`cap add android` + `cap sync android` thành công). Manifest có `INTERNET`, tắt `allowBackup` và `usesCleartextTraffic`. **Chưa build APK** vì máy không có Android SDK/JDK21. |
| 3 | `axiosClient` Auto Refresh Token | **Đạt** | Giữ nguyên: Bearer + device headers, gộp refresh đồng thời, retry request 401, nhận `DEVICE_REPLACED`/`SESSION_REVOKED` xóa token + phát event. |
| 4 | `AuthContext`, `ProtectedRoute` | **Đạt** | Tách `AuthContext` sang `contexts/authContextValue.ts`, `useAuth` sang `hooks/useAuth.ts`, helper `lib/routes.ts`; thêm hủy request khi unmount ở bước khôi phục phiên. |
| 5 | 3 layout `CustomerLayout`, `StaffLayout`, `AdminLayout` | **Đạt** | `MobileAppShell` dùng chung cho Customer/Staff; `AdminLayout` responsive (sidebar desktop + drawer mobile, breadcrumb, thông tin admin, đăng xuất). Bỏ link/routes placeholder Admin chết; giữ placeholder `Check-in ca trực` cho Staff. |
| 6 | Cờ `VITE_APP_TARGET=mobile \| admin` | **Đạt** | `resolveAppTarget(raw, mode)` fallback theo Vite mode; chuẩn hóa `API_BASE_URL` bỏ `/` cuối; thêm `.env.mobile.example`/`.env.admin.example` được track; `vite.config.ts` tách `dist/mobile`/`dist/admin`; `dev:mobile` dùng proxy local; CI Node 22 chạy lint + test + 2 build + kiểm tra output. |
| 7 | Màn hình Đăng nhập / Đăng ký | **Đạt** | `LoginPage` (mobile + admin), `RegisterPage`, `VerifyEmailPage`, `ChangePasswordPage`; giao diện đồng nhất, responsive desktop lẫn mobile, nút hiện/ẩn mật khẩu có `aria-label`/`aria-pressed`, input `h-11 rounded-xl text-base`. |
| 8 | Consent riêng, chưa tick sẵn | **Đạt** | `ConsentsPage` giữ `checkedMap` rỗng ban đầu, chỉ bật khi người dùng tích; hiển thị `CURRENT_POLICY_VERSION`, trạng thái hiệu lực, thu hồi; `ConsentHistoryPage` hiển thị thêm `policyVersion`. |
| 9 | Sổ đa địa chỉ Phường/Xã Hà Nội (nhãn quận cũ phụ) | **Đạt** | Thêm `lib/addressFormat.ts` (`formatOldDistrict`, `formatWardSubtitle`, `getOldDistrictName`) sửa lỗi lặp `(cũ) cũ`; bottom sheet chuyển sang `Dialog` accessible (Escape, focus, scroll trong sheet, Hủy/lưu dính đáy); `window.confirm` thay bằng Dialog xác nhận xóa; tìm phường có debounce + chống race (`cancelled`), đổi text tự bỏ chọn phường cũ, thẻ tóm tắt phường đã chọn + nút "Đổi". |
| 10 | Nén/resize ảnh cạnh dài ≤ 1600 px phía client | **Đạt** | `calculateTargetDimensions` thuần (có test), kiểm tra dung lượng gốc ≤ 20 MB, vẽ nền trắng + `imageSmoothingQuality high`, xuất JPEG 0.82; thu hồi `previewUrl` khi đổi ảnh/rời trang ở `AccountPage` và `StaffProfileSetupPage`; ẩn khu vực upload avatar với `CUSTOMER`. |
| 11 | Đầu ra: HTTPS staging chạy trọn luồng đăng ký, consent, sổ địa chỉ | **Chưa nghiệm thu đầy đủ** | Đã dựng được cụm Docker local 6/6 healthy + Vite dev :5173/:5174 và proxy API hoạt động; chưa chạy trọn luồng với xác minh Gmail SMTP thật, chưa deploy/e2e trên `https://staging.homesos247.vn`, chưa có biên bản/ảnh chụp E2E. |

---

## 3. Các điểm còn thiếu đã xử lý trong lượt này

### P0 — Chặn nghiệm thu Ngày 9
1. **Capacitor Android:** tạo `capacitor.config.ts`, chạy `npx cap add android` sinh project native `client-app/android/`, cấu hình HTTPS-only/tắt backup trong `AndroidManifest.xml`; xác nhận `npx cap sync android` thành công.
2. **API staging cho APK:** `.env.mobile.example` đặt `VITE_API_BASE_URL=https://staging.homesos247.vn`; `.env.admin.example` để trống (cùng origin Nginx); cập nhật `.gitignore` để track 2 file mẫu; `env.ts` fallback theo Vite mode; `.env.example` ghi chú thêm CORS staging.
3. **Tách output build:** `vite.config.ts` xuất `dist/mobile` (mobile/APK) và `dist/admin` (Web Admin); `docker-compose.prod.yml` mount `./client-app/dist/admin` vào Nginx; thêm `build:staging`, `cap:sync`.
4. **Staging/E2E:** chưa thể chạy trong môi trường này → xem mục 6 (checklist sẵn sàng).

### P1 — Lỗi UI & chất lượng code
5. **Lặp chữ "cũ":** đã thay bằng helper `formatOldDistrict`/`formatWardSubtitle` tại `AddressesPage` và `CustomerHomePage` (có unit test).
6. **Script lint hỏng:** `package.json` chuyển `"lint": "oxlint ."`; giảm cảnh báo oxlint từ 13 → 2 (chỉ còn 2 cảnh báo export biến thể của shadcn `button.tsx`/`badge.tsx`).
7. **Test frontend:** thêm Vitest (`vitest.config.ts`, `tests/**`) với 17 test cho `resolveAppTarget`/`normalizeApiBaseUrl`, `calculateTargetDimensions`/`formatFileSize`, `formatOldDistrict`/`formatWardSubtitle`/`getOldDistrictName`; CI chạy lint + test.
8. **Hoàn thiện ảnh:** giới hạn ảnh gốc 20 MB, nền trắng khi nén PNG→JPEG, `imageSmoothingQuality = 'high'`, cleanup `previewUrl`; bỏ phụ thuộc `@capacitor/camera` chưa dùng.

---

## 4. Lược bỏ & sắp xếp lại giao diện cho mọi thiết bị

- **Dùng chung khung mobile:** `MobileAppShell` + `MobileHeader` thay 2 bản sao `CustomerLayout`/`StaffLayout`; hỗ trợ `safe-area-inset` (viewport-fit=cover), desktop hiển thị khung mobile căn giữa gọn gàng, bottom nav 4 mục rõ trạng thái active, vùng chạm ≥ 48px.
- **Admin responsive:** sidebar 240px trên desktop, ẩn dưới `lg` và chuyển thành drawer có overlay + đóng bằng Escape; header gọn; bỏ mục "Trang chủ" trùng redirect và 3 link placeholder chết (`/admin/kyc`, `/admin/zones`, `/admin/shifts`); chỉ giữ 2 màn hình thực đang có: Nhân sự & CCCD, Thiết bị đăng nhập.
- **Bố cục từng màn:**
  - `CustomerHomePage`: header gọn kèm chọn địa chỉ, hero gradient, 5 nhóm thiết bị 1 hàng `grid-cols-5`, tiện ích dạng thẻ có icon/badge trạng thái riêng tư.
  - `AddressesPage`: thẻ địa chỉ rõ thứ bậc (người nhận → số nhà → phường/xã → quận cũ/cụm), nút hành động có icon, bottom sheet có header/body scroll/footer dính đáy.
  - `AccountPage` + `DeviceSessionsPanel`: thẻ hồ sơ gọn (email + xác minh), ẩn upload ảnh với khách; danh sách phiên trước đây thu gọn sau nút "Lịch sử phiên trước đây (n)"; nút làm mới có `aria-label`; dialog đăng xuất hiển thị spinner đúng nút đang xử lý.
  - `ConsentsPage`/`ConsentHistoryPage`, `StaffShiftsPage`, `StaffProfileSetupPage`, `AdminStaffPage`, `AdminSessionsPage`, các trang Auth: thống nhất card `rounded-2xl`, input/button `h-11 rounded-xl`, typography tối thiểu `text-xs` (12px) dễ đọc, màu ngữ nghĩa blue/slate/green/amber/red; xử lý lỗi gọi `Date()` khi render ở `StaffShiftsPage`.
- **Lược bỏ tài nguyên & phụ thuộc thừa:** xóa `src/App.css`, `src/assets/{hero.png,react.svg,vite.svg}`, `public/icons.svg`; gỡ dependency không dùng (`@capacitor/camera`, `react-hook-form`, `@hookform/resolvers`, `zod`, `@vitejs/devtools*`); chuyển `shadcn` sang `devDependencies`; cập nhật `package-lock.json` (giảm 49 gói).
- **Metadata & tài liệu:** `index.html` `lang="vi"`, title `HomeSOS 247`, `viewport-fit=cover`, `theme-color`; viết lại `client-app/README.md` hướng dẫn env/build/Capacitor/E2E; cập nhật `README.md` gốc, `docker-compose.prod.yml`, `.env.example`, `.github/workflows/ci.yml` (Node 22).

---

## 5. Còn lại / chưa nghiệm thu được và khuyến nghị

| # | Hạng mục | Trạng thái | Ghi chú & đề xuất |
|---|---|---|---|
| 1 | Build APK (`assembleDebug`) + cài thiết bị thật | **Chưa chạy được** | Máy hiện tại không có `ANDROID_HOME`/`ANDROID_SDK_ROOT`, không có `adb`, Java mặc định 17 (Capacitor 9/variables.gradle dùng `compileSdk 37`, cần JDK 21 + Android SDK). Khi có SDK: `Copy-Item .env.mobile.example .env.mobile; npm run cap:sync; cd android; ./gradlew assembleDebug`. |
| 2 | E2E staging HTTPS (đăng ký → mã email → đăng nhập → consent → sổ địa chỉ) | **Chưa nghiệm thu đầy đủ** | Cụm Docker local đã chạy 6/6 healthy; cần đặt `EMAIL_PROVIDER=smtp` + Gmail App Password (hoặc SMTP provider thật) để nhận mã xác minh qua email, chạy checklist mục 6 và ghi ảnh chụp/biên bản. Khi deploy staging thêm `https://staging.homesos247.vn` vào `CORS_ALLOWED_ORIGINS`, deploy `dist/admin` và chạy HTTPS thật. |
| 3 | Vận hành staging | **Bắt buộc khi deploy** | Build `npm run build:staging` (hoặc `npm run build:admin` rồi mount `./client-app/dist/admin`); không mount nhầm `dist/mobile` cho Web Admin. |
| 4 | Tối ưu bundle | Khuyến nghị Phase 2 | Vite cảnh báo chunk JS ~595 kB (>500 kB) do gộp toàn bộ trang; có thể lazy-load route/Pharmacy/Admin để giảm bundle APK; không chặn nghiệm thu Ngày 9. |
| 5 | Bảo mật token trên APK | Khuyến nghị Phase 2 | `@capacitor/preferences` lưu token dạng SharedPreferences/localStorage chưa mã hóa; production nên dùng Android Keystore/EncryptedSharedPreferences và HTTPS-only (đã cấu hình `cleartext=false`). |
| 6 | Placeholder còn lại | Phù hợp phạm vi | `/staff/checkin` (Check-in Selfie) chờ sprint vận hành hiện trường; nút "Đặt lịch thợ ngay" ở trang chủ chỉ thông báo Sprint 3. |

---

## 6. Lệnh kiểm chứng & checklist E2E staging HTTPS

```powershell
cd client-app
npm.cmd run typecheck          # tsc -b
npm.cmd run lint               # oxlint . (0 lỗi; 2 cảnh báo shadcn)
npm.cmd run test               # vitest run (3 file, 17 test)
npm.cmd run build:staging      # dist/mobile + dist/admin (tách biệt)
Copy-Item .env.mobile.example .env.mobile -Force
npm.cmd run cap:sync           # build mobile với URL staging + cap sync android

# Khi có Android SDK/JDK 21:
cd android; .\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Checklist E2E khi staging HTTPS sẵn sàng:
1. Mở `https://staging.homesos247.vn` (Web Admin) và cài APK → đăng ký tài khoản mới → nhận mã xác minh email → nhập mã 6 số → đăng nhập.
2. Vào **Quyền riêng tư**: xác nhận các ô chưa tick sẵn → tự tích → đồng ý → kiểm tra lịch sử có `policyVersion` → thu hồi.
3. Vào **Sổ địa chỉ**: thêm/sửa/xóa/đặt mặc định, tìm "Hà Đông"/"Hoàn Kiếm" → nhãn hiển thị `Quận ... (cũ)` không lặp `(cũ) cũ`.
4. Upload ảnh > 1600 px (avatar thợ / CCCD) → thông báo nén ≤ 1600 px và ảnh hiển thị đúng.
5. Đăng nhập cùng tài khoản trên thiết bị thứ 2 → thiết bị cũ nhận thông báo và tự đăng xuất (1 phiên hoạt động); kiểm tra mục **Thiết bị đăng nhập** + đăng xuất từ xa.
6. Ghi lại biên bản/ảnh chụp màn hình làm minh chứng nộp đầu ra Task Ngày 9.

---

## 7. Kết luận

Các khoảng trống P0/P1/P2 trong phạm vi code đã được xử lý: Capacitor Android có cấu hình + project native + `cap sync` xanh, env mobile/admin có file mẫu được track và fallback theo mode, build mobile/admin tách output, lỗi lặp `(cũ) cũ` được sửa bằng helper có test, lint đã chạy được với 2 cảnh báo không đáng kể, 17 unit test pass, giao diện được lược bỏ phần thừa và sắp xếp lại responsive/clean cho cả mobile lẫn Admin PC.

Điều duy nhất còn lại để đạt **nghiệm thu 100%** là chạy thật trên hạ tầng staging HTTPS + build/cài APK trên máy có Android SDK/JDK 21 (hiện bị chặn bởi môi trường local), rồi ghi biên bản E2E theo checklist mục 6.
