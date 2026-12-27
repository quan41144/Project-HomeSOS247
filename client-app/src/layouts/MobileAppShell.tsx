import { NavLink, Outlet } from 'react-router-dom';
import type { LucideIcon } from 'lucide-react';

export interface MobileNavItem {
  to: string;
  label: string;
  icon: LucideIcon;
  end?: boolean;
}

export function MobileAppShell({ navItems }: { navItems: MobileNavItem[] }) {
  return (
    <div className="min-h-[100dvh] bg-slate-100 sm:px-4 sm:py-4">
      <div className="relative mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col overflow-x-hidden bg-slate-50 shadow-sm sm:min-h-[calc(100dvh-2rem)] sm:rounded-[28px] sm:border sm:border-slate-200/80 sm:shadow-xl">
        <div className="flex flex-1 flex-col pb-[calc(72px+env(safe-area-inset-bottom))]">
          <Outlet />
        </div>

        <nav
          aria-label="Điều hướng chính"
          className="fixed bottom-0 left-1/2 z-30 flex w-full max-w-[480px] -translate-x-1/2 items-stretch border-t border-slate-200/80 bg-white/95 px-2 pt-1.5 pb-[calc(6px+env(safe-area-inset-bottom))] shadow-[0_-4px_16px_rgba(15,23,42,0.04)] backdrop-blur sm:bottom-4 sm:overflow-hidden sm:rounded-b-[28px]"
        >
          {navItems.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                `flex min-h-12 flex-1 flex-col items-center justify-center gap-1 rounded-xl px-1 text-xs transition-colors ${
                  isActive
                    ? 'font-semibold text-blue-600'
                    : 'font-medium text-slate-500 hover:text-slate-800'
                }`
              }
            >
              {({ isActive }) => (
                <>
                  <span
                    className={`flex h-7 w-12 items-center justify-center rounded-full transition-colors ${
                      isActive ? 'bg-blue-50' : ''
                    }`}
                  >
                    <Icon className="h-[18px] w-[18px]" strokeWidth={isActive ? 2.2 : 1.9} />
                  </span>
                  <span className="leading-none">{label}</span>
                </>
              )}
            </NavLink>
          ))}
        </nav>
      </div>
    </div>
  );
}
