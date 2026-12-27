import { useEffect, useRef, useState } from 'react';
import type { ChangeEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  BadgeCheck,
  Camera,
  ChevronRight,
  History,
  KeyRound,
  Loader2,
  ShieldCheck,
} from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { useAuth } from '@/hooks/useAuth';
import { getConsentsPathByRole } from '@/lib/routes';
import { DeviceSessionsPanel } from '@/components/DeviceSessionsPanel';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { axiosClient } from '@/lib/axiosClient';
import {
  compressImage,
  formatFileSize,
  revokePreviewUrl,
} from '@/lib/imageCompressor';
import type { CompressedImageResult } from '@/lib/imageCompressor';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';

export function AccountPage() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const fileInputRef = useRef<HTMLInputElement>(null);

  const [compressed, setCompressed] = useState<CompressedImageResult | null>(null);
  const [compressing, setCompressing] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [logoutModalOpen, setLogoutModalOpen] = useState(false);
  const [logoutAction, setLogoutAction] = useState<'device' | 'all' | null>(null);

  const isStaff = user?.role === 'STAFF';
  const consentsPath = getConsentsPathByRole(user?.role);
  const historyPath = `${consentsPath}/history`;

  // Thu hồi blob URL khi đổi ảnh hoặc rời trang để tránh rò bộ nhớ trên Android WebView.
  useEffect(() => {
    const previewUrl = compressed?.previewUrl;
    return () => {
      revokePreviewUrl(previewUrl);
    };
  }, [compressed?.previewUrl]);

  const handlePickImage = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      toast.error('Vui lòng chọn tệp hình ảnh (JPG/PNG)');
      e.target.value = '';
      return;
    }

    setCompressing(true);
    try {
      const res = await compressImage(file);
      setCompressed(res);
      toast.success(
        `Đã nén ảnh còn ${res.width}×${res.height} px (${formatFileSize(res.compressedSizeBytes)})`
      );
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Lỗi nén ảnh');
    } finally {
      setCompressing(false);
      e.target.value = '';
    }
  };

  const handleUploadAvatar = async () => {
    if (!compressed) return;
    setUploading(true);
    try {
      const formData = new FormData();
      formData.append('file', compressed.file);
      await axiosClient.post('/api/v1/staff/me/avatar', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      toast.success('Đã cập nhật ảnh đại diện!');
    } catch (err) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || 'Tải ảnh thất bại'
        : 'Tải ảnh thất bại';
      toast.error(msg);
    } finally {
      setUploading(false);
    }
  };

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

  const initials = (user?.fullName || 'U')
    .trim()
    .split(/\s+/)
    .slice(-2)
    .map((w) => w[0])
    .join('')
    .toUpperCase();

  return (
    <div className="flex flex-1 flex-col">
      <MobileHeader title="Tài khoản" />

      <main className="flex flex-1 flex-col justify-between px-4 pt-4 pb-6">
        <div className="space-y-4">
          {/* Hồ sơ người dùng */}
          <section className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
            <div className="flex items-center gap-3.5">
              <div className="relative shrink-0">
                {isStaff && compressed?.previewUrl ? (
                  <img
                    src={compressed.previewUrl}
                    alt="Ảnh đại diện"
                    className="h-14 w-14 rounded-full border border-blue-200 object-cover"
                  />
                ) : (
                  <div className="flex h-14 w-14 items-center justify-center rounded-full bg-blue-50 text-lg font-bold text-blue-700 ring-1 ring-blue-100">
                    {initials}
                  </div>
                )}

                {isStaff && (
                  <>
                    <input
                      ref={fileInputRef}
                      type="file"
                      accept="image/*"
                      className="hidden"
                      onChange={handlePickImage}
                    />
                    <button
                      type="button"
                      disabled={compressing}
                      onClick={() => fileInputRef.current?.click()}
                      className="absolute -right-1 -bottom-1 flex h-7 w-7 items-center justify-center rounded-full bg-blue-600 text-white shadow-sm transition-colors hover:bg-blue-700 disabled:opacity-60"
                      title="Chọn ảnh & nén cạnh dài <= 1600px"
                      aria-label="Đổi ảnh đại diện"
                    >
                      {compressing ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      ) : (
                        <Camera className="h-3.5 w-3.5" />
                      )}
                    </button>
                  </>
                )}
              </div>

              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-2">
                  <p className="truncate text-base font-semibold text-slate-900">
                    {user?.fullName || 'Người dùng'}
                  </p>
                  <span className="shrink-0 rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-semibold text-slate-600">
                    {isStaff ? 'Kỹ thuật viên' : 'Khách hàng'}
                  </span>
                </div>
                <p className="mt-1 text-xs text-slate-500">{user?.phoneNumber || '—'}</p>
                {user?.email && (
                  <p className="mt-0.5 flex items-center gap-1 truncate text-xs text-slate-500">
                    <span className="truncate">{user.email}</span>
                    {user.emailVerified && (
                      <BadgeCheck
                        className="h-3.5 w-3.5 shrink-0 text-green-600"
                        aria-label="Email đã xác minh"
                      />
                    )}
                  </p>
                )}
              </div>
            </div>

            {isStaff && compressed && (
              <div className="mt-3 flex items-center justify-between gap-3 rounded-xl border border-green-200 bg-green-50/70 px-3 py-2.5 text-xs">
                <div className="min-w-0 text-green-800">
                  <p className="font-semibold">
                    Đã nén: {compressed.width}×{compressed.height} px (
                    {formatFileSize(compressed.compressedSizeBytes)})
                  </p>
                  <p className="mt-0.5 text-green-700/80">
                    Gốc: {compressed.originalWidth}×{compressed.originalHeight} px ·{' '}
                    {formatFileSize(compressed.originalSizeBytes)}
                  </p>
                </div>
                <Button
                  type="button"
                  size="sm"
                  disabled={uploading}
                  onClick={() => void handleUploadAvatar()}
                  className="h-9 shrink-0 rounded-lg bg-blue-600 px-3 text-xs font-semibold text-white hover:bg-blue-700"
                >
                  {uploading ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : 'Lưu ảnh'}
                </Button>
              </div>
            )}
          </section>

          <DeviceSessionsPanel />

          <nav
            aria-label="Cài đặt tài khoản"
            className="divide-y divide-slate-100 overflow-hidden rounded-2xl border border-slate-200/80 bg-white shadow-[0_1px_2px_rgba(15,23,42,0.03)]"
          >
            <Link
              to="/change-password"
              className="flex min-h-[52px] items-center gap-3 px-4 py-3 text-sm font-medium text-slate-800 transition-colors hover:bg-slate-50"
            >
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-slate-600">
                <KeyRound className="h-4 w-4" />
              </span>
              <span className="flex-1">Đổi mật khẩu tài khoản</span>
              <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" />
            </Link>

            <Link
              to={historyPath}
              className="flex min-h-[52px] items-center gap-3 px-4 py-3 text-sm font-medium text-slate-800 transition-colors hover:bg-slate-50"
            >
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-slate-600">
                <History className="h-4 w-4" />
              </span>
              <span className="flex-1">Lịch sử đồng ý chính sách</span>
              <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" />
            </Link>

            <Link
              to={consentsPath}
              className="flex min-h-[52px] items-center gap-3 px-4 py-3 text-sm font-medium text-slate-800 transition-colors hover:bg-slate-50"
            >
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-slate-600">
                <ShieldCheck className="h-4 w-4" />
              </span>
              <span className="flex-1">Chính sách bảo mật &amp; Dữ liệu cá nhân</span>
              <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" />
            </Link>
          </nav>
        </div>

        <div className="pt-8">
          <button
            type="button"
            onClick={() => setLogoutModalOpen(true)}
            className="h-11 w-full rounded-xl border border-red-200 bg-white text-sm font-semibold text-red-600 transition-colors hover:bg-red-50"
          >
            Đăng xuất khỏi thiết bị này
          </button>
        </div>
      </main>

      <Dialog open={logoutModalOpen} onOpenChange={(open) => !logoutAction && setLogoutModalOpen(open)}>
        <DialogContent className="max-w-[380px]">
          <DialogHeader>
            <DialogTitle>Đăng xuất tài khoản</DialogTitle>
            <DialogDescription>
              Bạn muốn đăng xuất riêng trên thiết bị này hay thu hồi toàn bộ phiên trên mọi thiết bị?
            </DialogDescription>
          </DialogHeader>
          <DialogFooter className="flex-col gap-2 sm:flex-col sm:justify-stretch">
            <Button
              type="button"
              disabled={logoutAction !== null}
              onClick={() => void handleLogout(false)}
              className="h-11 w-full rounded-xl bg-slate-900 text-sm font-semibold text-white hover:bg-slate-800"
            >
              {logoutAction === 'device' && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Đăng xuất thiết bị này
            </Button>
            <Button
              type="button"
              variant="outline"
              disabled={logoutAction !== null}
              onClick={() => void handleLogout(true)}
              className="h-11 w-full rounded-xl border-red-200 bg-red-50 text-sm font-semibold text-red-600 hover:bg-red-100 hover:text-red-700"
            >
              {logoutAction === 'all' && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Đăng xuất khỏi mọi thiết bị
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
