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
}

export interface AuthTokenResponse {
  accessToken: string;
  refreshToken: string;
  user?: UserProfile;
}

export interface RegisterPayload {
  fullName: string;
  phoneNumber: string;
  email?: string;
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

  async register(payload: RegisterPayload): Promise<AuthTokenResponse> {
    const { data } = await axiosClient.post<ApiResponse<AuthTokenResponse>>(
      '/api/v1/auth/register',
      payload
    );
    return data.data;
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
};
