import { useCallback, useEffect, useState } from 'react';
import axios from 'axios';
import { Loader2, LogOut, RefreshCw, Smartphone } from 'lucide-react';
import { toast } from 'sonner';
import { authApi } from '@/services/authApi';
import type { DeviceSession } from '@/services/authApi';
import { Button } from '@/components/ui/button';

const STATUS_LABELS: Record<string, string> = {
  ACTIVE: 'Đang hoạt động',
  LOGGED_OUT: 'Đã đăng xuất',
  REPLACED: 'Bị thay thế bởi thiết bị khác',
  REVOKED: 'Đã bị thu hồi',
};

const REASON_LABELS: Record<string, string> = {
  USER_LOGOUT: 'Tự đăng xuất',
  USER_LOGOUT_DEVICE: 'Đăng xuất từ xa',
  USER_LOGOUT_ALL: 'Đăng xuất mọi thiết bị',
  RELOGIN_SAME_DEVICE: 'Đăng nhập lại trên cùng thiết bị',
  REPLACED_BY_NEW_DEVICE: 'Đăng nhập trên thiết bị mới',
  PASSWORD_CHANGED: 'Đổi mật khẩu',
  TOKEN_REUSE_DETECTED: 'Phát hiện dùng lại mã làm mới',
  ADMIN_LOCKED: 'Quản trị viên khóa tài khoản',
  PRIVACY_DELETED: 'Tài khoản đã xóa dữ liệu',
};

const PLATFORM_LABELS: Record<string, string> = {
  ANDROID: 'Android',
  IOS: 'iOS',
  WEB_ADMIN: 'Web Admin',
  WEB_MOBILE: 'Web Mobile',
  DESKTOP: 'Desktop',
  UNKNOWN: 'Không xác định',
};

function formatDateTime(value?: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

function extractError(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as { message?: string } | undefined;
    return data?.message || fallback;
  }
  return fallback;
}

function statusText(session: DeviceSession): string {
  if (session.active) return STATUS_LABELS.ACTIVE;
  const base = STATUS_LABELS[session.status] || session.status;
  const reason = session.revokedReason ? REASON_LABELS[session.revokedReason] : undefined;
  return reason ? `${base} · ${reason}` : base;
}

