import { useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { authApi } from '@/services/authApi';
import { tokenStorage } from '@/lib/tokenStorage';
import { useAuth } from '@/hooks/useAuth';
import { getHomePathByRole } from '@/lib/routes';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { PasswordInput } from '@/components/PasswordInput';

const FIELD_LABEL_CLASS = 'text-xs font-semibold text-slate-700';

export function ChangePasswordPage() {
  const { user, refreshMe } = useAuth();
  const navigate = useNavigate();

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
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
    <div className="min-h-[100dvh] bg-slate-100 sm:px-4 sm:py-6">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col bg-slate-50 shadow-sm sm:min-h-0 sm:rounded-[28px] sm:border sm:border-slate-200/80 sm:shadow-xl">
        <MobileHeader
          title="Đổi mật khẩu"
          onBack={user?.mustChangePassword ? undefined : () => navigate(-1)}
        />

        <main className="flex-1 px-4 pt-5 pb-8">
          {user?.mustChangePassword && (
            <div className="mb-4 rounded-2xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
              Tài khoản đang dùng mật khẩu tạm. Vui lòng đổi mật khẩu mới để tiếp tục sử dụng hệ thống.
            </div>
          )}

          <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm sm:p-5">
            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <Label htmlFor="curPw" className={FIELD_LABEL_CLASS}>
                  Mật khẩu hiện tại
                </Label>
                <PasswordInput
                  id="curPw"
                  placeholder="Nhập mật khẩu hiện tại"
                  autoComplete="current-password"
                  value={currentPassword}
                  onChange={(e) => setCurrentPassword(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="newPw" className={FIELD_LABEL_CLASS}>
                  Mật khẩu mới
                </Label>
                <PasswordInput
                  id="newPw"
                  placeholder="Tối thiểu 8 ký tự, nên có chữ hoa + số"
                  autoComplete="new-password"
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="confirmPw" className={FIELD_LABEL_CLASS}>
                  Xác nhận mật khẩu mới
                </Label>
                <PasswordInput
                  id="confirmPw"
                  placeholder="Nhập lại mật khẩu mới"
                  autoComplete="new-password"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                />
              </div>

              <Button
                type="submit"
                disabled={submitting}
                className="mt-2 h-11 w-full rounded-xl bg-blue-600 text-sm font-semibold text-white hover:bg-blue-700"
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
