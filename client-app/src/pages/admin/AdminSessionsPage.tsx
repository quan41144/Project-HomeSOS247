import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { LogOut } from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '@/hooks/useAuth';
import { DeviceSessionsPanel } from '@/components/DeviceSessionsPanel';
import { LogoutDialog } from '@/components/LogoutDialog';

export function AdminSessionsPage() {
  const { logout } = useAuth();
  const navigate = useNavigate();
  const [logoutAllOpen, setLogoutAllOpen] = useState(false);
  const [logoutAction, setLogoutAction] = useState<'device' | 'all' | null>(null);

  const handleLogoutAll = async (allDevices: boolean) => {
    setLogoutAction(allDevices ? 'all' : 'device');
    try {
      await logout(allDevices);
      toast.success(allDevices ? 'Đã đăng xuất khỏi mọi thiết bị' : 'Đã đăng xuất');
      navigate('/login', { replace: true });
    } finally {
      setLogoutAction(null);
      setLogoutAllOpen(false);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-slate-900">Thiết bị đăng nhập</h2>
          <p className="mt-1 max-w-2xl text-sm leading-relaxed text-slate-500">
            Theo dõi các thiết bị đã đăng nhập vào tài khoản quản trị và đăng xuất khỏi thiết bị không
            còn sử dụng. Mỗi tài khoản chỉ có 1 phiên hoạt động tại một thời điểm.
          </p>
        </div>
        <button
          type="button"
          onClick={() => setLogoutAllOpen(true)}
          className="inline-flex h-9 shrink-0 items-center gap-1.5 rounded-xl border border-red-200 bg-white px-3 text-xs font-semibold text-red-600 transition-colors hover:bg-red-50"
        >
          <LogOut className="h-3.5 w-3.5" />
          Đăng xuất khỏi mọi thiết bị
        </button>
      </div>
      <DeviceSessionsPanel className="max-w-3xl" />

      <LogoutDialog
        open={logoutAllOpen}
        intent="all"
        busyAction={logoutAction}
        onOpenChange={(open) => {
          if (!open && logoutAction === null) setLogoutAllOpen(false);
        }}
        onLogout={(allDevices) => void handleLogoutAll(allDevices)}
      />
    </div>
  );
}
