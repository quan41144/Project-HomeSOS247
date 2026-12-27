-- ============================================================================
-- V4: Single-device session tracking, refresh-token binding & append-only audit log
-- - device_sessions: lịch sử thiết bị + tối đa 1 phiên ACTIVE / user (partial unique index)
-- - refresh_tokens: gắn session_id + revoked_reason để phân biệt rotation/reuse với thu hồi chủ động
-- - audit_logs: append-only, chặn UPDATE/DELETE bằng trigger
-- ============================================================================

create table device_sessions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null,
    device_id varchar(128) not null,
    device_name varchar(150) not null,
    platform varchar(40) not null,
    user_agent varchar(500),
    ip_address varchar(64),
    status varchar(20) not null default 'ACTIVE',
    created_at timestamptz not null default now(),
    last_active_at timestamptz not null default now(),
    revoked_at timestamptz,
    revoked_reason varchar(100),

    constraint fk_device_sessions_user foreign key (user_id) references users (id) on delete cascade,
    constraint chk_device_sessions_status check (status in ('ACTIVE', 'LOGGED_OUT', 'REPLACED', 'REVOKED')),
    constraint chk_device_sessions_revoked check (
        (status = 'ACTIVE' and revoked_at is null)
        or (status <> 'ACTIVE' and revoked_at is not null)
    )
);

-- Bảo đảm ở tầng DB: mỗi tài khoản chỉ có tối đa 1 thiết bị ACTIVE tại một thời điểm
create unique index uq_device_sessions_one_active_per_user
    on device_sessions (user_id)
    where status = 'ACTIVE';

create index idx_device_sessions_user_recent
    on device_sessions (user_id, last_active_at desc, created_at desc);

create index idx_device_sessions_user_device
    on device_sessions (user_id, device_id);

alter table refresh_tokens
    add column session_id uuid,
    add column revoked_reason varchar(60);

alter table refresh_tokens
    add constraint fk_refresh_tokens_session
    foreign key (session_id) references device_sessions (id) on delete cascade;

create index idx_refresh_tokens_session_id
    on refresh_tokens (session_id)
    where session_id is not null;

create table audit_logs (
    id bigserial primary key,
    actor_id uuid,
    actor_role varchar(20),
    action varchar(50) not null,
    target_type varchar(40) not null,
    target_id varchar(100),
    metadata jsonb,
    created_at timestamptz not null default now()
);

create index idx_audit_logs_created_at on audit_logs (created_at desc);
create index idx_audit_logs_action_target on audit_logs (action, target_id);

create or replace function prevent_audit_log_mutation()
returns trigger
language plpgsql
as $$
begin
    raise exception 'audit_logs is append-only';
end;
$$;

create trigger trg_audit_logs_no_update_delete
before update or delete on audit_logs
for each row execute function prevent_audit_log_mutation();
