import axios from 'axios';
import type { AxiosError, InternalAxiosRequestConfig } from 'axios';
import { API_BASE_URL } from '@/config/env';
import { deviceHeaders, getDeviceInfo } from './deviceInfo';
import { tokenStorage } from './tokenStorage';

export const axiosClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
});

export const SESSION_REVOKED_EVENT = 'homesos:session-revoked';

export interface SessionRevokedDetail {
  errorCode: string;
  message: string;
}

const SESSION_REVOKED_CODES = new Set([
  'DEVICE_REPLACED',
  'SESSION_REVOKED',
  'SESSION_INVALID',
]);

function extractErrorCode(error: unknown): string | undefined {
  if (!axios.isAxiosError(error)) return undefined;
  const data = error.response?.data as { errorCode?: string } | undefined;
  return data?.errorCode;
}

function extractErrorMessage(error: unknown, fallback: string): string {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as { message?: string } | undefined;
    return data?.message || fallback;
  }
  return fallback;
}

function notifySessionEnded(detail: SessionRevokedDetail) {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(
      new CustomEvent<SessionRevokedDetail>(SESSION_REVOKED_EVENT, { detail })
    );
  }
}

axiosClient.interceptors.request.use(async (config: InternalAxiosRequestConfig) => {
  const token = await tokenStorage.getAccessToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  const device = await getDeviceInfo();
  Object.entries(deviceHeaders(device)).forEach(([key, value]) => {
    config.headers.set(key, value);
  });
  return config;
});

let refreshPromise: Promise<string | null> | null = null;

async function refreshAccessToken(): Promise<string | null> {
  const refreshToken = await tokenStorage.getRefreshToken();
  if (!refreshToken) return null;

  try {
    const device = await getDeviceInfo();
    const { data } = await axios.post(
      `${API_BASE_URL}/api/v1/auth/refresh`,
      { refreshToken },
      { headers: deviceHeaders(device) }
    );
    const tokens = data?.data || data;
    if (tokens?.accessToken && tokens?.refreshToken) {
      await tokenStorage.setTokens(tokens.accessToken, tokens.refreshToken);
      return tokens.accessToken;
    }
    return null;
  } catch (error) {
    await tokenStorage.clear();
    const code = extractErrorCode(error);
    notifySessionEnded({
      errorCode: code || 'SESSION_EXPIRED',
      message:
        code === 'DEVICE_REPLACED' || code === 'SESSION_REVOKED' || code === 'SESSION_INVALID'
          ? extractErrorMessage(error, 'Phiên đăng nhập đã bị kết thúc')
          : 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
    });
    return null;
  }
}

axiosClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const originalRequest = error.config as
      | (InternalAxiosRequestConfig & { _retry?: boolean })
      | undefined;

    const status = error.response?.status;
    const errorCode = extractErrorCode(error);

    // Thiết bị bị thay thế / phiên bị thu hồi / không hợp lệ: đăng xuất ngay, không thử refresh
    if (status === 401 && errorCode && SESSION_REVOKED_CODES.has(errorCode)) {
      await tokenStorage.clear();
      notifySessionEnded({
        errorCode,
        message: extractErrorMessage(
          error,
          errorCode === 'DEVICE_REPLACED'
            ? 'Tài khoản đã được đăng nhập trên thiết bị khác. Thiết bị này đã bị đăng xuất.'
            : 'Phiên đăng nhập đã bị thu hồi. Vui lòng đăng nhập lại.'
        ),
      });
      return Promise.reject(error);
    }

    if (
      status === 401 &&
      originalRequest &&
      !originalRequest._retry &&
      !originalRequest.url?.includes('/auth/login') &&
      !originalRequest.url?.includes('/auth/refresh')
    ) {
      originalRequest._retry = true;
      if (!refreshPromise) {
        refreshPromise = refreshAccessToken().finally(() => {
          refreshPromise = null;
        });
      }
      const newToken = await refreshPromise;
      if (newToken) {
        originalRequest.headers.Authorization = `Bearer ${newToken}`;
        return axiosClient(originalRequest);
      }
    }
    return Promise.reject(error);
  }
);
