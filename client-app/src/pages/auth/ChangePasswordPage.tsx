import { useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ChevronLeft, Eye, EyeOff, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { authApi } from '@/services/authApi';
import { tokenStorage } from '@/lib/tokenStorage';
import { useAuth } from '@/contexts/AuthContext';
import { getHomePathByRole } from '@/routes/ProtectedRoute';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

export function ChangePasswordPage() {
  const { user, refreshMe } = useAuth();
  const navigate = useNavigate();

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showCur, setShowCur] = useState(false);
  const [showNew, setShowNew] = useState(false);
  const [showCfm, setShowCfm] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!currentPassword) {
      toast.error('Vui lòng nhập mật khẩu hiện tại');
      return;
    }
    if (newPassword.length < 8) {
      toast.error('Mật khẩu mới tối thiểu 8 ký tự, nên gồm chữ hoa và số');
      return;
    }
    if (newPassword !== confirmPassword) {
      toast.error('Mật khẩu xác nhận không khớp');
      return;
    }

    setSubmitting(true);
    try {
      const res = await authApi.changePassword(currentPassword, newPassword);
      if (res?.accessToken && res?.refreshToken) {
        await tokenStorage.setTokens(res.accessToken, res.refreshToken);
      }
      await refreshMe();
      toast.success('Cập nhật mật khẩu thành công!');
      navigate(user ? getHomePathByRole(user.role) : '/login', { replace: true });
    } catch (err) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || 'Đổi mật khẩu thất bại'
        : 'Đổi mật khẩu thất bại';
      toast.error(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-[100dvh] bg-slate-200/70">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col bg-slate-50 shadow-sm">
        <header className="sticky top-0 z-20 flex h-14 items-center gap-3 border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
          {!user?.mustChangePassword && (
            <button
              type="button"
              onClick={() => navigate(-1)}
              className="flex h-8 w-8 items-center justify-center rounded-lg bg-slate-100 text-slate-900"
            >
              <ChevronLeft className="h-5 w-5" />
            </button>
          )}
          <h1 className="text-base font-bold text-slate-900">Đổi mật khẩu</h1>
        </header>

        <main className="flex-1 px-4 pt-6 pb-8">
          <div className="rounded-2xl border border-slate-200 bg-white p-4">
            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <Label htmlFor="curPw" className="text-xs font-semibold text-slate-700">
                  Mật khẩu hiện tại
                </Label>
                <div className="relative">
                  <Input
                    id="curPw"
                    type={showCur ? 'text' : 'password'}
                    placeholder="Nhập mật khẩu mặc định"
                    className="h-[46px] rounded-[10px] border-slate-300 pr-10 text-base"
                    value={currentPassword}
                    onChange={(e) => setCurrentPassword(e.target.value)}
                  />
                  <button
                    type="button"
                    onClick={() => setShowCur((v) => !v)}
                    className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-500"
                  >
                    {showCur ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                  </button>
                </div>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="newPw" className="text-xs font-semibold text-slate-700">
                  Mật khẩu mới
                </Label>
                <div className="relative">
                  <Input
                    id="newPw"
                    type={showNew ? 'text' : 'password'}
                    placeholder="Tối thiểu 8 ký tự, chữ hoa + số"
                    className="h-[46px] rounded-[10px] border-slate-300 pr-10 text-base"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                  />
                  <button
                    type="button"
                    onClick={() => setShowNew((v) => !v)}
                    className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-500"
                  >
                    {showNew ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                  </button>
                </div>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="confirmPw" className="text-xs font-semibold text-slate-700">
                  Xác nhận mật khẩu mới
                </Label>
                <div className="relative">
                  <Input
                    id="confirmPw"
                    type={showCfm ? 'text' : 'password'}
                    placeholder="Nhập lại mật khẩu mới"
                    className="h-[46px] rounded-[10px] border-slate-300 pr-10 text-base"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                  />
                  <button
                    type="button"
                    onClick={() => setShowCfm((v) => !v)}
                    className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-500"
                  >
                    {showCfm ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                  </button>
                </div>
              </div>

              <Button
                type="submit"
                disabled={submitting}
                className="mt-2 h-12 w-full rounded-[10px] bg-blue-600 text-sm font-semibold hover:bg-blue-700"
              >
                {submitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Cập nhật mật khẩu
              </Button>
            </form>
          </div>
        </main>
      </div>
    </div>
  );
}
