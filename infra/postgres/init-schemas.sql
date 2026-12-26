-- ============================================================
-- HomeSOS 247 — 4 Databases / 4 Isolated Owners + pgvector
-- File được gọi bởi 01-init-schemas.sh (psql -v ...).
-- Có thể chạy lại để đồng bộ mật khẩu role theo .env:
--   docker compose exec -T postgres bash /docker-entrypoint-initdb.d/01-init-schemas.sh
-- Không hard-code mật khẩu trong file này.
-- ============================================================

\set ON_ERROR_STOP on

-- 1. Tạo role nếu chưa có (không SUPERUSER / CREATEDB / CREATEROLE)
SELECT format(
    'CREATE ROLE %I LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE',
    'user_staff_user', :'user_staff_pw'
)
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'user_staff_user')
\gexec

SELECT format(
    'CREATE ROLE %I LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE',
    'commerce_user', :'commerce_pw'
)
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'commerce_user')
\gexec

SELECT format(
    'CREATE ROLE %I LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE',
    'payment_user', :'payment_pw'
)
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'payment_user')
\gexec

SELECT format(
    'CREATE ROLE %I LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE',
    'ai_user', :'ai_pw'
)
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ai_user')
\gexec

-- 2. Đồng bộ mật khẩu + thuộc tính role mỗi lần chạy (hỗ trợ xoay mật khẩu)
ALTER ROLE user_staff_user WITH LOGIN PASSWORD :'user_staff_pw' NOSUPERUSER NOCREATEDB NOCREATEROLE;
ALTER ROLE commerce_user   WITH LOGIN PASSWORD :'commerce_pw'   NOSUPERUSER NOCREATEDB NOCREATEROLE;
ALTER ROLE payment_user    WITH LOGIN PASSWORD :'payment_pw'    NOSUPERUSER NOCREATEDB NOCREATEROLE;
ALTER ROLE ai_user         WITH LOGIN PASSWORD :'ai_pw'         NOSUPERUSER NOCREATEDB NOCREATEROLE;

-- 3. Tạo 4 database nếu chưa có, đảm bảo owner đúng
SELECT 'CREATE DATABASE user_db OWNER user_staff_user'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'user_db')
\gexec

SELECT 'CREATE DATABASE commerce_db OWNER commerce_user'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'commerce_db')
\gexec

SELECT 'CREATE DATABASE payment_db OWNER payment_user'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'payment_db')
\gexec

SELECT 'CREATE DATABASE ai_db OWNER ai_user'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'ai_db')
\gexec

-- Chỉ đổi owner khi đang lệch (tránh lỗi khi DB đang có kết nối lúc chạy lại)
SELECT 'ALTER DATABASE user_db OWNER TO user_staff_user'
WHERE EXISTS (
    SELECT 1 FROM pg_database d JOIN pg_roles r ON r.oid = d.datdba
    WHERE d.datname = 'user_db' AND r.rolname <> 'user_staff_user'
)
\gexec

SELECT 'ALTER DATABASE commerce_db OWNER TO commerce_user'
WHERE EXISTS (
    SELECT 1 FROM pg_database d JOIN pg_roles r ON r.oid = d.datdba
    WHERE d.datname = 'commerce_db' AND r.rolname <> 'commerce_user'
)
\gexec

SELECT 'ALTER DATABASE payment_db OWNER TO payment_user'
WHERE EXISTS (
    SELECT 1 FROM pg_database d JOIN pg_roles r ON r.oid = d.datdba
    WHERE d.datname = 'payment_db' AND r.rolname <> 'payment_user'
)
\gexec

SELECT 'ALTER DATABASE ai_db OWNER TO ai_user'
WHERE EXISTS (
    SELECT 1 FROM pg_database d JOIN pg_roles r ON r.oid = d.datdba
    WHERE d.datname = 'ai_db' AND r.rolname <> 'ai_user'
)
\gexec

-- 4. Thu hồi quyền CONNECT mặc định của PUBLIC trên cả 4 DB
REVOKE ALL ON DATABASE user_db     FROM PUBLIC;
REVOKE ALL ON DATABASE commerce_db FROM PUBLIC;
REVOKE ALL ON DATABASE payment_db  FROM PUBLIC;
REVOKE ALL ON DATABASE ai_db       FROM PUBLIC;

GRANT CONNECT, TEMPORARY ON DATABASE user_db     TO user_staff_user;
GRANT CONNECT, TEMPORARY ON DATABASE commerce_db TO commerce_user;
GRANT CONNECT, TEMPORARY ON DATABASE payment_db  TO payment_user;
GRANT CONNECT, TEMPORARY ON DATABASE ai_db       TO ai_user;

-- 5. Cô lập schema public cho từng DB
\connect user_db
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO user_staff_user;

\connect commerce_db
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO commerce_user;

\connect payment_db
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO payment_user;

-- 6. Cô lập schema public + cài extension pgvector trong ai_db
\connect ai_db
CREATE EXTENSION IF NOT EXISTS vector;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO ai_user;
