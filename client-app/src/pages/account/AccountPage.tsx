import { useRef, useState } from 'react';
import type { ChangeEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Camera, ChevronRight, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { useAuth } from '@/contexts/AuthContext';
import { DeviceSessionsPanel } from '@/components/DeviceSessionsPanel';
import { axiosClient } from '@/lib/axiosClient';
import { compressImage, formatFileSize } from '@/lib/imageCompressor';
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
  const [loggingOut, setLoggingOut] = useState(false);

  const historyPath =
    user?.role === 'STAFF' ? '/staff/consents/history' : '/customer/consents/history';
  const consentsPath = user?.role === 'STAFF' ? '/staff/consents' : '/customer/consents';

  const handlePickImage = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      toast.error('Vui lòng chọn tệp hình ảnh (JPG/PNG)');
      return;
    }

    setCompressing(true);
    try {
      if (compressed?.previewUrl) URL.revokeObjectURL(compressed.previewUrl);
      const res = await compressImage(file, 1600, 0.82);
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
    setLoggingOut(true);
    try {
      await logout(allDevices);
      toast.success(allDevices ? 'Đã đăng xuất khỏi mọi thiết bị' : 'Đã đăng xuất');
      navigate('/login', { replace: true });
    } finally {
      setLoggingOut(false);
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
      <header className="sticky top-0 z-20 flex h-14 items-center border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
        <h1 className="text-base font-bold text-slate-900">Tài khoản &amp; Tiện ích</h1>
      </header>

      <main className="flex flex-1 flex-col justify-between px-4 pt-4 pb-6">
        <div className="space-y-4">
          <div className="rounded-2xl border border-slate-200 bg-white p-4">
            <div className="flex items-center gap-3.5">
              <div className="relative shrink-0">
                {compressed?.previewUrl ? (
                  <img
                    src={compressed.previewUrl}
                    alt="Avatar"
                    className="h-14 w-14 rounded-full border border-blue-200 object-cover"
                  />
                ) : (
                  <div className="flex h-14 w-14 items-center justify-center rounded-full border border-blue-200 bg-blue-50 text-lg font-extrabold text-blue-600">
                    {initials}
                  </div>
                )}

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
                  className="absolute -right-1 -bottom-1 flex h-6 w-6 items-center justify-center rounded-full bg-blue-600 text-white shadow-xs hover:bg-blue-700"
                  title="Chọn ảnh & nén <= 1600px"
                >
                  {compressing ? (
                    <Loader2 className="h-3.5 w-3.5 animate-spin" />
                  ) : (
                    <Camera className="h-3.5 w-3.5" />
                  )}
                </button>
              </div>

              <div className="min-w-0">
                <p className="truncate text-[15px] font-bold text-slate-900">
                  {user?.fullName || 'Người dùng'}
                </p>
                <p className="mt-0.5 text-xs text-slate-500">{user?.phoneNumber}</p>
              </div>
            </div>

            {compressed && (
              <div className="mt-3 flex items-center justify-between gap-2 rounded-xl border border-green-200 bg-green-50/70 px-3 py-2 text-[11px]">
                <div className="text-green-800">
                  <p className="font-semibold">
                    Đã nén: {compressed.width}×{compressed.height} px (
                    {formatFileSize(compressed.compressedSizeBytes)})
                  </p>
                  <p className="text-green-700/80">
                    Gốc: {compressed.originalWidth}×{compressed.originalHeight} px ·{' '}
                    {formatFileSize(compressed.originalSizeBytes)}
                  </p>
                </div>
                {user?.role === 'STAFF' && (
                  <Button
                    type="button"
                    size="sm"
                    disabled={uploading}
                    onClick={handleUploadAvatar}
                    className="h-8 bg-blue-600 px-3 text-xs hover:bg-blue-700"
                  >
                    {uploading ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : 'Lưu ảnh'}
                  </Button>
                )}
              </div>
            )}
          </div>

          <DeviceSessionsPanel />

          <div className="divide-y divide-slate-100 overflow-hidden rounded-2xl border border-slate-200 bg-white">
            <Link
              to="/change-password"
              className="flex items-center justify-between px-4 py-4 text-[13.5px] font-semibold text-slate-900 hover:bg-slate-50"
            >
              <span>Đổi mật khẩu tài khoản</span>
              <ChevronRight className="h-4 w-4 text-slate-400" />
            </Link>

            <Link
              to={historyPath}
              className="flex items-center justify-between px-4 py-4 text-[13.5px] font-semibold text-slate-900 hover:bg-slate-50"
            >
              <span>Lịch sử đồng ý chính sách (Luật 91)</span>
              <ChevronRight className="h-4 w-4 text-slate-400" />
            </Link>

            <Link
              to={consentsPath}
              className="flex items-center justify-between px-4 py-4 text-[13.5px] font-semibold text-slate-900 hover:bg-slate-50"
            >
              <span>Chính sách bảo mật &amp; Dữ liệu cá nhân</span>
              <ChevronRight className="h-4 w-4 text-slate-400" />
            </Link>
          </div>
        </div>

        <div className="pt-8">
          <button
            type="button"
            onClick={() => setLogoutModalOpen(true)}
            className="h-12 w-full rounded-xl border border-red-200 bg-red-50/70 text-[13.5px] font-bold text-red-600 transition-colors hover:bg-red-100/70"
          >
            Đăng xuất khỏi thiết bị này
          </button>
        </div>
      </main>

      <Dialog open={logoutModalOpen} onOpenChange={setLogoutModalOpen}>
        <DialogContent className="max-w-[380px] rounded-2xl">
          <DialogHeader>
            <DialogTitle>Đăng xuất tài khoản</DialogTitle>
            <DialogDescription>
              Bạn muốn đăng xuất riêng trên thiết bị này hay thu hồi toàn bộ phiên trên mọi thiết bị?
            </DialogDescription>
          </DialogHeader>
          <DialogFooter className="flex-col gap-2 sm:flex-col">
            <Button
              type="button"
              disabled={loggingOut}
              onClick={() => handleLogout(false)}
              className="w-full bg-slate-900 hover:bg-slate-800"
            >
              {loggingOut && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Đăng xuất thiết bị này
            </Button>
            <Button
              type="button"
              variant="outline"
              disabled={loggingOut}
              onClick={() => handleLogout(true)}
              className="w-full border-red-200 bg-red-50 text-red-600 hover:bg-red-100 hover:text-red-700"
            >
              Đăng xuất khỏi mọi thiết bị
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
