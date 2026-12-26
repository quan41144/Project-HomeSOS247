#!/usr/bin/env bash
# Healthcheck cho container Postgres: xác nhận cả 4 DB nhận kết nối và ai_db có pgvector.
set -Eeuo pipefail

PG_USER="${POSTGRES_USER:-postgres}"

for db in user_db commerce_db payment_db ai_db; do
  pg_isready -q -U "$PG_USER" -d "$db" || exit 1
done

psql -U "$PG_USER" -d ai_db -tAc "SELECT 1 FROM pg_extension WHERE extname = 'vector'" | grep -qx 1
