import { createContext, useContext, useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import { APP_TARGET } from '@/config/env';
import { tokenStorage } from '@/lib/tokenStorage';
import { authApi } from '@/services/authApi';
import type { RegisterPayload, UserProfile } from '@/services/authApi';

interface AuthContextValue {
  user: UserProfile | null;
  isLoading: boolean;
  login: (phoneNumber: string, password: string) => Promise<UserProfile>;
  register: (payload: RegisterPayload) => Promise<UserProfile>;
  logout: (allDevices?: boolean) => Promise<void>;
  refreshMe: () => Promise<UserProfile | null>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function validateRoleForTarget(profile: UserProfile) {
  if (APP_TARGET === 'admin' && profile.role !== 'ADMIN') {
    throw new Error('Tài khoản này không có quyền truy cập Cổng Quản Trị');
  }
  if (APP_TARGET === 'mobile' && profile.role === 'ADMIN') {
    throw new Error('Quản trị viên vui lòng đăng nhập trên Web Admin PC');
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  const refreshMe = async (): Promise<UserProfile | null> => {
    const token = await tokenStorage.getAccessToken();
    if (!token) {
      setUser(null);
      return null;
    }
    try {
      const profile = await authApi.me();
      validateRoleForTarget(profile);
      setUser(profile);
      return profile;
    } catch {
      await tokenStorage.clear();
      setUser(null);
      return null;
    }
  };

  useEffect(() => {
    refreshMe().finally(() => setIsLoading(false));
  }, []);

  const login = async (phoneNumber: string, password: string): Promise<UserProfile> => {
    const tokens = await authApi.login(phoneNumber, password);
    await tokenStorage.setTokens(tokens.accessToken, tokens.refreshToken);
    const profile = tokens.user || (await authApi.me());
    try {
      validateRoleForTarget(profile);
    } catch (err) {
      await tokenStorage.clear();
      setUser(null);
      throw err;
    }
    setUser(profile);
    return profile;
  };

  const register = async (payload: RegisterPayload): Promise<UserProfile> => {
    const tokens = await authApi.register(payload);
    await tokenStorage.setTokens(tokens.accessToken, tokens.refreshToken);
    const profile = tokens.user || (await authApi.me());
    setUser(profile);
    return profile;
  };

  const logout = async (allDevices = false) => {
    try {
      const refreshToken = await tokenStorage.getRefreshToken();
      await authApi.logout(refreshToken, allDevices);
    } catch {
      // Bỏ qua lỗi mạng khi đăng xuất
    } finally {
      await tokenStorage.clear();
      setUser(null);
    }
  };

  return (
    <AuthContext.Provider value={{ user, isLoading, login, register, logout, refreshMe }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth phải được dùng bên trong AuthProvider');
  return ctx;
}
