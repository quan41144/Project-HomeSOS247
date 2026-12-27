import { useEffect, useState } from 'react';
import { Loader2, RefreshCw, ShieldAlert } from 'lucide-react';
import { staffApi } from '@/services/staffApi';
import { Navigate, Outlet } from 'react-router-dom';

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

  const handleRetry = () => {
    setLoading(true);
    setError(null);
    setReloadKey((k) => k + 1);
  };

  if (loading) {
    return (
      <div className="flex min-h-[100dvh] items-center justify-center bg-slate-50 px-4 text-sm text-slate-500">
        <Loader2 className="mr-2 h-4 w-4 animate-spin" />
        Đang kiểm tra hồ sơ...
      </div>
    );
  }

  if (error) {
    return (
      <div className="flex min-h-[100dvh] items-center justify-center bg-slate-50 px-4">
        <div className="w-full max-w-[380px] rounded-2xl border border-slate-200/80 bg-white p-6 text-center shadow-sm">
          <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-red-50 text-red-600">
            <ShieldAlert className="h-5 w-5" />
          </span>
          <p className="mt-3 text-sm font-semibold text-slate-900">{error}</p>
          <p className="mt-1.5 text-xs leading-relaxed text-slate-500">
            Vì an toàn, hệ thống chưa mở khu vực ca trực cho đến khi kiểm tra được hồ sơ.
          </p>
          <button
            type="button"
            onClick={handleRetry}
            className="mt-5 inline-flex h-10 items-center gap-2 rounded-xl bg-blue-600 px-4 text-xs font-semibold text-white hover:bg-blue-700"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Thử lại
          </button>
        </div>
      </div>
    );
  }

  if (!completed) {
    return <Navigate to="/staff/profile-setup" replace />;
  }

  return <Outlet />;
}
