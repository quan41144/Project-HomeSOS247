#!/usr/bin/env bash
# Smoke test 5 dịch vụ qua Gateway: health, chặn bypass, CORS, JWT, SSE.
# Yêu cầu: stack đã chạy (docker compose up) và biến JWT_SECRET trùng với stack.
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

[[ ${#JWT_SECRET} -ge 32 ]] || fail "JWT_SECRET phải >= 32 ký tự để ký smoke token"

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
  -H 'Access-Control-Request-Headers: authorization,content-type' || true
grep -iq '^access-control-allow-origin: capacitor://localhost' "$cors_headers" \
  || { cat "$cors_headers" >&2; rm -f "$cors_headers"; fail "Thiếu Access-Control-Allow-Origin cho capacitor://localhost"; }
rm -f "$cors_headers"
ok "CORS preflight cho capacitor://localhost đạt"

# 5. Public route user-staff qua Gateway
check_status 200 "$GATEWAY_URL/api/v1/wards"
ok "Public /api/v1/wards qua Gateway đạt"

# 6. Protected route với JWT hợp lệ + header giả bị ghi đè
TOKEN="$(JWT_SECRET="$JWT_SECRET" python3 - <<'PY'
import base64, hashlib, hmac, json, os, time

def b64(data: bytes) -> bytes:
    return base64.urlsafe_b64encode(data).rstrip(b"=")

header = b64(json.dumps({"alg": "HS256", "typ": "JWT"}, separators=(",", ":")).encode())
payload = b64(json.dumps({
    "sub": "smoke-customer",
    "role": "CUSTOMER",
    "iat": int(time.time()),
    "exp": int(time.time()) + 600,
}, separators=(",", ":")).encode())
signing_input = header + b"." + payload
signature = b64(hmac.new(os.environ["JWT_SECRET"].encode(), signing_input, hashlib.sha256).digest())
print((signing_input + b"." + signature).decode())
PY
)"

catalog_body="$(curl -fsS "$GATEWAY_URL/api/v1/catalog/ping" \
  -H "Authorization: Bearer $TOKEN" \
  -H 'X-User-Id: spoofed-admin' \
  -H 'X-User-Role: ADMIN' \
  -H 'X-Internal-Token: spoofed-token')"
CATALOG_BODY="$catalog_body" python3 - <<'PY'
import json, os, sys
body = json.loads(os.environ["CATALOG_BODY"])
data = body.get("data") or {}
if not body.get("success") or data.get("service") != "commerce-service":
    sys.exit(f"Catalog ping sai: {body}")
if data.get("userId") != "smoke-customer" or data.get("role") != "CUSTOMER":
    sys.exit(f"Gateway không ghi đè X-User-*: {data}")
PY
ok "Gateway verify JWT, xóa header giả, chuyển tiếp commerce-service"

payment_body="$(curl -fsS "$GATEWAY_URL/api/v1/payments/ping" -H "Authorization: Bearer $TOKEN")"
PAYMENT_BODY="$payment_body" python3 - <<'PY'
import json, os, sys
body = json.loads(os.environ["PAYMENT_BODY"])
data = body.get("data") or {}
if not body.get("success") or data.get("service") != "payment-service" or data.get("userId") != "smoke-customer":
    sys.exit(f"Payment ping sai: {body}")
PY
ok "Gateway chuyển tiếp payment-service"

# 7. AI chat SSE qua Gateway không bị đệm, kết thúc [DONE]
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

echo "Smoke test 5 dịch vụ qua Gateway ĐẠT."
