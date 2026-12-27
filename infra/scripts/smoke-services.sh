#!/usr/bin/env bash
# Smoke test 5 dịch vụ qua Gateway: health, chặn bypass, CORS, JWT, SSE.
# Yêu cầu: stack đã chạy (docker compose up). Script tự tạo/đăng nhập tài khoản smoke qua Gateway.
set -Eeuo pipefail

GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
USER_STAFF_URL="${USER_STAFF_URL:-http://localhost:8081}"
COMMERCE_URL="${COMMERCE_URL:-http://localhost:8082}"
PAYMENT_URL="${PAYMENT_URL:-http://localhost:8083}"
AI_URL="${AI_URL:-http://localhost:8090}"
JWT_SECRET="${JWT_SECRET:-}"

fail() {
  echo "[FAIL] $*" >&2
  exit 1
}

ok() {
  echo "[ OK ] $*"
}

check_status() {
  local expected="$1"
  shift
  local body_file code
  body_file="$(mktemp)"
  code="$(curl -sS -o "$body_file" -w '%{http_code}' "$@" || echo "000")"
  if [[ "$code" != "$expected" ]]; then
    echo "--- response body ---" >&2
    cat "$body_file" >&2 || true
    rm -f "$body_file"
    fail "Expected HTTP $expected for: $* (nhận $code)"
  fi
  rm -f "$body_file"
}

curl -fsS "$GATEWAY_URL/actuator/health" >/dev/null
ok "Gateway health UP"
for url in "$USER_STAFF_URL/actuator/health" "$COMMERCE_URL/actuator/health" "$PAYMENT_URL/actuator/health" "$AI_URL/health"; do
  curl -fsS "$url" >/dev/null || fail "Health check thất bại: $url"
done
ok "4 service health UP"

# 1. Gọi thẳng service không có X-Internal-Token phải bị chặn 403 FORBIDDEN_BYPASS
check_status 403 "$USER_STAFF_URL/api/v1/auth/me"
check_status 403 "$COMMERCE_URL/api/v1/catalog/ping"
check_status 403 "$PAYMENT_URL/api/v1/payments/ping"
check_status 403 -X POST -H 'Content-Type: application/json' -d '{"items":[]}' "$AI_URL/internal/ai/sync-catalog"
ok "Chặn gọi thẳng service thiếu X-Internal-Token"

# 2. Gateway chặn /internal/** từ ngoài
check_status 403 -X POST -H 'Content-Type: application/json' -d '{"items":[]}' "$GATEWAY_URL/internal/ai/sync-catalog"
check_status 403 -X POST -H 'Content-Type: application/json' -d '{"items":[]}' "$GATEWAY_URL/internal/catalog/verify-items"
ok "Gateway chặn /internal/** từ ngoài"

# 3. Route bảo vệ không có JWT trả 401
check_status 401 "$GATEWAY_URL/api/v1/catalog/ping"
check_status 401 "$GATEWAY_URL/api/v1/payments/ping"
check_status 401 -X POST -H 'Content-Type: application/json' -d '{"message":"Xin chào"}' "$GATEWAY_URL/api/v1/ai/chat"
ok "Route commerce/payment/AI yêu cầu JWT"

# 4. CORS preflight cho Capacitor app
cors_headers="$(mktemp)"
curl -sS -D "$cors_headers" -o /dev/null -X OPTIONS "$GATEWAY_URL/api/v1/auth/login" \
  -H 'Origin: capacitor://localhost' \
  -H 'Access-Control-Request-Method: POST' \
  -H 'Access-Control-Request-Headers: authorization,content-type,x-device-id,x-device-name,x-device-platform' || true
grep -iq '^access-control-allow-origin: capacitor://localhost' "$cors_headers" \
  || { cat "$cors_headers" >&2; rm -f "$cors_headers"; fail "Thiếu Access-Control-Allow-Origin cho capacitor://localhost"; }
rm -f "$cors_headers"
ok "CORS preflight cho capacitor://localhost đạt"

# 5. Public route user-staff qua Gateway
check_status 200 "$GATEWAY_URL/api/v1/wards"
ok "Public /api/v1/wards qua Gateway đạt"

# 6. Tạo phiên thật qua Gateway (register + xác minh email hoặc login tài khoản smoke) + kiểm tra chế độ 1 thiết bị hoạt động
SMOKE_PHONE="${SMOKE_PHONE:-0998887771}"
SMOKE_EMAIL="${SMOKE_EMAIL:-smoke-${SMOKE_PHONE}@example.com}"
SMOKE_PASSWORD="${SMOKE_PASSWORD:-SmokePass@2026!}"
register_body="$(curl -sS -X POST "$GATEWAY_URL/api/v1/auth/register" \
  -H 'Content-Type: application/json' \
  -H 'X-Device-Id: smoke-device-a' \
  -H 'X-Device-Name: Smoke Script A' \
  -H 'X-Device-Platform: DESKTOP' \
  -d "{\"phoneNumber\":\"$SMOKE_PHONE\",\"email\":\"$SMOKE_EMAIL\",\"password\":\"$SMOKE_PASSWORD\",\"fullName\":\"Smoke Tester\"}")"

