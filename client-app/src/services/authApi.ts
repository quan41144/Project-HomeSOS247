import { axiosClient } from '@/lib/axiosClient';

export type UserRole = 'CUSTOMER' | 'STAFF' | 'ADMIN';

export interface ApiResponse<T> {
  success?: boolean;
  message?: string;
  data: T;
}

export interface UserProfile {
  id: string;
  fullName: string;
  phoneNumber: string;
  email?: string | null;
  role: UserRole;
  mustChangePassword?: boolean;
  emailVerified?: boolean;
}

export interface RegisterResponse {
  email: string;
  requiresEmailVerification: boolean;
}

export interface AuthTokenResponse {
  accessToken: string;
  refreshToken: string;
  sessionId?: string;
  user?: UserProfile;
}

export interface DeviceSession {
  sessionId: string;
  deviceId: string;
  deviceName: string;
  platform: string;
  userAgent?: string | null;
  ipAddress?: string | null;
  active: boolean;
  current: boolean;
  status: string;
  revokedReason?: string | null;
  createdAt: string;
  lastActiveAt: string;
  revokedAt?: string | null;
}

export interface RegisterPayload {
  fullName: string;
  phoneNumber: string;
  email: string;
  password: string;
}

export const authApi = {
  async login(phoneNumber: string, password: string): Promise<AuthTokenResponse> {
    const { data } = await axiosClient.post<ApiResponse<AuthTokenResponse>>('/api/v1/auth/login', {
      phoneNumber,
      password,
    });
    return data.data;
  },

  async register(payload: RegisterPayload): Promise<RegisterResponse> {
    const { data } = await axiosClient.post<ApiResponse<RegisterResponse>>(
      '/api/v1/auth/register',
      payload
    );
    return data.data;
  },

  async verifyEmail(email: string, code: string): Promise<void> {
    await axiosClient.post('/api/v1/auth/verify-email', { email, code });
  },

  async resendVerification(email: string): Promise<void> {
    await axiosClient.post('/api/v1/auth/resend-verification', { email });
  },

  async me(): Promise<UserProfile> {
    const { data } = await axiosClient.get<ApiResponse<UserProfile>>('/api/v1/auth/me');
    return data.data;
  },

  async logout(refreshToken: string | null, allDevices = false): Promise<void> {
    await axiosClient.post('/api/v1/auth/logout', {
      refreshToken,
      logoutAll: allDevices,
    });
  },

  async changePassword(
    currentPassword: string,
    newPassword: string
  ): Promise<AuthTokenResponse | null> {
    const { data } = await axiosClient.post<ApiResponse<AuthTokenResponse | null>>(
      '/api/v1/auth/change-password',
      { currentPassword, newPassword }
    );
    return data.data;
  },

  async listDevices(): Promise<DeviceSession[]> {
    const { data } = await axiosClient.get<ApiResponse<DeviceSession[]>>('/api/v1/auth/devices');
    return data.data || [];
  },

  async logoutDevice(sessionId: string): Promise<void> {
    await axiosClient.post(`/api/v1/auth/devices/${encodeURIComponent(sessionId)}/logout`);
  },
};
