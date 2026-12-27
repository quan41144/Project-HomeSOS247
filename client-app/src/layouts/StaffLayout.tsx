import { CalendarDays, Camera, ShieldCheck, User } from 'lucide-react';
import { MobileAppShell } from './MobileAppShell';
import type { MobileNavItem } from './MobileAppShell';

const NAV_ITEMS: MobileNavItem[] = [
  { to: '/staff', label: 'Lịch ca', icon: CalendarDays, end: true },
  { to: '/staff/checkin', label: 'Check-in', icon: Camera, end: false },
  { to: '/staff/consents', label: 'Quyền RT', icon: ShieldCheck, end: false },
  { to: '/staff/account', label: 'Tài khoản', icon: User, end: false },
];

export function StaffLayout() {
  return <MobileAppShell navItems={NAV_ITEMS} />;
}
