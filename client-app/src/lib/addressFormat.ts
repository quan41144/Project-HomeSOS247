export interface OldDistrictFields {
  oldDistrictName?: string | null;
  legacyDistrict?: string | null;
}

export interface WardSubtitleFields extends OldDistrictFields {
  serviceZoneName?: string | null;
}

/** Lấy nhãn quận cũ từ DTO (backend trả oldDistrictLabel / oldDistrictName / legacyDistrict). */
export function getOldDistrictName(item: OldDistrictFields): string {
  return (item.oldDistrictName || item.legacyDistrict || '').trim();
}

/**
 * Chuẩn hóa nhãn quận cũ: seed backend đã có sẵn "(cũ)" (vd. "Quận Hoàn Kiếm (cũ)"),
 * nên không nối thêm " cũ" để tránh hiển thị lặp "(cũ) cũ".
 */
export function formatOldDistrict(label?: string | null): string {
  const trimmed = label?.trim();
  if (!trimmed) return '';
  return /\(cũ\)$/i.test(trimmed) ? trimmed : `${trimmed} (cũ)`;
}

/** Dòng mô tả phụ của Phường/Xã: "Quận Hoàn Kiếm (cũ) · Cụm 1". */
export function formatWardSubtitle(item: WardSubtitleFields): string {
  const oldDistrict = formatOldDistrict(getOldDistrictName(item));
  const zoneName = item.serviceZoneName?.trim() || '';
  return [oldDistrict, zoneName].filter(Boolean).join(' · ');
}
