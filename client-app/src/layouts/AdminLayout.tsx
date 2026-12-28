import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { LogOut, Menu, ShieldCheck, Smartphone, Users, X } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/hooks/useAuth';
import { LogoutDialog } from '@/components/LogoutDialog';
import type { MobileNavItem } from '@/layouts/MobileAppShell';

const SIDEBAR_ITEMS: MobileNavItem[] = [
  { to: '/admin/staff', label: 'Nhân sự & CCCD', icon: Users, end: false },
  { to: '/admin/sessions', label: 'Thiết bị đăng nhập', icon: Smartphone, end: false },
];

const BREADCRUMBS: Record<string, string> = {
  '/admin/staff': 'Quản trị / Nhân sự & CCCD',
  '/admin/sessions': 'Quản trị / Thiết bị đăng nhập',
};

export function AdminLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [logoutModalOpen, setLogoutModalOpen] = useState(false);
  const [logoutAction, setLogoutAction] = useState<'device' | 'all' | null>(null);

  useEffect(() => {
    if (!menuOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setMenuOpen(false);
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [menuOpen]);

  const handleLogout = async (allDevices: boolean) => {
    setLogoutAction(allDevices ? 'all' : 'device');
    try {
      await logout(allDevices);
      toast.success(allDevices ? 'Đã đăng xuất khỏi mọi thiết bị' : 'Đã đăng xuất');
      navigate('/login', { replace: true });
    } finally {
      setLogoutAction(null);
      setLogoutModalOpen(false);
    }
  };

  const sidebarContent = (
    <>
      <div className="flex h-16 items-center justify-between gap-2.5 border-b border-slate-200/80 px-4">
        <div className="flex items-center gap-2.5">
          <img src="/logo.svg" alt="HomeSOS 247" className="h-9 w-9 object-contain" />
          <div className="leading-tight">
            <p className="text-sm font-extrabold text-slate-900">HomeSOS 247</p>
            <p className="text-xs font-medium text-slate-500">Cổng quản trị</p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setMenuOpen(false)}
          aria-label="Đóng menu"
          className="flex h-9 w-9 items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 lg:hidden"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      <nav className="flex-1 space-y-1 p-3" aria-label="Điều hướng quản trị">
        <p className="px-3 pt-1 pb-2 text-[11px] font-semibold tracking-wider text-slate-400 uppercase">
          Quản trị hệ thống
        </p>
        {SIDEBAR_ITEMS.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={() => setMenuOpen(false)}
            className={({ isActive }) =>
              `flex items-center gap-2.5 rounded-xl px-3 py-2.5 text-sm font-medium transition-colors ${
                isActive
                  ? 'bg-blue-50 font-semibold text-blue-700'
                  : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
              }`
            }
          >
            <Icon className="h-4 w-4 shrink-0" />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>

      <div className="border-t border-slate-200/80 p-3">
        <div className="flex items-center gap-2.5 rounded-xl bg-slate-50 px-3 py-2.5">
          <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-blue-100 text-xs font-bold text-blue-700">
            {(user?.fullName || 'A').trim().charAt(0).toUpperCase()}
          </span>
          <div className="min-w-0 leading-tight">
            <p className="truncate text-xs font-semibold text-slate-900">
              {user?.fullName || 'Quản trị viên'}
            </p>
            <p className="truncate text-[11px] text-slate-500">{user?.phoneNumber}</p>
          </div>
        </div>
      </div>
    </>
  );

  return (
    <div className="flex min-h-[100dvh] bg-slate-50">
      {/* Sidebar desktop */}
      <aside className="sticky top-0 hidden h-[100dvh] w-60 shrink-0 flex-col border-r border-slate-200/80 bg-white lg:flex">
        {sidebarContent}
      </aside>

      {/* Drawer cho màn hình nhỏ */}
      {menuOpen && (
        <div className="fixed inset-0 z-40 lg:hidden">
          <button
            type="button"
            aria-label="Đóng menu"
            className="absolute inset-0 bg-slate-900/40 backdrop-blur-[2px]"
            onClick={() => setMenuOpen(false)}
          />
          <aside className="absolute inset-y-0 left-0 flex w-64 max-w-[82vw] flex-col bg-white shadow-2xl">
            {sidebarContent}
          </aside>
        </div>
      )}

      {/* Khung nội dung phải */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between gap-3 border-b border-slate-200/80 bg-white/95 px-4 backdrop-blur sm:px-6">
          <div className="flex min-w-0 items-center gap-2.5">
            <button
              type="button"
              onClick={() => setMenuOpen(true)}
              aria-label="Mở menu điều hướng"
              className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border border-slate-200 bg-white text-slate-700 hover:bg-slate-50 lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <div className="flex min-w-0 items-center gap-2">
              <ShieldCheck className="hidden h-4 w-4 shrink-0 text-blue-600 sm:block" />
              <p className="truncate text-sm font-semibold text-slate-900">
                {BREADCRUMBS[pathname] || 'Quản trị hệ thống'}
              </p>
            </div>
          </div>

          <div className="flex shrink-0 items-center gap-2 sm:gap-3">
            <span className="hidden rounded-full bg-blue-50 px-2.5 py-1 text-[11px] font-bold text-blue-700 sm:inline-flex">
              ADMIN
            </span>
            <span className="hidden max-w-[160px] truncate text-sm font-medium text-slate-700 md:inline">
              {user?.fullName || 'Quản trị viên'}
            </span>
            <button
              type="button"
              onClick={() => setLogoutModalOpen(true)}
              aria-label="Đăng xuất"
              className="inline-flex h-9 items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-2.5 text-xs font-semibold text-slate-700 transition-colors hover:bg-slate-50 sm:px-3"
            >
              <LogOut className="h-4 w-4" />
              <span className="hidden sm:inline">Đăng xuất</span>
            </button>
          </div>
        </header>

        <main className="mx-auto w-full max-w-[1400px] flex-1 p-4 sm:p-6 lg:p-8">
          <Outlet />
        </main>
      </div>

      <LogoutDialog
        open={logoutModalOpen}
        intent="choose"
        busyAction={logoutAction}
        onOpenChange={(open) => {
          if (!open && logoutAction === null) setLogoutModalOpen(false);
        }}
        onLogout={(allDevices) => void handleLogout(allDevices)}
      />
    </div>
  );
}
