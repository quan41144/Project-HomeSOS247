-- ============================================================
-- HomeSOS 247 — 4 Databases / 4 Isolated Users + pgvector
-- Lưu ý: Đổi mật khẩu khớp với file .env trước khi chạy lần đầu
-- ============================================================

-- 1. Tạo 4 role riêng biệt (không có quyền SUPERUSER/CREATEDB/CREATEROLE)
CREATE ROLE user_staff_user LOGIN PASSWORD '123456' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE ROLE commerce_user   LOGIN PASSWORD '123456' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE ROLE payment_user    LOGIN PASSWORD '123456' NOSUPERUSER NOCREATEDB NOCREATEROLE;
CREATE ROLE ai_user         LOGIN PASSWORD '123456' NOSUPERUSER NOCREATEDB NOCREATEROLE;

-- 2. Tạo 4 database với owner tương ứng
CREATE DATABASE user_db     OWNER user_staff_user;
CREATE DATABASE commerce_db OWNER commerce_user;
CREATE DATABASE payment_db  OWNER payment_user;
CREATE DATABASE ai_db       OWNER ai_user;

-- 3. Thu hồi quyền CONNECT mặc định của PUBLIC trên cả 4 DB
REVOKE ALL ON DATABASE user_db     FROM PUBLIC;
REVOKE ALL ON DATABASE commerce_db FROM PUBLIC;
REVOKE ALL ON DATABASE payment_db  FROM PUBLIC;
REVOKE ALL ON DATABASE ai_db       FROM PUBLIC;

GRANT CONNECT, TEMPORARY ON DATABASE user_db     TO user_staff_user;
GRANT CONNECT, TEMPORARY ON DATABASE commerce_db TO commerce_user;
GRANT CONNECT, TEMPORARY ON DATABASE payment_db  TO payment_user;
GRANT CONNECT, TEMPORARY ON DATABASE ai_db       TO ai_user;

-- 4. Cô lập schema public cho từng DB
\connect user_db
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT ALL ON SCHEMA public TO user_staff_user;

\connect commerce_db
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT ALL ON SCHEMA public TO commerce_user;

\connect payment_db
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT ALL ON SCHEMA public TO payment_user;

-- 5. Cô lập schema public + cài extension pgvector trong ai_db
\connect ai_db
CREATE EXTENSION IF NOT EXISTS vector;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT ALL ON SCHEMA public TO ai_user;
GRANT USAGE ON SCHEMA public TO ai_user;
