-- ============================================================================
-- V3: Staff self-onboarding (admin chỉ cấp tài khoản + mật khẩu, thợ tự khai PII & CCCD)
-- - users.full_name được phép NULL cho tới khi thợ tự cập nhật hồ sơ
-- - staff_profiles: các cột CCCD được phép NULL cho tới khi thợ tự nộp
--   (unique constraint trên cccd_hmac vẫn giữ; PostgreSQL cho phép nhiều NULL)
-- ============================================================================

alter table users
    alter column full_name drop not null;

alter table staff_profiles
    alter column cccd_encrypted drop not null,
    alter column cccd_hmac drop not null,
    alter column cccd_masked drop not null;
