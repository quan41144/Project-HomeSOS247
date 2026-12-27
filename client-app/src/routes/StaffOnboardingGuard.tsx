import { useEffect, useState } from 'react';
import { Navigate, Outlet } from 'react-router-dom';
import { Loader2, RefreshCw } from 'lucide-react';
import { staffApi } from '@/services/staffApi';

/**
 * Chặn STAFF vào khu vực ca trực khi chưa tự hoàn thiện hồ sơ cá nhân + CCCD.
 * (Hồ sơ do admin tạo chỉ có SĐT + mật khẩu tạm)
 *
 * Bảo mật: nếu API kiểm tra hồ sơ lỗi thì FAIL-CLOSED (không mở khu vực ca trực),
 * tránh trường hợp lỗi mạng/500 vô tình cho thợ chưa hoàn thiện hồ sơ đi tiếp.
 */
export function StaffOnboardingGuard() {
  const [loading, setLoading] = useState(true);
  const [completed, setCompleted] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    staffApi
      .getMyProfile()
      .then((p) => {
        if (!cancelled) setCompleted(Boolean(p.profileCompleted));
      })
      .catch(() => {
        if (!cancelled) {
          setCompleted(false);
          setError('Không kiểm tra được hồ sơ kỹ thuật viên.');
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  if (loading) {
    return (
      <div className="flex min-h-[100dvh] items-center justify-center text-sm text-slate-500">
        <Loader2 className="mr-2 h-4 w-4 animate-spin" />
        Đang kiểm tra hồ sơ...
      </div>
    );
  }

  if (error) {
    return (
      <div className="flex min-h-[100dvh] flex-col items-center justify-center gap-3 px-4 text-center text-sm text-slate-600">
        <p className="font-medium text-slate-800">{error}</p>
        <p className="text-xs text-slate-500">
          Vì an toàn, hệ thống chưa mở khu vực ca trực cho đến khi kiểm tra được hồ sơ.
        </p>
        <button
          type="button"
          onClick={() => setReloadKey((k) => k + 1)}
          className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3 py-2 text-xs font-semibold text-white hover:bg-blue-700"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          Thử lại
        </button>
      </div>
    );
  }

  if (!completed) {
    return <Navigate to="/staff/profile-setup" replace />;
  }

  return <Outlet />;
}
