import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { APP_TARGET } from '@/config/env';
import { useAuth } from '@/hooks/useAuth';
import { getHomePathByRole } from '@/lib/routes';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { PasswordInput } from '@/components/PasswordInput';

const FIELD_LABEL_CLASS = 'text-xs font-semibold text-slate-700';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();

  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const isAdminTarget = APP_TARGET === 'admin';

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const cleanPhone = phoneNumber.trim();
    if (!/^0\d{9}$/.test(cleanPhone)) {
      toast.error('Số điện thoại phải gồm 10 chữ số, bắt đầu bằng số 0');
      return;
    }
    if (!password) {
      toast.error('Vui lòng nhập mật khẩu');
      return;
    }

    setSubmitting(true);
    try {
      const user = await login(cleanPhone, password);
      toast.success(`Chào mừng ${user.fullName}`);
      if (user.mustChangePassword) {
        navigate('/change-password', { replace: true });
      } else {
        navigate(getHomePathByRole(user.role), { replace: true });
      }
    } catch (err) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || 'Sai số điện thoại hoặc mật khẩu'
        : err instanceof Error
          ? err.message
          : 'Đăng nhập thất bại';
      toast.error(msg);
    } finally {
      setSubmitting(false);
    }
  };

  const loginForm = (
    <form onSubmit={handleSubmit} className="space-y-4">
      <div className="space-y-1.5">
        <Label htmlFor={isAdminTarget ? 'admin-phone' : 'phone'} className={FIELD_LABEL_CLASS}>
          Số điện thoại
        </Label>
        <Input
          id={isAdminTarget ? 'admin-phone' : 'phone'}
          type="tel"
          inputMode="numeric"
          placeholder="0912345678"
          autoComplete="tel"
          className="h-11 rounded-xl border-slate-300 text-base"
          value={phoneNumber}
          onChange={(e) => setPhoneNumber(e.target.value)}
        />
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={isAdminTarget ? 'admin-password' : 'password'} className={FIELD_LABEL_CLASS}>
          Mật khẩu
        </Label>
        <PasswordInput
          id={isAdminTarget ? 'admin-password' : 'password'}
          placeholder="Nhập mật khẩu"
          autoComplete="current-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
        {!isAdminTarget && (
          <div className="flex justify-end pt-0.5">
            <button
              type="button"
              onClick={() =>
                toast.info('Vui lòng liên hệ tổng đài HomeSOS 247 để cấp lại mật khẩu')
              }
              className="text-xs font-semibold text-blue-600 hover:underline"
            >
              Quên mật khẩu?
            </button>
          </div>
        )}
      </div>

      <Button
        type="submit"
        disabled={submitting}
        className="h-11 w-full rounded-xl bg-blue-600 text-sm font-semibold text-white hover:bg-blue-700"
      >
        {submitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
        {isAdminTarget ? 'Đăng nhập hệ thống' : 'Đăng nhập'}
      </Button>
    </form>
  );

  if (isAdminTarget) {
    return (
      <div className="flex min-h-[100dvh] items-center justify-center bg-slate-100 px-4 py-8">
        <div className="w-full max-w-[420px] rounded-2xl border border-slate-200/80 bg-white p-6 shadow-xl sm:p-8">
          <div className="mb-7 flex flex-col items-center text-center">
            <img src="/logo.svg" alt="HomeSOS 247" className="mb-3 h-14 w-14 object-contain" />
            <h1 className="text-xl font-extrabold text-slate-900">HomeSOS 247</h1>
            <span className="mt-2 rounded-full border border-blue-200 bg-blue-50 px-3 py-0.5 text-xs font-semibold text-blue-700">
              Cổng thông tin quản lý
            </span>
          </div>
          {loginForm}
          <p className="mt-5 text-center text-xs leading-relaxed text-slate-500">
            Mỗi tài khoản chỉ hoạt động trên 1 thiết bị tại một thời điểm.
          </p>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-[100dvh] bg-slate-100 px-0 sm:flex sm:items-center sm:justify-center sm:p-6">
      <div className="mx-auto flex w-full max-w-[480px] flex-col bg-slate-50 px-5 pt-[calc(48px+env(safe-area-inset-top))] pb-8 sm:min-h-0 sm:rounded-[28px] sm:border sm:border-slate-200/80 sm:bg-white sm:p-8 sm:shadow-xl">
        <div className="mb-6 flex flex-col items-center text-center">
          <img src="/logo.svg" alt="HomeSOS 247" className="mb-3 h-16 w-16 object-contain" />
          <h1 className="text-xl font-extrabold text-slate-900">HomeSOS 247</h1>
          <span className="mt-2 rounded-full border border-orange-200 bg-orange-50 px-3.5 py-0.5 text-xs font-semibold text-orange-600">
            Hà Nội
          </span>
          <h2 className="mt-4 text-base font-semibold text-slate-800">Chào mừng trở lại</h2>
          <p className="mt-1 text-xs text-slate-500">Đăng nhập để quản lý lịch sửa chữa và địa chỉ của bạn</p>
        </div>

        <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm sm:border-0 sm:p-0 sm:shadow-none">
          {loginForm}
        </div>

        <div className="mt-6 space-y-2.5 text-center">
          <p className="text-sm text-slate-500">
            Chưa có tài khoản?{' '}
            <Link to="/register" className="font-semibold text-blue-600 hover:underline">
              Đăng ký ngay
            </Link>
          </p>
          <p className="text-xs text-slate-500">
            Chưa xác minh email?{' '}
            <Link to="/verify-email" className="font-semibold text-blue-600 hover:underline">
              Nhập mã xác minh
            </Link>
          </p>
        </div>
      </div>
    </div>
  );
}
