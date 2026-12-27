import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { useAuth } from '@/hooks/useAuth';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { PasswordInput } from '@/components/PasswordInput';

const FIELD_LABEL_CLASS = 'text-xs font-semibold text-slate-700';
const FIELD_INPUT_CLASS = 'h-11 rounded-xl border-slate-300 text-base';

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();

  const [fullName, setFullName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (fullName.trim().length < 2) {
      toast.error('Vui lòng nhập họ và tên');
      return;
    }
    if (!/^0\d{9}$/.test(phoneNumber.trim())) {
      toast.error('Số điện thoại phải gồm 10 chữ số, bắt đầu bằng 0');
      return;
    }
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      toast.error('Vui lòng nhập email hợp lệ');
      return;
    }
    if (password.length < 8) {
      toast.error('Mật khẩu phải có tối thiểu 8 ký tự');
      return;
    }
    if (password !== confirmPassword) {
      toast.error('Mật khẩu nhập lại không khớp');
      return;
    }

    setSubmitting(true);
    try {
      const res = await register({
        fullName: fullName.trim(),
        phoneNumber: phoneNumber.trim(),
        email: email.trim(),
        password,
      });
      toast.success('Đăng ký thành công! Vui lòng kiểm tra email để lấy mã xác minh.');
      navigate('/verify-email', { replace: true, state: { email: res.email || email.trim() } });
    } catch (err) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || 'Đăng ký thất bại'
        : 'Đăng ký thất bại';
      toast.error(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-[100dvh] bg-slate-100 sm:px-4 sm:py-6">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col bg-slate-50 shadow-sm sm:min-h-0 sm:rounded-[28px] sm:border sm:border-slate-200/80 sm:shadow-xl">
        <MobileHeader backTo="/login" backLabel="Quay lại đăng nhập" title="Tạo tài khoản mới" />

        <main className="flex-1 px-4 pt-5 pb-8">
          <div className="mb-4">
            <h2 className="text-base font-bold text-slate-900">Thông tin khách hàng</h2>
            <p className="mt-1 text-xs leading-relaxed text-slate-500">
              Sau khi đăng ký, hệ thống gửi mã xác minh 6 chữ số tới email của bạn thay cho SMS OTP.
            </p>
          </div>

          <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm sm:p-5">
            <form onSubmit={handleSubmit} className="space-y-3.5">
              <div className="space-y-1.5">
                <Label htmlFor="fullName" className={FIELD_LABEL_CLASS}>
                  Họ và tên <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="fullName"
                  placeholder="Trần Minh Khôi"
                  autoComplete="name"
                  className={FIELD_INPUT_CLASS}
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-phone" className={FIELD_LABEL_CLASS}>
                  Số điện thoại <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="reg-phone"
                  type="tel"
                  inputMode="numeric"
                  placeholder="0912345678"
                  autoComplete="tel"
                  className={FIELD_INPUT_CLASS}
                  value={phoneNumber}
                  onChange={(e) => setPhoneNumber(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-email" className={FIELD_LABEL_CLASS}>
                  Email <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="reg-email"
                  type="email"
                  placeholder="khoi.tran@example.com"
                  autoComplete="email"
                  className={FIELD_INPUT_CLASS}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
                <p className="text-xs text-slate-500">Dùng để nhận mã xác minh 6 chữ số.</p>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-pw" className={FIELD_LABEL_CLASS}>
                  Mật khẩu <span className="text-red-500">*</span>
                </Label>
                <PasswordInput
                  id="reg-pw"
                  placeholder="Tối thiểu 8 ký tự"
                  autoComplete="new-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-cpw" className={FIELD_LABEL_CLASS}>
                  Nhập lại mật khẩu <span className="text-red-500">*</span>
                </Label>
                <PasswordInput
                  id="reg-cpw"
                  placeholder="Nhập lại mật khẩu"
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
                Đăng ký tài khoản
              </Button>
            </form>
          </div>

          <p className="mt-5 text-center text-sm text-slate-500">
            Đã có tài khoản?{' '}
            <Link to="/login" className="font-semibold text-blue-600 hover:underline">
              Đăng nhập
            </Link>
          </p>
        </main>
      </div>
    </div>
  );
}
