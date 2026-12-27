# Rà soát & đề xuất Task Ngày 9 — Khung client-app (Mobile APK + Web Admin)

- **Ngày rà soát:** 27/12/2026
- **Task:** `[FE] Khung client-app (React + shadcn/ui + Capacitor) và UI Auth, Consent, Sổ địa chỉ` — MUST, 2 điểm, Ngày 9
- **Commit hiện tại:** `4ae980d` (nhánh `feat/infra-p0`), gồm cả phần xác minh email + kiểm soát thiết bị đã bổ sung ở Task Ngày 7–8
- **Yêu cầu nộp:** Link — ứng dụng mở qua HTTPS staging chạy trọn luồng đăng ký, consent và sổ địa chỉ

---

## 1. Tỷ lệ hoàn thành

| Phạm vi | Kết quả |
|---|---|
| Khung React/Vite/Tailwind/shadcn + luồng Auth/Consent/Địa chỉ/nén ảnh | **Đạt ~85%** (7/10 tiêu chí code đạt hoàn toàn, 2 tiêu chí đạt một phần, 1 tiêu chí Capacitor Android chưa dựng) |
| Nghiệm thu đầu ra chạy thật qua HTTPS staging | **Chưa đạt** — chưa cấu hình URL API staging cho APK, chưa có cấu hình/native project Capacitor Android, chưa chạy E2E trên staging HTTPS |
| Tổng ước lượng hoàn thành Task Ngày 9 | **~75%** (code khung UI gần xong, còn nợ đóng gói Android + cấu hình staging + lint/test + E2E) |

**Đã kiểm chứng trong lượt rà soát:**
- `npm run build:mobile` → thành công (`dist` mobile).
- `npm run build:admin` → thành công (`dist` admin).
- `npx oxlint .` → 0 lỗi, 13 cảnh báo (React hooks/fast-refresh/purity).
- `npm run lint` → **lỗi** (`'eslint' is not recognized` — script gọi `eslint .` nhưng dự án chỉ cài `oxlint`, không có `eslint`).
- Chưa có unit test/E2E test frontend; chưa build APK, chưa chạy staging HTTPS.

---

## 2. Đối chiếu từng yêu cầu Task Ngày 9

