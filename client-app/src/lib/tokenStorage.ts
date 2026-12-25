import { Preferences } from '@capacitor/preferences';

const ACCESS_KEY = 'homesos_access_token';
const REFRESH_KEY = 'homesos_refresh_token';

export const tokenStorage = {
  async getAccessToken(): Promise<string | null> {
    const { value } = await Preferences.get({ key: ACCESS_KEY });
    return value;
  },
  async getRefreshToken(): Promise<string | null> {
    const { value } = await Preferences.get({ key: REFRESH_KEY });
    return value;
  },
  async setTokens(accessToken: string, refreshToken: string): Promise<void> {
    await Preferences.set({ key: ACCESS_KEY, value: accessToken });
    await Preferences.set({ key: REFRESH_KEY, value: refreshToken });
  },
  async clear(): Promise<void> {
    await Preferences.remove({ key: ACCESS_KEY });
    await Preferences.remove({ key: REFRESH_KEY });
  },
};
