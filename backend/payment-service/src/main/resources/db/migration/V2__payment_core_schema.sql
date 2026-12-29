-- ============================================================================
-- HomeSOS 247 — DB: payment_db (payment-service)
-- Flyway Migration: V2__payment_core_schema.sql
-- Target RDBMS: PostgreSQL 17+ (UTC timestamptz; business timezone: Asia/Ho_Chi_Minh)
-- Nguồn sự thật dòng tiền: ví 2 túi, sổ cái append-only, phân bổ hoàn đúng túi,
-- VietQR, webhook chống trùng provider_tx_id, unmatched, outbox & đối soát.
-- Thứ tự tạo bảng theo DAG thuần, không vòng FK.
-- ============================================================================

create or replace function set_updated_at()
returns trigger
language plpgsql
as $$
begin
    new.updated_at = now();
    return new;
end;
$$;

create or replace function prevent_ledger_mutation()
returns trigger
language plpgsql
as $$
begin
    raise exception 'wallet_transactions is append-only (% is not allowed)', tg_op;
end;
$$;

create or replace function prevent_ledger_truncate()
returns trigger
language plpgsql
as $$
begin
    raise exception 'wallet_transactions is append-only (TRUNCATE is not allowed)';
end;
$$;

-- ============================================================================
-- 1. Ví 2 túi (tạo lười theo user_id)
-- ============================================================================
create table wallets (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null,
    real_balance bigint not null default 0,
    demo_balance bigint not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),

    constraint uq_wallets_user_id unique (user_id),
    constraint chk_wallets_real_non_negative check (real_balance >= 0),
    constraint chk_wallets_demo_non_negative check (demo_balance >= 0)
);

create trigger trg_wallets_set_updated_at
before update on wallets
for each row execute function set_updated_at();

-- ============================================================================
-- 2. Lệnh / ý định thanh toán
-- ============================================================================
create table payments (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null,
    order_id uuid,
    order_type varchar(30),
    purpose varchar(20) not null,
    method varchar(20) not null,
    amount bigint not null,
    refunded_amount bigint not null default 0,
    status varchar(30) not null default 'PENDING',
    idempotency_key varchar(120),
    paid_at timestamptz,
    cash_staff_confirmed_at timestamptz,
    cash_customer_confirmed_at timestamptz,
    cash_admin_reconciled_at timestamptz,
    cash_admin_reconciled_by uuid,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),

    constraint uq_payments_idempotency_key unique (idempotency_key),
    constraint chk_payments_amount_positive check (amount > 0),
    constraint chk_payments_refunded_range check (refunded_amount >= 0 and refunded_amount <= amount),
    constraint chk_payments_order_type check (order_type is null or order_type in ('PURCHASE_ORDER', 'SERVICE_ORDER', 'DEBT_PAYMENT')),
    constraint chk_payments_purpose check (purpose in ('ORDER_PAYMENT', 'WALLET_TOPUP')),
    constraint chk_payments_method check (method in ('WALLET', 'VIETQR', 'CASH')),
    constraint chk_payments_status check (status in ('PENDING', 'COMPLETED', 'EXPIRED', 'CANCELLED', 'REFUNDED', 'PARTIALLY_REFUNDED')),
    constraint chk_payments_purpose_method_order check (
        (purpose = 'WALLET_TOPUP' and method = 'VIETQR' and order_id is null and order_type is null)
        or
        (purpose = 'ORDER_PAYMENT' and order_id is not null and order_type is not null)
    )
);

create index idx_payments_user_created on payments (user_id, created_at desc);
create index idx_payments_order on payments (order_id);
create index idx_payments_status on payments (status, created_at desc);

create trigger trg_payments_set_updated_at
before update on payments
for each row execute function set_updated_at();

-- ============================================================================
-- 3. Idempotency-Key (Stripe-style: IN_PROGRESS -> DONE, hash payload, TTL)
-- ============================================================================
create table idempotency_keys (
    id uuid primary key default gen_random_uuid(),
    scope varchar(50) not null,
    idempotency_key varchar(120) not null,
    request_hash varchar(64) not null,
    status varchar(20) not null default 'IN_PROGRESS',
    response_status integer,
    response_body jsonb,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,

    constraint uq_idempotency_scope_key unique (scope, idempotency_key),
    constraint chk_idempotency_status check (status in ('IN_PROGRESS', 'DONE'))
);

create index idx_idempotency_expires_at on idempotency_keys (expires_at);