| # | Yêu cầu | Trạng thái | Minh chứng & ghi chú |
|---|---|---|---|
| 1 | React + Vite + Tailwind + shadcn/ui | **Đạt** | React 19 + Vite 8 + `@tailwindcss/vite` + Tailwind v4 (`src/index.css`), `components.json` (`base-nova`), các component shadcn/base-ui trong `src/components/ui/` (button, input, label, checkbox, dialog, card, badge); `cn` re-export từ package `cn`. |
| 2 | Capacitor Android | **Chưa đạt** | `package.json` đã cài `@capacitor/core`, `@capacitor/android`, `@capacitor/cli`, `@capacitor/preferences`, `@capacitor/camera` nhưng **chưa có `capacitor.config.ts`/`capacitor.config.json`** và **chưa có thư mục `client-app/android/`**. Lệnh `npx cap sync android` hiện không chạy được; `@capacitor/camera` chưa được dùng trong UI (đang dùng `<input type="file">`). |
| 3 | `axiosClient` Auto Refresh Token | **Đạt** | `src/lib/axiosClient.ts`: gắn Bearer token + header thiết bị (`X-Device-Id/Name/Platform`), gộp các request 401 đồng thời bằng `refreshPromise`, gọi `/api/v1/auth/refresh`, retry request cũ; nhận `DEVICE_REPLACED`/`SESSION_REVOKED` thì xóa token và phát `homesos:session-revoked`. |
| 4 | `AuthContext`, `ProtectedRoute` | **Đạt** | `AuthContext` quản lý đăng nhập/đăng ký/đăng xuất, kiểm tra phiên định kỳ 30s + khi quay lại tab, kiểm tra `role` theo cổng `mobile`/`admin`; `ProtectedRoute` chặn chưa đăng nhập, ép đổi mật khẩu (`mustChangePassword`), kiểm tra `allowedRoles`; có thêm `StaffOnboardingGuard` fail-closed cho hồ sơ thợ. |
| 5 | 3 layout `CustomerLayout`, `StaffLayout`, `AdminLayout` | **Đạt (khung)** | 3 layout đầy đủ (`src/layouts/`), bottom nav cho mobile, sidebar + breadcrumb cho Admin PC. Một số trang con như `/staff/checkin`, `/admin/kyc`, `/admin/zones`, `/admin/shifts` còn là `PlaceholderView` — phù hợp phạm vi khung Ngày 9, sẽ lắp ở sprint sau. |
| 6 | Cờ `VITE_APP_TARGET=mobile|admin` | **Đạt một phần** | `src/config/env.ts` đọc `VITE_APP_TARGET`; `package.json` có `dev:mobile`/`dev:admin` và `build:mobile`/`build:admin`. **Vấn đề:** `.env.mobile` và `.env.admin` (đang chứa cờ target) bị root `.gitignore` (`.env.*`) bỏ qua nên clean clone không có cấu hình này; `env.ts` không fallback theo `import.meta.env.MODE`, nên build thiếu file sẽ âm thầm ra bản mobile. Script `build` mặc định cũng không truyền `--mode`. |
| 7 | Màn hình Đăng nhập / Đăng ký | **Đạt** | `LoginPage` (2 giao diện mobile/admin), `RegisterPage` (validate họ tên, SĐT 10 số, email, mật khẩu >= 8, nhập lại mật khẩu, bắt đầu đăng ký), `VerifyEmailPage` (xác minh email thay SMS OTP), `ChangePasswordPage`. Luồng mới: đăng ký → xác minh email → đăng nhập nên E2E staging phải đi qua bước nhập mã email. |
| 8 | Consent riêng, chưa tick sẵn | **Đạt** | `ConsentsPage` là trang riêng trong cả `CustomerLayout` và `StaffLayout`; `checkedMap` khởi tạo rỗng (không tick sẵn), chỉ bật khi người dùng tự tích rồi bấm xác nhận; gọi `POST /api/v1/consents` kèm `CURRENT_POLICY_VERSION = 'v2026.01'`; có thu hồi quyền và trang lịch sử `ConsentHistoryPage`. |
| 9 | Sổ đa địa chỉ chọn Phường/Xã Hà Nội (có nhãn quận cũ phụ) | **Đạt một phần — có lỗi UI** | `AddressesPage` CRUD địa chỉ nhiều dòng, đặt mặc định, xóa/chỉnh sửa, tìm Phường/Xã có debounce 300ms gọi `/api/v1/wards?q=...`; backend hỗ trợ tìm theo cả tên phường và `old_district_label`; `addressApi.ts` map đúng `oldDistrictLabel`/`zoneName`. **Lỗi:** backend seed `old_district_label` đã chứa sẵn `(cũ)` (ví dụ `Quận Hoàn Kiếm (cũ)`), nhưng UI lại nối thêm `" cũ"` tại `AddressesPage.tsx` (dòng ~197, ~314) và `CustomerHomePage.tsx` (dòng ~40) → hiển thị `Quận Hoàn Kiếm (cũ) cũ`. |
| 10 | Nén/resize ảnh cạnh dài `<= 1600 px` phía client trước khi upload | **Đạt** | `src/lib/imageCompressor.ts` dùng Canvas, `maxDimension = 1600`, giữ tỉ lệ, xuất JPEG chất lượng `0.82`; dùng cho ảnh đại diện (`AccountPage`) và ảnh CCCD front/back (`StaffProfileSetupPage`). Chưa có unit test; chưa xử lý rõ giới hạn dung lượng ảnh gốc, cleanup `previewUrl` ở trang CCCD. |
| 11 | Đầu ra: ứng dụng mở qua HTTPS staging chạy trọn luồng đăng ký, consent, sổ địa chỉ | **Chưa nghiệm thu** | Chưa cấu hình `VITE_API_BASE_URL` staging cho bản APK (`.env.mobile` hiện để trống URL); chưa có cấu hình Capacitor Android/APK; chưa deploy staging HTTPS; chưa có script build/deploy `client-app` cho staging; xác minh email bắt buộc cần SMTP thật (hoặc đọc log ở dev) trên staging. |

---

## 3. Các lỗi / khoảng trống quan trọng cần xử lý

### P0 — Chặn nghiệm thu Ngày 9

1. **Thiếu cấu hình và native project Capacitor Android**
   - Chưa có `capacitor.config.ts` và `client-app/android/`.
   - Đề xuất: tạo `capacitor.config.ts` với `appId` (vd. `vn.homesos247.app`), `appName: "HomeSOS 247"`, `webDir: "dist"`, cấu hình `server.cleartext: false`; chạy `npx cap add android`, `npx cap sync android`; thêm script `build:apk`/tài liệu build trong `client-app/README.md`.
   - Lưu ý: Android SDK/JDK phải có trên máy build APK; nên kiểm tra `npx cap doctor` và build thử `assembleDebug`.

