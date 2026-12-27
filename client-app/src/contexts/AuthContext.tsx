import { createContext, useContext, useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import { toast } from 'sonner';
import { APP_TARGET } from '@/config/env';
import {
  SESSION_REVOKED_EVENT,
  type SessionRevokedDetail,
} from '@/lib/axiosClient';
import { tokenStorage } from '@/lib/tokenStorage';
import { authApi } from '@/services/authApi';
import type { RegisterPayload, RegisterResponse, UserProfile } from '@/services/authApi';

interface AuthContextValue {
  user: UserProfile | null;
  isLoading: boolean;
  login: (phoneNumber: string, password: string) => Promise<UserProfile>;
  register: (payload: RegisterPayload) => Promise<RegisterResponse>;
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

  const isAuthenticated = user !== null;
  useEffect(() => {
    if (!isAuthenticated) return;
    // Kiểm tra phiên định kỳ + khi quay lại tab để phát hiện ngay khi bị đăng nhập từ thiết bị khác
    const checkSession = () => {
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return;
      authApi.me().catch(() => {
        // Interceptor axios đã xử lý 401 (refresh hoặc tự đăng xuất khi bị thay thế)
      });
    };
    const timer = window.setInterval(checkSession, 30000);
    const handleVisibility = () => {
      if (document.visibilityState === 'visible') checkSession();
    };
    document.addEventListener('visibilitychange', handleVisibility);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', handleVisibility);
    };
  }, [isAuthenticated]);

  useEffect(() => {
    let lastNotifiedAt = 0;
    const handleSessionRevoked = (event: Event) => {
      const detail = (event as CustomEvent<SessionRevokedDetail>).detail;
      setUser(null);
      const now = Date.now();
      if (now - lastNotifiedAt > 1500) {
        lastNotifiedAt = now;
        toast.error(
          detail?.message ||
            'Phiên đăng nhập đã bị kết thúc. Vui lòng đăng nhập lại.'
        );
      }
    };
    window.addEventListener(SESSION_REVOKED_EVENT, handleSessionRevoked);
    return () => window.removeEventListener(SESSION_REVOKED_EVENT, handleSessionRevoked);
  }, []);

  const login = async (phoneNumber: string, password: string): Promise<UserProfile> => {
    const tokens = await authApi.login(phoneNumber, password);
    await tokenStorage.setTokens(tokens.accessToken, tokens.refreshToken);
    const profile = tokens.user || (await authApi.me());
    try {
      validateRoleForTarget(profile);
    } catch (err) {
      // Đăng xuất phiên vừa mở trên sai cổng ứng dụng để không chiếm suất thiết bị hiện tại
      await authApi.logout(tokens.refreshToken, false).catch(() => {});
      await tokenStorage.clear();
      setUser(null);
      throw err;
    }
    setUser(profile);
    return profile;
  };

  const register = async (payload: RegisterPayload): Promise<RegisterResponse> => {
    // Đăng ký xong tài khoản ở trạng thái chờ xác minh email; chưa mở phiên đăng nhập
    return authApi.register(payload);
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