-- ============================================================================
-- 4. Hoàn tiền theo lệnh thanh toán (phân bổ real/demo chính xác)
-- ============================================================================
create table payment_refunds (
    id uuid primary key default gen_random_uuid(),
    payment_id uuid not null,
    idempotency_key varchar(120),
    amount bigint not null,
    refunded_real_amount bigint not null default 0,
    refunded_demo_amount bigint not null default 0,
    reason varchar(40) not null,
    refund_destination varchar(20) not null,
    status varchar(20) not null default 'COMPLETED',
    refunded_by uuid,
    note text,
    created_at timestamptz not null default now(),

    constraint fk_payment_refunds_payment foreign key (payment_id) references payments (id) on delete restrict,
    constraint uq_payment_refunds_idempotency_key unique (idempotency_key),
    constraint chk_payment_refunds_amount_positive check (amount > 0),
    constraint chk_payment_refunds_split check (
        refunded_real_amount >= 0
        and refunded_demo_amount >= 0
        and refunded_real_amount + refunded_demo_amount = amount
    ),
    constraint chk_payment_refunds_reason check (reason in ('ORDER_CANCELLED', 'DELIVERY_FAILED', 'DISPUTE_FULL', 'DISPUTE_PARTIAL', 'ADMIN_ADJUST')),
    constraint chk_payment_refunds_destination check (
        (refund_destination = 'WALLET_REAL' and refunded_real_amount = amount and refunded_demo_amount = 0)
        or
        (refund_destination = 'WALLET_DEMO' and refunded_demo_amount = amount and refunded_real_amount = 0)
        or
        (refund_destination = 'MIXED' and refunded_real_amount > 0 and refunded_demo_amount > 0)
    ),
    constraint chk_payment_refunds_status check (status in ('COMPLETED'))
);

create index idx_payment_refunds_payment on payment_refunds (payment_id);

-- ============================================================================
-- 5. Mã VietQR động (hạn 14 phút < giữ kho 15 phút)
-- ============================================================================
create table vietqr_payment_codes (
    id uuid primary key default gen_random_uuid(),
    payment_code varchar(32) not null,
    purpose varchar(20) not null,
    user_id uuid not null,
    payment_id uuid,
    target_order_id uuid,
    amount bigint not null,
    status varchar(20) not null default 'PENDING',
    expires_at timestamptz not null,
    paid_at timestamptz,
    created_at timestamptz not null default now(),

    constraint uq_vietqr_payment_codes_code unique (payment_code),
    constraint fk_vietqr_codes_payment foreign key (payment_id) references payments (id) on delete restrict,
    constraint chk_vietqr_codes_amount_positive check (amount > 0),
    constraint chk_vietqr_codes_purpose check (purpose in ('WALLET_TOPUP', 'ORDER_PAYMENT')),
    constraint chk_vietqr_codes_status check (status in ('PENDING', 'PAID', 'EXPIRED', 'CANCELLED')),
    constraint chk_vietqr_codes_expiry_after_created check (expires_at > created_at)
);

create index idx_vietqr_codes_status_expires on vietqr_payment_codes (status, expires_at);
create index idx_vietqr_codes_user_created on vietqr_payment_codes (user_id, created_at desc);

-- ============================================================================
-- 6. Phân bổ nguồn tiền của 1 lệnh thanh toán (REAL/DEMO) — hoàn đúng túi
-- ============================================================================
create table payment_allocations (
    id uuid primary key default gen_random_uuid(),
    payment_id uuid not null,
    wallet_id uuid not null,
    pocket varchar(10) not null,
    amount bigint not null,
    refunded_amount bigint not null default 0,
    created_at timestamptz not null default now(),

    constraint fk_payment_allocations_payment foreign key (payment_id) references payments (id) on delete restrict,
    constraint fk_payment_allocations_wallet foreign key (wallet_id) references wallets (id) on delete restrict,
    constraint uq_payment_allocations_payment_pocket unique (payment_id, pocket),
    constraint chk_payment_allocations_pocket check (pocket in ('REAL', 'DEMO')),
    constraint chk_payment_allocations_amount_positive check (amount > 0),
    constraint chk_payment_allocations_refunded_range check (refunded_amount >= 0 and refunded_amount <= amount)
);

create index idx_payment_allocations_wallet on payment_allocations (wallet_id);