login_a_body="$(curl -sS -X POST "$GATEWAY_URL/api/v1/auth/login" \
  -H 'Content-Type: application/json' \
  -H 'X-Device-Id: smoke-device-a' \
  -H 'X-Device-Name: Smoke Script A' \
  -H 'X-Device-Platform: DESKTOP' \
  -d "{\"phoneNumber\":\"$SMOKE_PHONE\",\"password\":\"$SMOKE_PASSWORD\"}")"
read -r TOKEN_A USER_ID SESSION_A < <(LOGIN_BODY="$login_a_body" python3 - <<'PY'
import json, os
body = json.loads(os.environ["LOGIN_BODY"])
data = (body.get("data") or {}) if isinstance(body, dict) else {}
user = data.get("user") or {}
print(data.get("accessToken", ""), user.get("id", ""), data.get("sessionId", ""))
PY
)

# Tài khoản mới đăng ký cần xác minh email (EMAIL_PROVIDER=log ở dev: đọc mã mới nhất từ log container,
# hoặc truyền SMOKE_EMAIL_CODE nếu dùng SMTP thật)
if [[ -z "$TOKEN_A" ]]; then
  email_code="${SMOKE_EMAIL_CODE:-}"
  if [[ -z "$email_code" ]] && command -v docker >/dev/null 2>&1; then
    # Nếu tài khoản smoke đã tồn tại nhưng chưa xác minh, register trả 409 và không phát mã mới:
    # gọi resend để bảo đảm log có mã mới nhất (trong cooldown 60s API trả 429, dùng mã vừa phát).
    curl -sS -o /dev/null -X POST "$GATEWAY_URL/api/v1/auth/resend-verification" \
      -H 'Content-Type: application/json' \
      -d "{\"email\":\"$SMOKE_EMAIL\"}" || true
    email_code="$(docker logs homesos-user-staff 2>&1 | grep 'EMAIL_VERIFICATION_CODE' | tail -n1 | sed -n 's/.*code=\([0-9]\{6\}\).*/\1/p' || true)"
  fi
  if [[ -z "$email_code" ]]; then
    fail "Không lấy được mã xác minh email cho $SMOKE_EMAIL (đặt SMOKE_EMAIL_CODE hoặc xem log EMAIL_VERIFICATION_CODE): $login_a_body"
  fi
  curl -fsS -X POST "$GATEWAY_URL/api/v1/auth/verify-email" \
    -H 'Content-Type: application/json' \
    -d "{\"email\":\"$SMOKE_EMAIL\",\"code\":\"$email_code\"}" >/dev/null \
    || fail "Xác minh email smoke thất bại (email=$SMOKE_EMAIL)"
  login_a_body="$(curl -sS -X POST "$GATEWAY_URL/api/v1/auth/login" \
    -H 'Content-Type: application/json' \
    -H 'X-Device-Id: smoke-device-a' \
    -H 'X-Device-Name: Smoke Script A' \
    -H 'X-Device-Platform: DESKTOP' \
    -d "{\"phoneNumber\":\"$SMOKE_PHONE\",\"password\":\"$SMOKE_PASSWORD\"}")"
  read -r TOKEN_A USER_ID SESSION_A < <(LOGIN_BODY="$login_a_body" python3 - <<'PY'
import json, os
body = json.loads(os.environ["LOGIN_BODY"])
data = (body.get("data") or {}) if isinstance(body, dict) else {}
user = data.get("user") or {}
print(data.get("accessToken", ""), user.get("id", ""), data.get("sessionId", ""))
PY
)
  [[ -n "$TOKEN_A" && -n "$USER_ID" && -n "$SESSION_A" ]] || fail "Không đăng nhập được tài khoản smoke sau xác minh email ($SMOKE_EMAIL): $login_a_body"
  ok "Đăng ký tài khoản mới + xác minh email + đăng nhập đạt"
fi

# Đăng nhập cùng tài khoản trên thiết bị B -> thiết bị A phải bị thay thế (chỉ 1 thiết bị ACTIVE)
login_body="$(curl -fsS -X POST "$GATEWAY_URL/api/v1/auth/login" \
  -H 'Content-Type: application/json' \
  -H 'X-Device-Id: smoke-device-b' \
  -H 'X-Device-Name: Smoke Script B' \
  -H 'X-Device-Platform: DESKTOP' \
  -d "{\"phoneNumber\":\"$SMOKE_PHONE\",\"password\":\"$SMOKE_PASSWORD\"}")"
read -r TOKEN USER_ID SESSION_B < <(LOGIN_BODY="$login_body" python3 - <<'PY'
import json, os
body = json.loads(os.environ["LOGIN_BODY"])
data = (body.get("data") or {}) if isinstance(body, dict) else {}
user = data.get("user") or {}
print(data.get("accessToken", ""), user.get("id", ""), data.get("sessionId", ""))
PY
)
[[ -n "$TOKEN" && -n "$SESSION_B" ]] || fail "Đăng nhập thiết bị B thất bại: $login_body"

