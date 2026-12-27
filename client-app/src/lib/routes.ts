import type { UserRole } from '@/services/authApi';

export function getHomePathByRole(role: UserRole): string {
  if (role === 'ADMIN') return '/admin';
  if (role === 'STAFF') return '/staff';
  return '/customer';
}

export function getAccountPathByRole(role?: UserRole): string {
  return role === 'STAFF' ? '/staff/account' : '/customer/account';
}

export function getConsentsPathByRole(role?: UserRole): string {
  return role === 'STAFF' ? '/staff/consents' : '/customer/consents';
}
