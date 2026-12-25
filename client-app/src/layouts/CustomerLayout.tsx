import { NavLink, Outlet } from 'react-router-dom';
import { Home, MapPin, ShieldCheck, User } from 'lucide-react';

const NAV_ITEMS = [
  { to: '/customer', label: 'Trang chủ', icon: Home, end: true },
  { to: '/customer/addresses', label: 'Địa chỉ', icon: MapPin, end: false },
  { to: '/customer/consents', label: 'Quyền RT', icon: ShieldCheck, end: false },
  { to: '/customer/account', label: 'Tài khoản', icon: User, end: false },
];

export function CustomerLayout() {
  return (
    <div className="min-h-[100dvh] bg-slate-200/70">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col bg-slate-50 shadow-sm">
        <div className="flex flex-1 flex-col pb-20">
          <Outlet />
        </div>

        <nav className="fixed bottom-0 left-1/2 z-30 flex h-[68px] w-full max-w-[480px] -translate-x-1/2 items-center border-t border-slate-200 bg-white pb-[env(safe-area-inset-bottom)]">
          {NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                `flex flex-1 flex-col items-center justify-center gap-1 py-1 text-[11px] transition-colors ${
                  isActive ? 'font-semibold text-blue-600' : 'font-medium text-slate-500'
                }`
              }
            >
              {({ isActive }) => (
                <>
                  <span
                    className={`flex h-7 w-14 items-center justify-center rounded-full ${
                      isActive ? 'bg-blue-50' : ''
                    }`}
                  >
                    <Icon className="h-[18px] w-[18px]" />
                  </span>
                  <span>{label}</span>
                </>
              )}
            </NavLink>
          ))}
        </nav>
      </div>
    </div>
  );
}
