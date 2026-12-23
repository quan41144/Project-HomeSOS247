-- ============================================================================
-- HomeSOS 247 (v2.4) — DB1: user_db (user-staff-service)
-- Flyway Migration: V2__seed_hanoi_zones_wards.sql
-- Scope: 6 service_zones & 48 urban wards of Hanoi (2-tier admin model,
--        Resolution 1656/NQ-UBTVQH15) with old_district_label for search.
-- ============================================================================

-- 1. Seed 6 urban service zones (idempotent upsert by code)
insert into service_zones (code, name, is_active)
values
    ('HN_TRUNG_TAM', 'Cụm Trung tâm (Hoàn Kiếm - Ba Đình - Hai Bà Trưng)', true),
    ('HN_DONG_DA_THANH_XUAN', 'Cụm Đống Đa - Thanh Xuân', true),
    ('HN_HA_DONG', 'Cụm Hà Đông - Thanh Liệt', true),
    ('HN_CAU_GIAY_TU_LIEM', 'Cụm Cầu Giấy - Từ Liêm', true),
    ('HN_HOANG_MAI', 'Cụm Hoàng Mai', true),
    ('HN_TAY_HO_LONG_BIEN', 'Cụm Tây Hồ - Long Biên', true)
on conflict (code) do update
set name = excluded.name,
    is_active = excluded.is_active;

