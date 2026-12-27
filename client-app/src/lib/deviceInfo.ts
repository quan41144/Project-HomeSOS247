import { Preferences } from '@capacitor/preferences';
import { Capacitor } from '@capacitor/core';
import { APP_TARGET } from '@/config/env';

const DEVICE_ID_KEY = 'homesos_device_id';
const DEVICE_NAME_KEY = 'homesos_device_name';

export interface DeviceInfo {
  deviceId: string;
  deviceName: string;
  platform: string;
}

export function resolvePlatform(): string {
  const nativePlatform = Capacitor.getPlatform();
  if (nativePlatform === 'android') return 'ANDROID';
  if (nativePlatform === 'ios') return 'IOS';
  return APP_TARGET === 'admin' ? 'WEB_ADMIN' : 'WEB_MOBILE';
}

function defaultDeviceName(platform: string): string {
  if (platform === 'ANDROID') return 'Ứng dụng Android';
  if (platform === 'IOS') return 'Ứng dụng iOS';
  if (platform === 'WEB_ADMIN') return 'Trình duyệt Web Admin';
  return 'Trình duyệt Web Mobile';
}

function generateDeviceId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `dev-${crypto.randomUUID()}`;
  }
  const randomPart = `${Math.random().toString(36).slice(2)}${Date.now().toString(36)}`;
  return `dev-${randomPart}`;
}

let cachedDevice: Promise<DeviceInfo> | null = null;

/**
 * ID thiết bị ổn định (lưu bền qua Preferences) để backend nhận diện cùng thiết bị
 * khi đăng nhập lại, đồng thời phân biệt khi chuyển sang thiết bị khác.
 */
export function getDeviceInfo(): Promise<DeviceInfo> {
  if (!cachedDevice) {
    cachedDevice = (async () => {
      const { value: existingId } = await Preferences.get({ key: DEVICE_ID_KEY });
      let deviceId = existingId?.trim();
      if (!deviceId) {
        deviceId = generateDeviceId();
        await Preferences.set({ key: DEVICE_ID_KEY, value: deviceId });
      }

      const platform = resolvePlatform();
      const { value: savedName } = await Preferences.get({ key: DEVICE_NAME_KEY });
      let deviceName = savedName?.trim();
      if (!deviceName) {
        deviceName = defaultDeviceName(platform);
        await Preferences.set({ key: DEVICE_NAME_KEY, value: deviceName });
      }
      return { deviceId, deviceName, platform };
    })().catch(() => {
      cachedDevice = null;
      const platform = resolvePlatform();
      return {
        deviceId: 'dev-fallback',
        deviceName: defaultDeviceName(platform),
        platform,
      };
    });
  }
  return cachedDevice;
}

export function deviceHeaders(info: DeviceInfo): Record<string, string> {
  return {
    'X-Device-Id': info.deviceId,
    'X-Device-Name': info.deviceName,
    'X-Device-Platform': info.platform,
  };
}
