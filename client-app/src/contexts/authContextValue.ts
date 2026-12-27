import { createContext } from 'react';
import type { RegisterPayload, RegisterResponse, UserProfile } from '@/services/authApi';

export interface AuthContextValue {
  user: UserProfile | null;
  isLoading: boolean;
  login: (phoneNumber: string, password: string) => Promise<UserProfile>;
  register: (payload: RegisterPayload) => Promise<RegisterResponse>;
  logout: (allDevices?: boolean) => Promise<void>;
  refreshMe: () => Promise<UserProfile | null>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);
