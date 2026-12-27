import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { APP_TARGET } from '@/config/env';
import { useAuth } from '@/contexts/AuthContext';
import { getHomePathByRole } from '@/routes/ProtectedRoute';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();

  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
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

  if (isAdminTarget) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-100 px-4">
        <div className="w-full max-w-[440px] rounded-2xl border border-slate-200 bg-white p-9 shadow-xs">
          <div className="mb-7 flex flex-col items-center text-center">
            <img src="/logo.svg" alt="HomeSOS 247" className="mb-3 h-16 w-16 object-contain" />
            <h1 className="text-[22px] font-extrabold text-slate-900">HomeSOS 247</h1>
            <span className="mt-2 rounded-full border border-blue-200 bg-blue-50 px-3.5 py-0.5 text-[11px] font-semibold text-blue-600">
              Cổng thông tin quản lý
            </span>
          </div>

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="space-y-1.5">
              <Label htmlFor="admin-phone" className="text-xs font-semibold text-slate-700">
                Số điện thoại
              </Label>
              <Input
                id="admin-phone"
                type="tel"
                inputMode="numeric"
                placeholder="0900000000"
                className="h-[46px] rounded-[10px] border-slate-300 text-sm"
                value={phoneNumber}
                onChange={(e) => setPhoneNumber(e.target.value)}
              />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="admin-password" className="text-xs font-semibold text-slate-700">
                Mật khẩu
              </Label>
              <div className="relative">
                <Input
                  id="admin-password"
                  type={showPassword ? 'text' : 'password'}
                  placeholder="Nhập mật khẩu"
                  className="h-[46px] rounded-[10px] border-slate-300 pr-11 text-sm"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-500"
                >
                  {showPassword ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                </button>
              </div>
            </div>

            <Button
              type="submit"
              disabled={submitting}
              className="mt-2 h-12 w-full rounded-[10px] bg-blue-600 text-sm font-semibold hover:bg-blue-700"
            >
              {submitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Đăng nhập hệ thống
            </Button>
          </form>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-[100dvh] bg-slate-200/70">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col bg-slate-50 px-4 pt-12 pb-8 shadow-sm">
        <div className="mb-6 flex flex-col items-center text-center">
          <img src="/logo.svg" alt="HomeSOS 247" className="mb-3 h-16 w-16 object-contain" />
          <h1 className="text-[22px] font-extrabold text-slate-900">HomeSOS 247</h1>
          <span className="mt-2 rounded-full border border-orange-200 bg-orange-50 px-4 py-0.5 text-[11px] font-semibold text-orange-500">
            Hà Nội
          </span>
          <h2 className="mt-5 text-lg font-bold text-slate-900">Chào mừng trở lại</h2>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-4">
          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="space-y-1.5">
              <Label htmlFor="phone" className="text-xs font-semibold text-slate-700">
                Số điện thoại
              </Label>
              <Input
                id="phone"
                type="tel"
                inputMode="numeric"
                placeholder="0912345678"
                className="h-[46px] rounded-[10px] border-slate-300 text-base"
                value={phoneNumber}
                onChange={(e) => setPhoneNumber(e.target.value)}
                autoComplete="tel"
              />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="password" className="text-xs font-semibold text-slate-700">
                Mật khẩu
              </Label>
              <div className="relative">
                <Input
                  id="password"
                  type={showPassword ? 'text' : 'password'}
                  placeholder="Nhập mật khẩu"
                  className="h-[46px] rounded-[10px] border-slate-300 pr-11 text-base"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete="current-password"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-500"
                  aria-label="Hiện/ẩn mật khẩu"
                >
                  {showPassword ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                </button>
              </div>
              <div className="flex justify-end pt-0.5">
                <button
                  type="button"
                  onClick={() => toast.info('Vui lòng liên hệ tổng đài HomeSOS 247 để cấp lại mật khẩu')}
                  className="text-xs font-semibold text-blue-600 hover:underline"
                >
                  Quên mật khẩu?
                </button>
              </div>
            </div>

            <Button
              type="submit"
              disabled={submitting}
              className="h-12 w-full rounded-[10px] bg-blue-600 text-sm font-semibold hover:bg-blue-700"
            >
              {submitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Đăng nhập
            </Button>
          </form>
        </div>

        <p className="mt-5 text-center text-[13px] text-slate-500">
          Chưa có tài khoản?{' '}
          <Link to="/register" className="font-bold text-blue-600 hover:underline">
            Đăng ký ngay
          </Link>
        </p>
        <p className="mt-2 text-center text-[12px] text-slate-500">
          Chưa xác minh email?{' '}
          <Link to="/verify-email" className="font-semibold text-blue-600 hover:underline">
            Nhập mã xác minh
          </Link>
        </p>
      </div>
    </div>
  );
}