-- 2. Seed 48 urban wards mapped to service_zones by zone code
with ward_seed (zone_code, code, name, old_district_label) as (
    values
        ('HN_TRUNG_TAM', 'HN_HOAN_KIEM', 'Phường Hoàn Kiếm', 'Quận Hoàn Kiếm (cũ)'),
        ('HN_TRUNG_TAM', 'HN_CUA_NAM', 'Phường Cửa Nam', 'Quận Hoàn Kiếm (cũ)'),
        ('HN_TRUNG_TAM', 'HN_BA_DINH', 'Phường Ba Đình', 'Quận Ba Đình (cũ)'),
        ('HN_TRUNG_TAM', 'HN_NGOC_HA', 'Phường Ngọc Hà', 'Quận Ba Đình (cũ)'),
        ('HN_TRUNG_TAM', 'HN_GIANG_VO', 'Phường Giảng Võ', 'Quận Ba Đình (cũ)'),
        ('HN_TRUNG_TAM', 'HN_HAI_BA_TRUNG', 'Phường Hai Bà Trưng', 'Quận Hai Bà Trưng (cũ)'),
        ('HN_TRUNG_TAM', 'HN_BACH_MAI', 'Phường Bạch Mai', 'Quận Hai Bà Trưng (cũ)'),
        ('HN_TRUNG_TAM', 'HN_VINH_TUY', 'Phường Vĩnh Tuy', 'Quận Hai Bà Trưng (cũ)'),
        ('HN_DONG_DA_THANH_XUAN', 'HN_DONG_DA', 'Phường Đống Đa', 'Quận Đống Đa (cũ)'),
        ('HN_DONG_DA_THANH_XUAN', 'HN_O_CHO_DUA', 'Phường Ô Chợ Dừa', 'Quận Đống Đa (cũ)'),
        ('HN_DONG_DA_THANH_XUAN', 'HN_VAN_MIEU_QTG', 'Phường Văn Miếu - Quốc Tử Giám', 'Quận Đống Đa (cũ)'),
        ('HN_DONG_DA_THANH_XUAN', 'HN_LANG', 'Phường Láng', 'Quận Đống Đa (cũ)'),
        ('HN_DONG_DA_THANH_XUAN', 'HN_KIM_LIEN', 'Phường Kim Liên', 'Quận Đống Đa (cũ)'),
        ('HN_DONG_DA_THANH_XUAN', 'HN_THANH_XUAN', 'Phường Thanh Xuân', 'Quận Thanh Xuân (cũ)'),
        ('HN_DONG_DA_THANH_XUAN', 'HN_PHUONG_LIET', 'Phường Phương Liệt', 'Quận Thanh Xuân (cũ)'),
        ('HN_DONG_DA_THANH_XUAN', 'HN_KHUONG_DINH', 'Phường Khương Đình', 'Quận Thanh Xuân (cũ)'),
        ('HN_HA_DONG', 'HN_HA_DONG', 'Phường Hà Đông', 'Quận Hà Đông (cũ)'),
        ('HN_HA_DONG', 'HN_KIEN_HUNG', 'Phường Kiến Hưng', 'Quận Hà Đông (cũ)'),
        ('HN_HA_DONG', 'HN_DUONG_NOI', 'Phường Dương Nội', 'Quận Hà Đông (cũ)'),
        ('HN_HA_DONG', 'HN_PHU_LUONG', 'Phường Phú Lương', 'Quận Hà Đông (cũ)'),
        ('HN_HA_DONG', 'HN_YEN_NGHIA', 'Phường Yên Nghĩa', 'Quận Hà Đông (cũ)'),
        ('HN_HA_DONG', 'HN_THANH_LIET', 'Phường Thanh Liệt', 'Huyện Thanh Trì (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_CAU_GIAY', 'Phường Cầu Giấy', 'Quận Cầu Giấy (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_NGHIA_DO', 'Phường Nghĩa Đô', 'Quận Cầu Giấy (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_YEN_HOA', 'Phường Yên Hòa', 'Quận Cầu Giấy (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_TU_LIEM', 'Phường Từ Liêm', 'Quận Nam Từ Liêm (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_DAI_MO', 'Phường Đại Mỗ', 'Quận Nam Từ Liêm (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_TAY_MO', 'Phường Tây Mỗ', 'Quận Nam Từ Liêm (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_XUAN_PHUONG', 'Phường Xuân Phương', 'Quận Nam Từ Liêm (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_TAY_TUU', 'Phường Tây Tựu', 'Quận Bắc Từ Liêm (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_PHU_DIEN', 'Phường Phú Diễn', 'Quận Bắc Từ Liêm (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_DONG_NGAC', 'Phường Đông Ngạc', 'Quận Bắc Từ Liêm (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_THUONG_CAT', 'Phường Thượng Cát', 'Quận Bắc Từ Liêm (cũ)'),
        ('HN_CAU_GIAY_TU_LIEM', 'HN_XUAN_DINH', 'Phường Xuân Đỉnh', 'Quận Bắc Từ Liêm (cũ)'),
        ('HN_HOANG_MAI', 'HN_HOANG_MAI', 'Phường Hoàng Mai', 'Quận Hoàng Mai (cũ)'),
        ('HN_HOANG_MAI', 'HN_TUONG_MAI', 'Phường Tương Mai', 'Quận Hoàng Mai (cũ)'),
        ('HN_HOANG_MAI', 'HN_HOANG_LIET', 'Phường Hoàng Liệt', 'Quận Hoàng Mai (cũ)'),
        ('HN_HOANG_MAI', 'HN_VINH_HUNG', 'Phường Vĩnh Hưng', 'Quận Hoàng Mai (cũ)'),
        ('HN_HOANG_MAI', 'HN_DINH_CONG', 'Phường Định Công', 'Quận Hoàng Mai (cũ)'),
        ('HN_HOANG_MAI', 'HN_LINH_NAM', 'Phường Lĩnh Nam', 'Quận Hoàng Mai (cũ)'),
        ('HN_HOANG_MAI', 'HN_YEN_SO', 'Phường Yên Sở', 'Quận Hoàng Mai (cũ)'),
        ('HN_TAY_HO_LONG_BIEN', 'HN_TAY_HO', 'Phường Tây Hồ', 'Quận Tây Hồ (cũ)'),
        ('HN_TAY_HO_LONG_BIEN', 'HN_HONG_HA', 'Phường Hồng Hà', 'Quận Tây Hồ - Ba Đình - Hoàn Kiếm (cũ)'),
        ('HN_TAY_HO_LONG_BIEN', 'HN_PHU_THUONG', 'Phường Phú Thượng', 'Quận Tây Hồ (cũ)'),
        ('HN_TAY_HO_LONG_BIEN', 'HN_LONG_BIEN', 'Phường Long Biên', 'Quận Long Biên (cũ)'),
        ('HN_TAY_HO_LONG_BIEN', 'HN_BO_DE', 'Phường Bồ Đề', 'Quận Long Biên (cũ)'),
        ('HN_TAY_HO_LONG_BIEN', 'HN_VIET_HUNG', 'Phường Việt Hưng', 'Quận Long Biên (cũ)'),
        ('HN_TAY_HO_LONG_BIEN', 'HN_PHUC_LOI', 'Phường Phúc Lợi', 'Quận Long Biên (cũ)')
)
insert into wards (zone_id, code, name, old_district_label)
select sz.id, ws.code, ws.name, ws.old_district_label
from ward_seed ws
join service_zones sz on sz.code = ws.zone_code
on conflict (code) do update
set zone_id = excluded.zone_id,
    name = excluded.name,
    old_district_label = excluded.old_district_label;