-- ============================================================================
-- 7. Giao dịch ngân hàng thật từ webhook (chống trùng provider_tx_id)
-- ============================================================================
create table bank_transfers (
    id uuid primary key default gen_random_uuid(),
    provider varchar(20) not null,
    provider_tx_id varchar(128) not null,
    transfer_type varchar(10) not null,
    amount bigint not null,
    content text,
    account_number varchar(64),
    transfer_time timestamptz,
    raw_payload jsonb not null,
    match_status varchar(20) not null default 'UNMATCHED',
    matched_vietqr_code_id uuid,
    matched_payment_id uuid,
    processed_at timestamptz,
    created_at timestamptz not null default now(),

    constraint uq_bank_transfers_provider_tx unique (provider, provider_tx_id),
    constraint fk_bank_transfers_vietqr foreign key (matched_vietqr_code_id) references vietqr_payment_codes (id) on delete restrict,
    constraint fk_bank_transfers_payment foreign key (matched_payment_id) references payments (id) on delete restrict,
    constraint chk_bank_transfers_provider check (provider in ('PAYOS', 'SEPAY')),
    constraint chk_bank_transfers_type check (transfer_type in ('IN', 'OUT')),
    constraint chk_bank_transfers_amount_positive check (amount > 0),
    constraint chk_bank_transfers_match_status check (match_status in ('MATCHED', 'UNMATCHED', 'LATE_REFUND'))
);

create index idx_bank_transfers_created on bank_transfers (created_at desc);
create index idx_bank_transfers_content on bank_transfers (provider_tx_id);

-- ============================================================================
-- 8. Sổ cái ví — APPEND-ONLY (trigger chặn UPDATE/DELETE/TRUNCATE)
--    entry_group_id gom nhiều bút toán cùng 1 giao dịch logic (double-entry trace)
--    counter_account là tài khoản đối ứng để đối soát kế toán kép
-- ============================================================================
create table wallet_transactions (
    id uuid primary key default gen_random_uuid(),
    wallet_id uuid not null,
    user_id uuid not null,
    transaction_type varchar(32) not null,
    pocket varchar(10) not null,
    direction varchar(10) not null,
    amount bigint not null,
    balance_after_real bigint not null,
    balance_after_demo bigint not null,
    entry_group_id uuid not null default gen_random_uuid(),
    counter_account varchar(40) not null,
    payment_id uuid,
    payment_refund_id uuid,
    bank_transfer_id uuid,
    created_by uuid,
    note text,
    created_at timestamptz not null default now(),

    constraint fk_wallet_transactions_wallet foreign key (wallet_id) references wallets (id) on delete restrict,
    constraint fk_wallet_transactions_payment foreign key (payment_id) references payments (id) on delete restrict,
    constraint fk_wallet_transactions_refund foreign key (payment_refund_id) references payment_refunds (id) on delete restrict,
    constraint fk_wallet_transactions_bank_transfer foreign key (bank_transfer_id) references bank_transfers (id) on delete restrict,
    constraint chk_wallet_transactions_amount_positive check (amount > 0),
    constraint chk_wallet_transactions_balance_real check (balance_after_real >= 0),
    constraint chk_wallet_transactions_balance_demo check (balance_after_demo >= 0),
    constraint chk_wallet_transactions_pocket check (pocket in ('REAL', 'DEMO')),
    constraint chk_wallet_transactions_direction check (direction in ('CREDIT', 'DEBIT')),
    constraint chk_wallet_transactions_type_pocket_direction check (
        (transaction_type = 'TOPUP_VIETQR' and pocket = 'REAL' and direction = 'CREDIT')
        or (transaction_type = 'ADMIN_CREDIT' and pocket = 'DEMO' and direction = 'CREDIT')
        or (transaction_type = 'REAL_PAYMENT' and pocket = 'REAL' and direction = 'DEBIT')
        or (transaction_type = 'REAL_PAYMENT_REFUND' and pocket = 'REAL' and direction = 'CREDIT')
        or (transaction_type = 'DEMO_CREDIT' and pocket = 'DEMO' and direction = 'DEBIT')
        or (transaction_type = 'DEMO_CREDIT_REFUND' and pocket = 'DEMO' and direction = 'CREDIT')
        or (transaction_type = 'LATE_PAYMENT_REFUND' and pocket = 'REAL' and direction = 'CREDIT')
        or (transaction_type = 'CASH_DISPUTE_REFUND' and pocket = 'REAL' and direction = 'CREDIT')
    ),
    constraint chk_wallet_transactions_counter_account check (
        counter_account in (
            'PROVIDER_CLEARING',
            'SYSTEM_DEMO_GRANT',
            'ORDER_REVENUE_CLEARING',
            'DEMO_REVENUE_CLEARING',
            'CASH_CLEARING'
        )
    ),
    constraint chk_wallet_transactions_admin_audit check (
        transaction_type <> 'ADMIN_CREDIT' or (created_by is not null and note is not null)
    )
);

