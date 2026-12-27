import { describe, expect, it } from 'vitest';
import {
  formatOldDistrict,
  formatWardSubtitle,
  getOldDistrictName,
} from '../src/lib/addressFormat';

describe('formatOldDistrict', () => {
  it('does not duplicate "(cũ)" when backend label already contains it', () => {
    expect(formatOldDistrict('Quận Hoàn Kiếm (cũ)')).toBe('Quận Hoàn Kiếm (cũ)');
  });

  it('appends "(cũ)" when the label does not contain it yet', () => {
    expect(formatOldDistrict('Quận Hoàn Kiếm')).toBe('Quận Hoàn Kiếm (cũ)');
  });

  it('handles uppercase suffix, whitespace and empty values', () => {
    expect(formatOldDistrict('  Quận Đống Đa (CŨ)  ')).toBe('Quận Đống Đa (CŨ)');
    expect(formatOldDistrict('')).toBe('');
    expect(formatOldDistrict(null)).toBe('');
    expect(formatOldDistrict(undefined)).toBe('');
  });
});

describe('formatWardSubtitle', () => {
  it('combines old district and service zone once', () => {
    expect(
      formatWardSubtitle({
        oldDistrictName: 'Quận Hoàn Kiếm (cũ)',
        serviceZoneName: 'Cụm 1',
      })
    ).toBe('Quận Hoàn Kiếm (cũ) · Cụm 1');
  });

  it('falls back to legacyDistrict', () => {
    expect(getOldDistrictName({ legacyDistrict: 'Quận Hà Đông' })).toBe('Quận Hà Đông');
  });

  it('returns empty string when no subtitle data exists', () => {
    expect(formatWardSubtitle({})).toBe('');
  });
});
