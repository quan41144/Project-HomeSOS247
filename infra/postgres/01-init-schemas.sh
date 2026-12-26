#!/usr/bin/env bash
# Khởi tạo / đồng bộ 4 DB + 4 role tách quyền từ biến môi trường container.
# Được Docker entrypoint chạy tự động lần đầu (fresh volume), có thể chạy lại thủ công.
set -Eeuo pipefail

: "${USER_DB_APP_PASSWORD:?USER_DB_APP_PASSWORD is required (check .env)}"
: "${COMMERCE_DB_PASSWORD:?COMMERCE_DB_PASSWORD is required (check .env)}"
: "${PAYMENT_DB_PASSWORD:?PAYMENT_DB_PASSWORD is required (check .env)}"
: "${AI_DB_PASSWORD:?AI_DB_PASSWORD is required (check .env)}"

PG_USER="${POSTGRES_USER:-postgres}"
SQL_FILE="${INIT_SCHEMAS_SQL:-/opt/homesos/init-schemas.sql}"

psql -v ON_ERROR_STOP=1 \
  --username "${PG_USER}" \
  --dbname postgres \
  --set=user_staff_pw="${USER_DB_APP_PASSWORD}" \
  --set=commerce_pw="${COMMERCE_DB_PASSWORD}" \
  --set=payment_pw="${PAYMENT_DB_PASSWORD}" \
  --set=ai_pw="${AI_DB_PASSWORD}" \
  --file "${SQL_FILE}"

echo "[init-schemas] 4 databases/4 isolated roles + pgvector are ready."
