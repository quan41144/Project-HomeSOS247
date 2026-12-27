import { useCallback, useEffect, useState } from 'react';
import axios from 'axios';
import {
  ChevronDown,
  ChevronUp,
  History,
  Loader2,
  LogOut,
  RefreshCw,
  Smartphone,
} from 'lucide-react';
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
  const [showHistory, setShowHistory] = useState(false);

  const load = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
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
    let cancelled = false;
    authApi
      .listDevices()
      .then((list) => {
        if (!cancelled) setSessions(list);
      })
      .catch((err) => {
        if (!cancelled) {
          toast.error(extractError(err, 'Không tải được danh sách thiết bị đăng nhập'));
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const handleRevoke = async (session: DeviceSession) => {
    setRevokingId(session.sessionId);
    try {
      await authApi.logoutDevice(session.sessionId);
      toast.success(`Đã đăng xuất khỏi ${session.deviceName}`);
      await load(true);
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
      className={`rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] ${className}`}
      aria-label="Thiết bị đăng nhập"
    >
      <div className="flex items-start justify-between gap-3">
        <div className="flex min-w-0 items-start gap-2.5">
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-blue-50 text-blue-600">
            <Smartphone className="h-4 w-4" />
          </span>
          <div className="min-w-0">
            <h2 className="text-sm font-semibold text-slate-900">Thiết bị đăng nhập</h2>
            <p className="mt-1 text-xs leading-relaxed text-slate-500">
              Mỗi tài khoản chỉ hoạt động trên 1 thiết bị. Đăng nhập ở thiết bị mới sẽ tự động đăng
              xuất thiết bị cũ.
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => void load()}
          disabled={loading}
          aria-label="Làm mới danh sách thiết bị"
          title="Làm mới danh sách thiết bị"
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl border border-slate-200 text-slate-500 transition-colors hover:bg-slate-50 disabled:opacity-50"
        >
          <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
        </button>
      </div>

      {loading && sessions.length === 0 ? (
        <div className="mt-4 flex items-center justify-center py-6 text-xs text-slate-500">
          <Loader2 className="mr-2 h-4 w-4 animate-spin" />
          Đang tải danh sách thiết bị...
        </div>
      ) : (
        <div className="mt-3 space-y-2.5">
          {activeSessions.length === 0 && historySessions.length === 0 && (
            <p className="rounded-xl border border-dashed border-slate-200 px-3 py-5 text-center text-xs text-slate-500">
              Chưa có thông tin thiết bị đăng nhập.
            </p>
          )}

          {activeSessions.map((session) => (
            <div
              key={session.sessionId}
              className={`rounded-xl border p-3.5 ${
                session.current
                  ? 'border-blue-200 bg-blue-50/50'
                  : 'border-slate-200 bg-slate-50/60'
              }`}
            >
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <p className="truncate text-sm font-semibold text-slate-900">
                      {session.deviceName}
                    </p>
                    {session.current && (
                      <span className="rounded-full bg-blue-600 px-2 py-0.5 text-[11px] font-semibold text-white">
                        Thiết bị này
                      </span>
                    )}
                  </div>
                  <p className="mt-1 text-xs text-slate-600">
                    {PLATFORM_LABELS[session.platform] || session.platform}
                    {session.ipAddress ? ` · IP ${session.ipAddress}` : ''}
                  </p>
                  <p className="mt-0.5 text-xs text-slate-500">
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
                    className="h-9 shrink-0 rounded-lg border-red-200 bg-white text-xs font-semibold text-red-600 hover:bg-red-50"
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
            <div className="pt-1">
              <button
                type="button"
                onClick={() => setShowHistory((v) => !v)}
                aria-expanded={showHistory}
                className="flex w-full items-center justify-between rounded-xl px-1 py-2 text-xs font-semibold text-slate-500 transition-colors hover:text-slate-700"
              >
                <span className="flex items-center gap-1.5">
                  <History className="h-3.5 w-3.5" />
                  Lịch sử phiên trước đây ({historySessions.length})
                </span>
                {showHistory ? (
                  <ChevronUp className="h-4 w-4" />
                ) : (
                  <ChevronDown className="h-4 w-4" />
                )}
              </button>

              {showHistory && (
                <div className="mt-1 divide-y divide-slate-100 overflow-hidden rounded-xl border border-slate-200">
                  {historySessions.map((session) => (
                    <div
                      key={session.sessionId}
                      className="flex items-start justify-between gap-3 px-3 py-2.5"
                    >
                      <div className="min-w-0">
                        <p className="truncate text-xs font-semibold text-slate-800">
                          {session.deviceName}
                        </p>
                        <p className="mt-0.5 text-xs text-slate-500">
                          {PLATFORM_LABELS[session.platform] || session.platform}
                          {session.ipAddress ? ` · IP ${session.ipAddress}` : ''} · Đăng nhập:{' '}
                          {formatDateTime(session.createdAt)}
                        </p>
                        <p className="mt-0.5 text-xs text-slate-500">
                          {statusText(session)}
                          {session.revokedAt ? ` · ${formatDateTime(session.revokedAt)}` : ''}
                        </p>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>
      )}
    </section>
  );
}
