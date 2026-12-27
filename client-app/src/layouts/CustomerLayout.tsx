import { Home, MapPin, ShieldCheck, User } from 'lucide-react';
import { MobileAppShell } from './MobileAppShell';
import type { MobileNavItem } from './MobileAppShell';

const NAV_ITEMS: MobileNavItem[] = [
  { to: '/customer', label: 'Trang chủ', icon: Home, end: true },
  { to: '/customer/addresses', label: 'Địa chỉ', icon: MapPin, end: false },
  { to: '/customer/consents', label: 'Quyền RT', icon: ShieldCheck, end: false },
  { to: '/customer/account', label: 'Tài khoản', icon: User, end: false },
];

export function CustomerLayout() {
  return <MobileAppShell navItems={NAV_ITEMS} />;
}
