import type { ConsentRecord, ConsentType } from '../services/consentApi';

export const CONSENT_TITLES: Record<ConsentType, string> = {
  SELFIE: 'Xác minh điểm danh',
  CCCD: 'Xác minh hồ sơ CCCD (CCCD)',
  ONE_TIME_LOCATION: 'Chia sẻ toạ độ',
  FIELD_PHOTO: 'Chia sẻ ảnh trực tiếp',
};

export type ConsentHistoryFilter = 'ALL' | 'ACTIVE' | 'REVOKED';

export interface ConsentSummary {
  total: number;
  active: number;
  revoked: number;
}

export function getConsentTitle(consentType: ConsentType | string): string {
  return CONSENT_TITLES[consentType as ConsentType] || consentType;
}

export function summarizeConsents(records: ConsentRecord[]): ConsentSummary {
  let active = 0;
  for (const record of records) {
    if (!record.revokedAt) active += 1;
  }
  return {
    total: records.length,
    active,
    revoked: records.length - active,
  };
}

export function filterConsentHistory(
  records: ConsentRecord[],
  filter: ConsentHistoryFilter
): ConsentRecord[] {
  if (filter === 'ALL') return records;
  if (filter === 'ACTIVE') return records.filter((r) => !r.revokedAt);
  return records.filter((r) => Boolean(r.revokedAt));
}

export function isCurrentPolicyVersion(
  record: Pick<ConsentRecord, 'policyVersion'>,
  currentVersion: string
): boolean {
  return record.policyVersion.trim() === currentVersion.trim();
}

export function formatConsentDateTime(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  const dd = String(d.getDate()).padStart(2, '0');
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const yyyy = d.getFullYear();
  const hh = String(d.getHours()).padStart(2, '0');
  const min = String(d.getMinutes()).padStart(2, '0');
  return `${dd}/${mm}/${yyyy} lúc ${hh}:${min}`;
}
