export type AppTarget = 'mobile' | 'admin';

export function resolveAppTarget(rawTarget: unknown, mode?: string): AppTarget {
  if (rawTarget === 'admin' || rawTarget === 'mobile') return rawTarget;
  return mode === 'admin' ? 'admin' : 'mobile';
}

export function normalizeApiBaseUrl(rawUrl?: string | null): string {
  return (rawUrl ?? '').trim().replace(/\/+$/, '');
}

export const APP_TARGET: AppTarget = resolveAppTarget(
  import.meta.env.VITE_APP_TARGET,
  import.meta.env.MODE
);

export const API_BASE_URL: string = normalizeApiBaseUrl(import.meta.env.VITE_API_BASE_URL);
