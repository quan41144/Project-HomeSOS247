export type AppTarget = 'mobile' | 'admin';

export const APP_TARGET: AppTarget =
  import.meta.env.VITE_APP_TARGET === 'admin' ? 'admin' : 'mobile';

export const API_BASE_URL: string =
  import.meta.env.VITE_API_BASE_URL ?? '';
