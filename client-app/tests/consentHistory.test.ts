import { describe, expect, it } from 'vitest';
import {
  filterConsentHistory,
  formatConsentDateTime,
  getConsentTitle,
  isCurrentPolicyVersion,
  summarizeConsents,
} from '../src/lib/consentHistory';
import type { ConsentRecord } from '../src/services/consentApi';

const records: ConsentRecord[] = [
  {
    id: 'c-1',
    consentType: 'CCCD',
    policyVersion: 'v2026.01',
    acceptedAt: '2026-12-25T03:05:00.000Z',
    revokedAt: null,
    active: true,
  },
  {
    id: 'c-2',
    consentType: 'SELFIE',
    policyVersion: 'v2026.01',
    acceptedAt: '2026-12-20T03:00:00.000Z',
    revokedAt: '2026-12-22T04:00:00.000Z',
    active: false,
  },
  {
    id: 'c-3',
    consentType: 'ONE_TIME_LOCATION',
    policyVersion: 'v2025.12',
    acceptedAt: '2026-12-10T03:00:00.000Z',
    revokedAt: '2026-12-15T03:00:00.000Z',
    active: false,
  },
];

describe('summarizeConsents', () => {
  it('counts total, active and revoked records', () => {
    expect(summarizeConsents(records)).toEqual({
      total: 3,
      active: 1,
      revoked: 2,
    });
    expect(summarizeConsents([])).toEqual({ total: 0, active: 0, revoked: 0 });
  });
});

describe('filterConsentHistory', () => {
  it('filters records by ALL, ACTIVE and REVOKED', () => {
    expect(filterConsentHistory(records, 'ALL').map((r) => r.id)).toEqual(['c-1', 'c-2', 'c-3']);
    expect(filterConsentHistory(records, 'ACTIVE').map((r) => r.id)).toEqual(['c-1']);
    expect(filterConsentHistory(records, 'REVOKED').map((r) => r.id)).toEqual(['c-2', 'c-3']);
  });
});

describe('isCurrentPolicyVersion', () => {
  it('distinguishes current policy version from legacy versions', () => {
    expect(isCurrentPolicyVersion({ policyVersion: 'v2026.01' }, 'v2026.01')).toBe(true);
    expect(isCurrentPolicyVersion({ policyVersion: ' v2026.01 ' }, 'v2026.01')).toBe(true);
    expect(isCurrentPolicyVersion({ policyVersion: 'v2025.12' }, 'v2026.01')).toBe(false);
  });
});

describe('getConsentTitle', () => {
  it('maps known consent types and falls back to raw value', () => {
    expect(getConsentTitle('SELFIE')).toBe('Xác minh điểm danh');
    expect(getConsentTitle('CCCD')).toBe('Xác minh hồ sơ CCCD (CCCD)');
    expect(getConsentTitle('ONE_TIME_LOCATION')).toBe('Chia sẻ toạ độ');
    expect(getConsentTitle('FIELD_PHOTO')).toBe('Chia sẻ ảnh trực tiếp');
    expect(getConsentTitle('UNKNOWN_TYPE')).toBe('UNKNOWN_TYPE');
  });
});

describe('formatConsentDateTime', () => {
  it('returns em dash for empty or invalid values', () => {
    expect(formatConsentDateTime(null)).toBe('—');
    expect(formatConsentDateTime(undefined)).toBe('—');
    expect(formatConsentDateTime('not-a-date')).toBe('—');
  });

  it('formats local date time as dd/mm/yyyy lúc hh:mm', () => {
    const localDate = new Date(2026, 11, 25, 14, 5);
    expect(formatConsentDateTime(localDate.toISOString())).toBe('25/12/2026 lúc 14:05');
  });
});