2. **Chưa cấu hình API staging cho APK (`VITE_API_BASE_URL`)**
   - Trên browser cùng origin với Nginx, `VITE_API_BASE_URL` để trống là đúng (gọi tương đối `/api/...`).
   - Trên APK Capacitor WebView (origin `https://localhost` hoặc `capacitor://localhost`), URL tương đối `/api/...` sẽ gọi vào WebView local và thất bại. Bắt buộc build mobile với `VITE_API_BASE_URL=https://staging.homesos247.vn` (và thêm HTTPS staging vào `CORS_ALLOWED_ORIGINS` nếu cần; giữ `https://localhost`, `capacitor://localhost`).
   - `.env.mobile` / `.env.admin` hiện bị root `.gitignore` (`.env.*`) bỏ qua, nên không ai clone repo có thể build đúng target/URL. **Đề xuất:** bỏ phụ thuộc bắt buộc vào `.env.mobile`/`.env.admin`, hoặc commit file mẫu an toàn:
     - `client-app/.env.mobile.example`: `VITE_APP_TARGET=mobile`, `VITE_API_BASE_URL=https://staging.homesos247.vn`
     - `client-app/.env.admin.example`: `VITE_APP_TARGET=admin`, `VITE_API_BASE_URL=` (cùng origin Nginx)
     - Trong `env.ts` thêm fallback: `import.meta.env.VITE_APP_TARGET ?? (import.meta.env.MODE === 'admin' ? 'admin' : 'mobile')`, để `vite build --mode admin` luôn ra đúng cổng admin dù thiếu file env.
   - Cập nhật `.env.example` (root) ghi chú biến CORS staging cần thiết (`CORS_ALLOWED_ORIGINS=https://staging.homesos247.vn,https://localhost,capacitor://localhost`).

3. **Build mobile và admin đang ghi đè cùng thư mục `client-app/dist`**
   - `docker-compose.prod.yml` mount cố định `./client-app/dist:/usr/share/nginx/html:ro`.
   - Nếu chạy `build:mobile` sau `build:admin`, staging sẽ phục vụ nhầm bundle mobile; ngược lại nếu chạy `build:admin` sau khi sync APK thì APK đã copy xong assets nên ổn, nhưng dễ nhầm trong vận hành.
   - **Đề xuất:** tách output theo mode (`vite build --mode mobile --outDir dist/mobile`, `--mode admin --outDir dist/admin`), hoặc giữ 1 `dist` nhưng bổ sung script `build:staging` rõ ràng: `build:mobile` → `npx cap sync android` → `build:admin` (build admin cuối cùng để Nginx phục vụ). Cập nhật `docker-compose.prod.yml`/hướng dẫn deploy nếu tách thư mục.

4. **Chưa triển khai/kiểm chứng staging HTTPS và E2E đầu ra**
   - Cần chạy live: Docker Compose + Postgres/Flyway V5 + Nginx HTTPS + SMTP (hoặc provider mail staging) + đăng ký → nhận mã xác minh email → đăng nhập → consent chưa tick sẵn → thêm/sửa/xóa địa chỉ Phường/Xã Hà Nội trên staging HTTPS/APK.
   - Đây là điều kiện nghiệm thu đầu ra Task Ngày 9; hiện mới dừng ở mức build TypeScript/Vite.

### P1 — Lỗi UI và chất lượng code nên sửa ngay

5. **Hiển thị lặp chữ "cũ" ở nhãn quận cũ**
   - Backend seed đã có `(cũ)` trong `old_district_label`; frontend nối thêm ` cũ` ở 3 chỗ:
     - `client-app/src/pages/customer/AddressesPage.tsx` (dòng ~197, ~314)
     - `client-app/src/pages/customer/CustomerHomePage.tsx` (dòng ~40)
   - **Cách sửa:** tạo helper dùng chung, ví dụ:
     ```ts
     export function formatOldDistrict(label?: string | null) {
       if (!label?.trim()) return '';
       const trimmed = label.trim();
       return /\(cũ\)$/i.test(trimmed) ? trimmed : `${trimmed} (cũ)`;
     }
     ```
     rồi dùng helper này ở cả 3 vị trí (không tự nối ` cũ` nữa).

