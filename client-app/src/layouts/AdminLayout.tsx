import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { CalendarDays, Home, LogOut, MapPin, ShieldCheck, Smartphone, Users } from 'lucide-react';
import { useAuth } from '@/contexts/AuthContext';

const SIDEBAR_ITEMS = [
  { to: '/admin', label: 'Trang chủ', icon: Home, end: true },
  { to: '/admin/staff', label: 'Quản lý nhân sự', icon: Users, end: false },
  { to: '/admin/kyc', label: 'Duyệt hồ sơ CCCD', icon: ShieldCheck, end: false },
  { to: '/admin/zones', label: 'Quản lý khu vực', icon: MapPin, end: false },
  { to: '/admin/shifts', label: 'Quản lý ca trực', icon: CalendarDays, end: false },
  { to: '/admin/sessions', label: 'Thiết bị đăng nhập', icon: Smartphone, end: false },
];

const BREADCRUMBS: Record<string, string> = {
  '/admin': 'Quản trị / Trang chủ',
  '/admin/staff': 'Quản trị / Nhân sự kỹ thuật viên',
  '/admin/kyc': 'Quản trị / Duyệt hồ sơ CCCD',
  '/admin/zones': 'Quản trị / Quản lý khu vực',
  '/admin/shifts': 'Quản trị / Quản lý ca trực',
  '/admin/sessions': 'Quản trị / Thiết bị đăng nhập',
};

export function AdminLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();

  const handleLogout = async () => {
    await logout(false);
    navigate('/login', { replace: true });
  };

  return (
    <div className="flex min-h-screen bg-slate-50">
      {/* Sidebar trái 220px */}
      <aside className="flex w-[220px] shrink-0 flex-col border-r border-slate-200 bg-white">
        <div className="flex h-16 items-center gap-2.5 border-b border-slate-200 px-4">
          <img src="/logo.svg" alt="HomeSOS 247" className="h-9 w-9 object-contain" />
          <div className="leading-tight">
            <p className="text-sm font-extrabold text-slate-900">HomeSOS 247</p>
            <p className="text-[11px] font-medium text-slate-500">Admin PC</p>
          </div>
        </div>

        <nav className="flex-1 space-y-1 p-3">
          {SIDEBAR_ITEMS.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                `flex items-center gap-2.5 rounded-lg px-3 py-2.5 text-[13px] font-medium transition-colors ${
                  isActive
                    ? 'bg-blue-50 font-semibold text-blue-600'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`
              }
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>
      </aside>

      {/* Khung nội dung phải */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b border-slate-200 bg-white px-6">
          <p className="text-sm font-bold text-slate-900">
            {BREADCRUMBS[pathname] || 'Quản trị hệ thống'}
          </p>

          <div className="flex items-center gap-3">
            <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-[11px] font-bold text-blue-600">
              ADMIN
            </span>
            <span className="text-xs font-semibold text-slate-800">
              {user?.fullName || 'Quản trị viên'}
            </span>
            <button
              type="button"
              onClick={handleLogout}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100"
            >
              <LogOut className="h-3.5 w-3.5" />
              Đăng xuất
            </button>
          </div>
        </header>

        <main className="mx-auto w-full max-w-[1400px] flex-1 p-6">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
