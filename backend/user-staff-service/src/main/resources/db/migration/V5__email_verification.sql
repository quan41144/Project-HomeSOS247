-- ============================================================================
-- V5: Xác minh email tài khoản (thay cho SMS OTP)
-- - users: cờ email_verified + email_verified_at
-- - email_verifications: mã xác minh 6 số lưu dạng HMAC, TTL 10 phút, giới hạn số lần nhập sai
-- - Tài khoản đã tồn tại trước khi áp dụng chính sách được giữ trạng thái đã xác minh
-- ============================================================================

alter table users
    add column email_verified boolean not null default false,
    add column email_verified_at timestamptz;

update users
set email_verified = true,
    email_verified_at = coalesce(email_verified_at, created_at)
where email_verified = false;

create table email_verifications (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null,
    email varchar(255) not null,
    code_hash varchar(64) not null,
    expires_at timestamptz not null,
    attempts integer not null default 0,
    max_attempts integer not null default 5,
    consumed_at timestamptz,
    created_at timestamptz not null default now(),

    constraint fk_email_verifications_user foreign key (user_id) references users (id) on delete cascade,
    constraint chk_email_verifications_attempts check (attempts >= 0),
    constraint chk_email_verifications_max_attempts check (max_attempts > 0)
);

create index idx_email_verifications_user_recent
    on email_verifications (user_id, created_at desc);