export function DeviceSessionsPanel({ className = '' }: { className?: string }) {
  const [sessions, setSessions] = useState<DeviceSession[]>([]);
  const [loading, setLoading] = useState(true);
  const [revokingId, setRevokingId] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const list = await authApi.listDevices();
      setSessions(list);
    } catch (err) {
      toast.error(extractError(err, 'Không tải được danh sách thiết bị đăng nhập'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const handleRevoke = async (session: DeviceSession) => {
    setRevokingId(session.sessionId);
    try {
      await authApi.logoutDevice(session.sessionId);
      toast.success(`Đã đăng xuất khỏi ${session.deviceName}`);
      await load();
    } catch (err) {
      toast.error(extractError(err, 'Không thể đăng xuất khỏi thiết bị này'));
    } finally {
      setRevokingId(null);
    }
  };

  const activeSessions = sessions.filter((s) => s.active);
  const historySessions = sessions.filter((s) => !s.active);

  return (
    <section
      className={`rounded-2xl border border-slate-200 bg-white p-4 ${className}`}
      aria-label="Thiết bị đăng nhập"
    >
      <div className="flex items-start justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-sm font-bold text-slate-900">
            <Smartphone className="h-4 w-4 text-blue-600" />
            Thiết bị đăng nhập
          </h2>
          <p className="mt-1 text-[11px] leading-relaxed text-slate-500">
            Tài khoản chỉ được phép hoạt động trên 1 thiết bị tại một thời điểm. Khi đăng nhập trên
            thiết bị khác, thiết bị cũ sẽ tự động bị đăng xuất ngay lập tức.
          </p>
        </div>
        <button
          type="button"
          onClick={() => void load()}
          disabled={loading}
          title="Làm mới danh sách thiết bị"
          className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg border border-slate-200 text-slate-500 hover:bg-slate-50 disabled:opacity-50"
        >
          <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
        </button>
      </div>

      {loading && sessions.length === 0 ? (
        <div className="mt-4 flex items-center justify-center py-6 text-xs text-slate-500">
          <Loader2 className="mr-2 h-4 w-4 animate-spin" />
          Đang tải danh sách thiết bị...
        </div>
      ) : (
        <div className="mt-3 space-y-3">
          {activeSessions.length === 0 && historySessions.length === 0 && (
            <p className="rounded-xl border border-dashed border-slate-200 px-3 py-5 text-center text-xs text-slate-500">
              Chưa có thông tin thiết bị đăng nhập.
            </p>
          )}

          {activeSessions.map((session) => (
            <div
              key={session.sessionId}
              className="rounded-xl border border-green-200 bg-green-50/60 p-3"
            >
              <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <p className="truncate text-[13px] font-bold text-slate-900">
                      {session.deviceName}
                    </p>
                    {session.current && (
                      <span className="rounded-full bg-blue-600 px-2 py-0.5 text-[10px] font-bold text-white">
                        Thiết bị này
                      </span>
                    )}
                    <span className="rounded-full bg-green-100 px-2 py-0.5 text-[10px] font-bold text-green-700">
                      Đang hoạt động
                    </span>
                  </div>
                  <p className="mt-1 text-[11px] text-slate-600">
                    {PLATFORM_LABELS[session.platform] || session.platform}
                    {session.ipAddress ? ` · IP ${session.ipAddress}` : ''}
                  </p>
                  <p className="mt-0.5 text-[11px] text-slate-500">
                    Hoạt động lần cuối: {formatDateTime(session.lastActiveAt)}
                  </p>
                </div>

                {session.active && !session.current && (
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    disabled={revokingId === session.sessionId}
                    onClick={() => void handleRevoke(session)}
                    className="h-8 shrink-0 border-red-200 text-[11px] font-semibold text-red-600 hover:bg-red-50"
                  >
                    {revokingId === session.sessionId ? (
                      <Loader2 className="h-3.5 w-3.5 animate-spin" />
                    ) : (
                      <LogOut className="mr-1 h-3.5 w-3.5" />
                    )}
                    Đăng xuất
                  </Button>
                )}
              </div>
            </div>
          ))}

          {historySessions.length > 0 && (
            <div className="space-y-2">
              <p className="text-[11px] font-bold uppercase tracking-wide text-slate-400">
                Thiết bị / phiên trước đây ({historySessions.length})
              </p>
              <div className="divide-y divide-slate-100 overflow-hidden rounded-xl border border-slate-200">
                {historySessions.map((session) => (
                  <div key={session.sessionId} className="flex items-start justify-between gap-3 px-3 py-2.5">
                    <div className="min-w-0">
                      <p className="truncate text-xs font-semibold text-slate-800">
                        {session.deviceName}
                      </p>
                      <p className="mt-0.5 text-[11px] text-slate-500">
                        {PLATFORM_LABELS[session.platform] || session.platform}
                        {session.ipAddress ? ` · IP ${session.ipAddress}` : ''} · Đăng nhập:{' '}
                        {formatDateTime(session.createdAt)}
                      </p>
                      <p className="mt-0.5 text-[11px] text-slate-500">
                        {statusText(session)}
                        {session.revokedAt ? ` · ${formatDateTime(session.revokedAt)}` : ''}
                      </p>
                    </div>
                    {session.active && !session.current && (
                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        disabled={revokingId === session.sessionId}
                        onClick={() => void handleRevoke(session)}
                        className="h-8 shrink-0 border-red-200 text-[11px] font-semibold text-red-600 hover:bg-red-50"
                      >
                        Đăng xuất
                      </Button>
                    )}
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