old_body="$(mktemp)"
old_code="$(curl -sS -o "$old_body" -w '%{http_code}' "$GATEWAY_URL/api/v1/catalog/ping" \
  -H "Authorization: Bearer $TOKEN_A" || echo "000")"
if [[ "$old_code" != "401" ]] || ! grep -q 'DEVICE_REPLACED' "$old_body"; then
  cat "$old_body" >&2; rm -f "$old_body"
  fail "Thiết bị cũ chưa bị chặn 401 DEVICE_REPLACED (nhận $old_code)"
fi
rm -f "$old_body"
ok "Đăng nhập thiết bị mới tự động đăng xuất thiết bị cũ (401 DEVICE_REPLACED)"

# 7. Protected route với JWT hợp lệ + header giả bị ghi đè
catalog_body="$(curl -fsS "$GATEWAY_URL/api/v1/catalog/ping" \
  -H "Authorization: Bearer $TOKEN" \
  -H 'X-User-Id: spoofed-admin' \
  -H 'X-User-Role: ADMIN' \
  -H 'X-Internal-Token: spoofed-token')"
CATALOG_BODY="$catalog_body" EXPECTED_USER_ID="$USER_ID" python3 - <<'PY'
import json, os, sys
body = json.loads(os.environ["CATALOG_BODY"])
data = body.get("data") or {}
if not body.get("success") or data.get("service") != "commerce-service":
    sys.exit(f"Catalog ping sai: {body}")
if data.get("userId") != os.environ["EXPECTED_USER_ID"] or data.get("role") != "CUSTOMER":
    sys.exit(f"Gateway không ghi đè X-User-*: {data}")
PY
ok "Gateway verify JWT + session realtime, xóa header giả, chuyển tiếp commerce-service"

payment_body="$(curl -fsS "$GATEWAY_URL/api/v1/payments/ping" -H "Authorization: Bearer $TOKEN")"
PAYMENT_BODY="$payment_body" EXPECTED_USER_ID="$USER_ID" python3 - <<'PY'
import json, os, sys
body = json.loads(os.environ["PAYMENT_BODY"])
data = body.get("data") or {}
if not body.get("success") or data.get("service") != "payment-service" or data.get("userId") != os.environ["EXPECTED_USER_ID"]:
    sys.exit(f"Payment ping sai: {body}")
PY
ok "Gateway chuyển tiếp payment-service"

# 8. AI chat SSE qua Gateway không bị đệm, kết thúc [DONE]
ai_headers="$(mktemp)"
ai_body="$(mktemp)"
code="$(curl -sS -D "$ai_headers" -o "$ai_body" -w '%{http_code}' -X POST "$GATEWAY_URL/api/v1/ai/chat" \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -H 'X-User-Role: ADMIN' \
  -d '{"message":"Bếp nhà tôi không nóng"}')"
if [[ "$code" != "200" ]]; then
  cat "$ai_headers" "$ai_body" >&2
  rm -f "$ai_headers" "$ai_body"
  fail "AI chat trả HTTP $code"
fi
grep -iq '^content-type: text/event-stream' "$ai_headers" || fail "AI chat thiếu content-type text/event-stream"
grep -iq '^x-accel-buffering: no' "$ai_headers" || fail "AI chat thiếu X-Accel-Buffering: no"
grep -q 'data: \[DONE\]' "$ai_body" || fail "AI SSE thiếu event [DONE]"
rm -f "$ai_headers" "$ai_body"
ok "AI SSE qua Gateway trả text/event-stream, X-Accel-Buffering: no, [DONE]"

# 9. Danh sách thiết bị + đăng xuất khỏi thiết bị hiện tại từ xa
devices_body="$(curl -fsS "$GATEWAY_URL/api/v1/auth/devices" -H "Authorization: Bearer $TOKEN")"
DEVICES_BODY="$devices_body" SESSION_B="$SESSION_B" python3 - <<'PY'
import json, os, sys
body = json.loads(os.environ["DEVICES_BODY"])
items = body.get("data") or []
current = [i for i in items if i.get("current")]
if not body.get("success") or not current or current[0].get("sessionId") != os.environ["SESSION_B"]:
    sys.exit(f"Danh sách thiết bị không đánh dấu phiên hiện tại đúng: {body}")
if not any(i.get("status") == "REPLACED" for i in items):
    sys.exit(f"Thiếu lịch sử phiên bị thay thế: {body}")
PY
ok "Danh sách thiết bị ghi nhận phiên hiện tại và lịch sử bị thay thế"

check_status 200 -X POST "$GATEWAY_URL/api/v1/auth/devices/$SESSION_B/logout" \
  -H "Authorization: Bearer $TOKEN"
after_logout_code="$(curl -sS -o /dev/null -w '%{http_code}' "$GATEWAY_URL/api/v1/auth/me" \
  -H "Authorization: Bearer $TOKEN" || echo "000")"
[[ "$after_logout_code" == "401" ]] || fail "Token sau khi đăng xuất thiết bị vẫn truy cập được (nhận $after_logout_code)"
ok "Đăng xuất thiết bị từ xa có hiệu lực ngay (token cũ bị 401)"

echo "Smoke test 5 dịch vụ qua Gateway ĐẠT."
