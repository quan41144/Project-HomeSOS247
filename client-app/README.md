# HomeSOS 247 Client App

Dự án frontend dùng chung cho **Android APK (Khách hàng / Kỹ thuật viên)** và **Web Admin PC**:

- React 19 + Vite 8 + TypeScript + Tailwind CSS v4 + shadcn/ui (`@base-ui/react`)
- React Router 7, Axios (auto refresh token), Sonner, Lucide icons
- Capacitor 9 Android, Oxlint, Vitest

## Yêu cầu môi trường

- Node.js `>= 22.12` (khuyến nghị 22 LTS) và npm
- Build APK: JDK 21 + Android SDK (`ANDROID_HOME`), thiết bị/emulator có `adb`

## Biến môi trường theo cổng ứng dụng

Không commit `.env.*` thật. Sao chép từ file mẫu:

```bash
cp .env.mobile.example .env.mobile   # VITE_APP_TARGET=mobile, VITE_API_BASE_URL=https://staging.homesos247.vn
cp .env.admin.example .env.admin     # VITE_APP_TARGET=admin, VITE_API_BASE_URL= (cùng origin Nginx)
```

- `VITE_API_BASE_URL` là biến **build-time**: đổi URL phải build lại.
- APK Capacitor origin là `https://localhost` nên **bắt buộc** URL HTTPS tuyệt đối (staging/production), không để trống.
- Web Admin chạy cùng Nginx với API nên để trống `VITE_API_BASE_URL` (gọi tương đối `/api/...`).
- Thiếu `VITE_APP_TARGET`, `env.ts` tự suy ra theo Vite mode (`admin` ⇒ admin, còn lại ⇒ mobile).
- Dev local dùng proxy Vite `/api` → `http://127.0.0.1:8080`.
- Khi deploy staging HTTPS, thêm `https://staging.homesos247.vn` vào `CORS_ALLOWED_ORIGINS` (giữ `https://localhost`, `capacitor://localhost`).

## Scripts

| Lệnh | Mô tả |
|---|---|
| `npm run dev` / `dev:mobile` | Chạy Vite local cho mobile web (cổng 5173, proxy `/api`) |
| `npm run dev:admin` | Chạy Vite local cho Web Admin (cổng 5174, mode `admin`) |
| `npm run typecheck` | Kiểm tra TypeScript (`tsc -b`) |
| `npm run lint` | Oxlint toàn bộ `client-app` |
| `npm run test` | Chạy unit test Vitest (`tests/**/*.test.ts`) |
| `npm run build:mobile` | Build mobile → `dist/mobile` |
| `npm run build:admin` | Build Web Admin → `dist/admin` |
| `npm run build:staging` | Build lần lượt mobile + admin (2 thư mục tách biệt, không ghi đè) |
| `npm run cap:sync` | `build:mobile` rồi `cap sync android` |

Output tách biệt: `docker-compose.prod.yml` mount `./client-app/dist/admin` vào Nginx; Capacitor dùng `webDir: "dist/mobile"`.

## Dựng và cài APK Android

```powershell
cd client-app
Copy-Item .env.mobile.example .env.mobile
npm.cmd install
npm.cmd run cap:sync
cd android
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

- Cấu hình: `capacitor.config.ts` (`appId: vn.homesos247.app`, `appName: HomeSOS 247`, `webDir: dist/mobile`, `androidScheme: https`, `cleartext: false`).
- `AndroidManifest.xml`: có quyền `INTERNET`, tắt `allowBackup` và `usesCleartextTraffic` (chỉ gọi API HTTPS).
- Trên Linux/macOS thay `.\gradlew.bat` bằng `./gradlew`.
- Không commit keystore, `.env`, `dist/` hay build output.

## Kiểm thử & luồng nghiệm thu staging HTTPS

```bash
npm run lint && npm run test && npm run typecheck && npm run build:staging
```

Luồng kiểm tra thủ công trên staging HTTPS / APK:
1. Đăng ký tài khoản mới → nhận mã xác minh email 6 số → xác minh → đăng nhập.
2. Vào **Quyền riêng tư**: kiểm tra ô đồng ý chưa tick sẵn → tích → đồng ý → thu hồi.
3. Vào **Sổ địa chỉ**: thêm/sửa/xóa địa chỉ Phường/Xã Hà Nội, tìm theo tên phường và quận cũ (`(cũ)` không bị lặp).
4. Upload ảnh lớn hơn 1600 px (avatar thợ / CCCD) → kiểm tra ảnh sau nén có cạnh dài ≤ 1600 px.
5. Đăng nhập trên thiết bị thứ 2 → thiết bị cũ tự đăng xuất; kiểm tra mục **Thiết bị đăng nhập** và đăng xuất từ xa.