6. **Script lint hỏng**
   - `package.json`: `"lint": "eslint ."` nhưng devDependencies chỉ có `oxlint` (không có `eslint`).
   - **Cách sửa:** đổi thành `"lint": "oxlint ."` (hoặc cài `eslint` + plugin nếu muốn giữ cấu hình eslint), đồng thời xử lý/giảm 13 cảnh báo oxlint (chủ yếu `react/set-state-in-effect` và `only-export-components`). CI hiện chưa chạy lint frontend (chỉ build).

7. **Chưa có test frontend**
   - Đề xuất bổ sung Vitest + React Testing Library (hoặc tối thiểu test logic thuần):
     - `compressImage`: ảnh 4000×3000 phải ra cạnh dài `<= 1600`; ảnh nhỏ hơn 1600 giữ nguyên kích thước; ảnh lỗi báo lỗi.
     - `env.ts`/`APP_TARGET`: fallback theo mode.
     - `axiosClient`: 401 gọi refresh một lần và retry; 401 `DEVICE_REPLACED` xóa token/phát event; refresh fail không lặp vô hạn.
     - `AddressesPage`/`addressApi`: map `oldDistrictLabel`/`zoneName`, validate form, hiển thị nhãn quận cũ không lặp `(cũ)`.
     - Consent: mặc định checkbox không được tick khi chưa có bản ghi active.

8. **Hoàn thiện ảnh phía client**
   - `compressImage` hiện không xử lý EXIF orientation tường minh, không kiểm tra dung lượng ảnh gốc, và `StaffProfileSetupPage` không `URL.revokeObjectURL(previewUrl)` khi thay ảnh/rời trang (rò bộ nhớ nhẹ trên Android WebView). Đề xuất:
     - Kiểm tra `file.size` tối đa (ví dụ 15–20 MB) trước khi decode; dùng `createImageBitmap`/canvas với `imageSmoothingQuality = 'high'`; xử lý orientation (trình duyệt hiện đại thường tự xoay, nên có test trên Android WebView).
     - Revoke `previewUrl` cũ khi chọn ảnh mới và trong cleanup `useEffect` ở cả `AccountPage` và `StaffProfileSetupPage`.
     - Có thể dùng `@capacitor/camera` trên APK nếu muốn chụp ảnh native thay vì file picker; nếu chưa dùng thì ghi chú rõ là dependency dự phòng.

### P2 — Cải thiện UX / bảo mật (có thể làm tiếp)

9. **A11y & UI nhất quán**
   - Bottom sheet thêm địa chỉ đang là `<div>` tự dựng: thiếu `role="dialog"`, `aria-modal`, đóng bằng Escape, khóa focus và tránh scroll nền. Có thể chuyển sang component `Dialog`/`Sheet` của shadcn hoặc bổ sung các thuộc tính trên.
   - `window.confirm` khi xóa địa chỉ nên thay bằng `Dialog` xác nhận của shadcn để đồng bộ UI và dễ kiểm thử.
   - `index.html`: đổi `lang="en"` → `lang="vi"`, `<title>client-app</title>` → `HomeSOS 247`, bổ sung `viewport-fit=cover` để `env(safe-area-inset-*)` hoạt động đúng trên iOS/Android notch.
   - Modal đăng xuất trong `AccountPage` có 2 nút đăng xuất nhưng dùng chung 1 state `loggingOut`, chưa phân biệt nút đang xử lý; có thể tách state hoặc disable cả 2 khi một nút chạy (hiện đã disable cả hai nhưng spinner hiện ở cả hai).

10. **Tìm Phường/Xã có debounce nhưng chưa hủy request cũ**
    - `AddressesPage` dùng `setTimeout 300ms` nhưng không có `AbortController`/request id; mạng chậm có thể trả kết quả cũ đè kết quả mới. Đề xuất thêm `AbortController` hoặc kiểm tra thứ tự request; khi người dùng sửa ô tìm kiếm sau khi đã chọn phường, nên reset `selectedWard` nếu text khác tên phường đã chọn để tránh lưu nhầm phường cũ.

11. **Lưu token trên Capacitor**
    - `tokenStorage` dùng `@capacitor/preferences` (SharedPreferences/localStorage, không mã hóa). Phù hợp bản đồ án, nhưng nên ghi chú Phase 2: với APK production nên chuyển sang lưu bảo mật hơn (Android Keystore/EncryptedSharedPreferences qua plugin hoặc giảm thời gian lưu access token, chỉ lưu refresh token mã hóa) và đảm bảo chỉ gọi API qua HTTPS staging.