create index idx_wallet_tx_wallet_created on wallet_transactions (wallet_id, created_at desc);
create index idx_wallet_tx_user_created on wallet_transactions (user_id, created_at desc);
create index idx_wallet_tx_type_created on wallet_transactions (transaction_type, created_at);
create index idx_wallet_tx_entry_group on wallet_transactions (entry_group_id);

create trigger trg_wallet_transactions_no_update_delete
before update or delete on wallet_transactions
for each row execute function prevent_ledger_mutation();

create trigger trg_wallet_transactions_no_truncate
before truncate on wallet_transactions
for each statement execute function prevent_ledger_truncate();

-- ============================================================================
-- 9. Chuyển khoản lệch / chưa khớp (MUST tối thiểu để đối soát)
-- ============================================================================
create table unmatched_bank_transfers (
    id uuid primary key default gen_random_uuid(),
    bank_transfer_id uuid not null,
    provider varchar(20) not null,
    provider_tx_id varchar(128) not null,
    amount bigint not null,
    content text,
    reason varchar(40) not null,
    status varchar(20) not null default 'PENDING',
    note text,
    resolved_by uuid,
    resolved_at timestamptz,
    created_at timestamptz not null default now(),

    constraint uq_unmatched_bank_transfer_id unique (bank_transfer_id),
    constraint uq_unmatched_provider_tx unique (provider, provider_tx_id),
    constraint fk_unmatched_bank_transfer foreign key (bank_transfer_id) references bank_transfers (id) on delete restrict,
    constraint chk_unmatched_provider check (provider in ('PAYOS', 'SEPAY')),
    constraint chk_unmatched_amount_positive check (amount > 0),
    constraint chk_unmatched_reason check (reason in ('CODE_NOT_FOUND', 'AMOUNT_MISMATCH', 'LATE_PAYMENT_UNRESOLVED', 'ALREADY_PAID', 'INVALID_CONTENT')),
    constraint chk_unmatched_status check (status in ('PENDING', 'RESOLVED', 'IGNORED'))
);

create index idx_unmatched_status_created on unmatched_bank_transfers (status, created_at desc);

-- ============================================================================
-- 10. Webhook inbox (chống trùng tầng event + lưu raw payload để đối soát)
-- ============================================================================
create table payment_webhook_events (
    id uuid primary key default gen_random_uuid(),
    provider varchar(20) not null,
    event_key varchar(160) not null,
    provider_tx_id varchar(128),
    event_type varchar(60),
    signature_valid boolean not null,
    raw_payload jsonb not null,
    bank_transfer_id uuid,
    received_at timestamptz not null default now(),

    constraint uq_payment_webhook_events_provider_key unique (provider, event_key),
    constraint fk_payment_webhook_events_transfer foreign key (bank_transfer_id) references bank_transfers (id) on delete restrict,
    constraint chk_payment_webhook_provider check (provider in ('PAYOS', 'SEPAY'))
);

create index idx_payment_webhook_provider_tx on payment_webhook_events (provider, provider_tx_id);

-- ============================================================================
-- 11. Transactional outbox (cải thiện vận hành: phát sự kiện sau commit)
-- ============================================================================
create table payment_outbox_events (
    id uuid primary key default gen_random_uuid(),
    aggregate_type varchar(40) not null,
    aggregate_id uuid not null,
    event_type varchar(60) not null,
    payload jsonb not null,
    status varchar(20) not null default 'PENDING',
    retry_count integer not null default 0,
    last_error text,
    created_at timestamptz not null default now(),
    published_at timestamptz,

    constraint chk_outbox_status check (status in ('PENDING', 'PUBLISHED', 'FAILED'))
);

create index idx_outbox_status_created on payment_outbox_events (status, created_at);

-- ============================================================================
-- 12. Lịch sử chạy đối soát sổ cái / số dư (job hằng ngày + chạy tay)
-- ============================================================================
create table reconciliation_runs (
    id uuid primary key default gen_random_uuid(),
    triggered_by uuid,
    trigger_source varchar(20) not null default 'SCHEDULED',
    wallets_checked integer not null default 0,
    mismatches_count integer not null default 0,
    status varchar(20) not null,
    details jsonb,
    created_at timestamptz not null default now(),

    constraint chk_reconciliation_source check (trigger_source in ('SCHEDULED', 'MANUAL')),
    constraint chk_reconciliation_status check (status in ('OK', 'MISMATCH'))
);
