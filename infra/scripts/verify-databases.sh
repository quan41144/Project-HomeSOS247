#!/usr/bin/env bash
# Xác minh 4 database, 4 role tách quyền và pgvector sau khi container Postgres healthy.
# Dùng được cả local và CI: bash infra/scripts/verify-databases.sh
set -Eeuo pipefail

CONTAINER="${POSTGRES_CONTAINER:-homesos-postgres}"
PG_USER="${POSTGRES_USER:-postgres}"
WAIT_SECONDS="${WAIT_SECONDS:-90}"

fail() { echo "[FAIL] $*" >&2; exit 1; }
info() { echo "[ OK ] $*"; }

docker inspect "$CONTAINER" >/dev/null 2>&1 || fail "Container $CONTAINER không tồn tại"

echo "Chờ $CONTAINER healthy (tối đa ${WAIT_SECONDS}s)..."
deadline=$((SECONDS + WAIT_SECONDS))
status="unknown"
while (( SECONDS < deadline )); do
  status="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}no-healthcheck{{end}}' "$CONTAINER" 2>/dev/null || echo missing)"
  [[ "$status" == "healthy" ]] && break
  sleep 2
done
[[ "$status" == "healthy" ]] || fail "Postgres chưa healthy (status=$status)"
info "Postgres healthy"

psql_root() {
  docker exec -i "$CONTAINER" psql -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 -tAc "$1"
}

# 1. 4 DB tồn tại
for db in user_db commerce_db payment_db ai_db; do
  [[ "$(psql_root "SELECT 1 FROM pg_database WHERE datname = '$db'")" == "1" ]] || fail "Thiếu database $db"
  info "Database $db tồn tại"
done

# 2. 4 role có LOGIN, không SUPERUSER/CREATEDB/CREATEROLE
role_count="$(psql_root "SELECT count(*) FROM pg_roles WHERE rolname IN ('user_staff_user','commerce_user','payment_user','ai_user') AND rolcanlogin AND NOT rolsuper AND NOT rolcreatedb AND NOT rolcreaterole")"
[[ "$role_count" == "4" ]] || fail "Role không đúng thuộc tính tách quyền (khớp=$role_count/4)"
info "4 role tách quyền đúng thuộc tính"

# 3. pgvector trong ai_db
vector_version="$(docker exec -i "$CONTAINER" psql -U "$PG_USER" -d ai_db -tAc "SELECT extversion FROM pg_extension WHERE extname = 'vector'")"
[[ -n "$vector_version" ]] || fail "Extension vector chưa cài trong ai_db"
info "ai_db có pgvector $vector_version"

# 4. Đăng nhập đúng role vào đúng DB (qua TCP để buộc kiểm mật khẩu)
check_login() {
  local user="$1" db="$2" pw_var="$3"
  if docker exec -i "$CONTAINER" bash -c "PGPASSWORD=\"\$$pw_var\" psql -h 127.0.0.1 -U $user -d $db -tAc 'SELECT 1'" >/dev/null 2>&1; then
    info "Login $user -> $db thành công"
  else
    fail "Không đăng nhập được $user -> $db (kiểm mật khẩu trong .env)"
  fi
}
check_login user_staff_user user_db USER_DB_APP_PASSWORD
check_login commerce_user commerce_db COMMERCE_DB_PASSWORD
check_login payment_user payment_db PAYMENT_DB_PASSWORD
check_login ai_user ai_db AI_DB_PASSWORD

# 5. Cô lập chéo: role không được vào DB khác
check_denied() {
  local user="$1" db="$2" pw_var="$3"
  if docker exec -i "$CONTAINER" bash -c "PGPASSWORD=\"\$$pw_var\" psql -h 127.0.0.1 -U $user -d $db -tAc 'SELECT 1'" >/dev/null 2>&1; then
    fail "Cô lập lỗi: $user vẫn kết nối được $db"
  fi
  info "Cô lập đúng: $user bị từ chối vào $db"
}
check_denied user_staff_user commerce_db USER_DB_APP_PASSWORD
check_denied commerce_user payment_db COMMERCE_DB_PASSWORD
check_denied payment_user ai_db PAYMENT_DB_PASSWORD
check_denied ai_user user_db AI_DB_PASSWORD

# 6. PUBLIC không còn CONNECT trên cả 4 DB
for db in user_db commerce_db payment_db ai_db; do
  public_can_connect="$(psql_root "SELECT COALESCE(bool_or(a.grantee = 0 AND a.privilege_type = 'CONNECT'), false) FROM pg_database d, LATERAL aclexplode(COALESCE(d.datacl, acldefault('d', d.datdba))) a WHERE d.datname = '$db'")"
  [[ "$public_can_connect" == "f" ]] || fail "PUBLIC vẫn có CONNECT trên $db"
done
info "PUBLIC đã bị thu hồi CONNECT trên cả 4 DB"

echo "Tất cả kiểm tra 4 DB/4 user + pgvector đều ĐẠT."
