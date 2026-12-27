import { describe, expect, it } from 'vitest';
import { normalizeApiBaseUrl, resolveAppTarget } from '../src/config/env';
import { getHomePathByRole } from '../src/lib/routes';

describe('resolveAppTarget', () => {
  it('uses explicit VITE_APP_TARGET first', () => {
    expect(resolveAppTarget('admin', 'mobile')).toBe('admin');
    expect(resolveAppTarget('mobile', 'admin')).toBe('mobile');
  });

  it('falls back to Vite mode when target is missing', () => {
    expect(resolveAppTarget(undefined, 'admin')).toBe('admin');
    expect(resolveAppTarget('', 'admin')).toBe('admin');
    expect(resolveAppTarget(undefined, 'mobile')).toBe('mobile');
    expect(resolveAppTarget(undefined, 'production')).toBe('mobile');
  });
});

describe('normalizeApiBaseUrl', () => {
  it('trims whitespace and removes trailing slashes', () => {
    expect(normalizeApiBaseUrl(' https://staging.homesos247.vn/ ')).toBe(
      'https://staging.homesos247.vn'
    );
    expect(normalizeApiBaseUrl('https://staging.homesos247.vn///')).toBe(
      'https://staging.homesos247.vn'
    );
  });

  it('keeps empty values empty for same-origin requests', () => {
    expect(normalizeApiBaseUrl('')).toBe('');
    expect(normalizeApiBaseUrl(undefined)).toBe('');
    expect(normalizeApiBaseUrl(null)).toBe('');
  });
});

describe('getHomePathByRole', () => {
  it('routes each role to its own portal', () => {
    expect(getHomePathByRole('ADMIN')).toBe('/admin');
    expect(getHomePathByRole('STAFF')).toBe('/staff');
    expect(getHomePathByRole('CUSTOMER')).toBe('/customer');
  });
});