12. **Trạng thái placeholder cần ghi rõ khi demo**
    - `/staff/checkin`, `/admin/kyc`, `/admin/zones`, `/admin/shifts` là placeholder; `CustomerHomePage` nút "Đặt lịch thợ ngay" chỉ hiện toast thông báo Sprint 3. Trong báo cáo/demo Ngày 9 nên nói rõ đây là khung chờ task sau, tránh bị hiểu là lỗi.
    - Sidebar Admin có mục "Trang chủ" (`/admin`) nhưng route index tự chuyển sang `/admin/staff`; nếu muốn giữ mục này thì tạo dashboard hoặc đổi nhãn/target cho đúng.

---

## 4. Thứ tự ưu tiên đề xuất

| Thứ tự | Việc | Ước lượng | Tiêu chí xong |
|---|---|---|---|
| 1 | Sửa lỗi lặp chữ "cũ" bằng helper dùng chung + kiểm tra lại AddressesPage/CustomerHomePage | ~30 phút | Hiển thị `Quận Hoàn Kiếm (cũ)` không lặp, build lại xanh |
| 2 | Chuẩn hóa cấu hình `VITE_APP_TARGET`/`VITE_API_BASE_URL`, thêm `.env.mobile.example`/`.env.admin.example`, fallback theo mode trong `env.ts`, cập nhật README/CI | ~45 phút | Clean clone build đúng mobile/admin mà không cần file `.env.*` bí mật |
| 3 | Dựng `capacitor.config.ts` + `npx cap add android` + `npx cap sync android`, build thử APK debug; ghi rõ URL API staging khi build APK | ~1–2 giờ | `assembleDebug` ra APK; app đăng nhập gọi được API HTTPS staging |
| 4 | Tách `dist` hoặc chốt quy trình build mobile→sync APK→build admin; kiểm chứng staging HTTPS (Nginx + SMTP + Flyway V5) chạy trọn luồng đăng ký → xác minh email → consent → sổ địa chỉ | ~1–2 giờ (phụ thuộc hạ tầng staging) | Chạy E2E trên thiết bị/trình duyệt qua HTTPS staging, có biên bản + ảnh chụp |
| 5 | Sửa `npm run lint` sang `oxlint .` (hoặc cài eslint), bổ sung Vitest + test các luồng trọng yếu; dọn cảnh báo oxlint | ~1–2 giờ | `npm run lint` và test frontend xanh, CI chạy thêm lint/test |
| 6 | Polish ảnh (cleanup previewUrl, giới hạn size, orientation), a11y bottom sheet/Escape/focus, `index.html` title/lang/viewport-fit, Dialog thay `window.confirm` | ~1 giờ | Trải nghiệm web/APK mượt, không warning a11y nghiêm trọng |

---

## 5. Lệnh kiểm chứng gợi ý

```powershell
cd client-app

# Build 2 cổng (đã chạy xanh khi rà soát)
npm.cmd run build:mobile
npm.cmd run build:admin

# Lint hiện lỗi do thiếu eslint — sau khi sửa script sang oxlint:
npm.cmd run lint

# Sau khi có capacitor.config.ts và android/:
npx cap sync android
cd android; .\gradlew.bat assembleDebug

# Kiểm thử E2E staging (sau khi deploy HTTPS + cấu hình SMTP):
# - Mở https://staging.homesos247.vn (Web Admin) hoặc cài APK
# - Đăng ký tài khoản mới -> nhận mã email -> xác minh -> đăng nhập
# - Vào Consent: xác nhận ô chưa tick sẵn -> tick -> đồng ý -> thu hồi
# - Vào Sổ địa chỉ: thêm/sửa/xóa địa chỉ, tìm theo tên phường và tên quận cũ
# - Thử upload ảnh > 1600 px (avatar/CCCD) -> kiểm tra ảnh sau nén <= 1600 px
```

---

## 6. Kết luận

Task Ngày 9 đã dựng xong phần lớn khung frontend dùng chung (React/Vite/Tailwind/shadcn, Auth/ProtectedRoute, 3 layout, Consent riêng chưa tick sẵn, Sổ địa chỉ Hà Nội, nén ảnh <= 1600 px) và 2 bản build TypeScript/Vite đều chạy xanh. Để đạt đầu ra nghiệm thu **"ứng dụng mở qua HTTPS staging chạy trọn luồng đăng ký, consent và sổ địa chỉ"**, cần ưu tiên xử lý 4 điểm P0 (Capacitor Android thật, cấu hình `VITE_API_BASE_URL` staging + env target reproducible, quy trình build tách mobile/admin, chạy E2E staging HTTPS) cùng lỗi hiển thị lặp `(cũ) cũ` và script lint hỏng.
