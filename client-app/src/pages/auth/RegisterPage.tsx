import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ChevronLeft, Eye, EyeOff, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { useAuth } from '@/contexts/AuthContext';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();

  const [fullName, setFullName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPw, setShowPw] = useState(false);
  const [showConfirmPw, setShowConfirmPw] = useState(false);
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
    <div className="min-h-[100dvh] bg-slate-200/70">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col bg-slate-50 shadow-sm">
        <header className="sticky top-0 z-20 flex h-14 items-center gap-3 border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
          <Link
            to="/login"
            className="flex h-8 w-8 items-center justify-center rounded-lg bg-slate-100 text-slate-900"
          >
            <ChevronLeft className="h-5 w-5" />
          </Link>
          <h1 className="text-base font-bold text-slate-900">Tạo tài khoản mới</h1>
        </header>

        <main className="flex-1 px-4 pt-5 pb-8">
          <h2 className="mb-3 text-[15px] font-bold text-slate-900">Thông tin khách hàng</h2>

          <div className="rounded-2xl border border-slate-200 bg-white p-4">
            <form onSubmit={handleSubmit} className="space-y-3.5">
              <div className="space-y-1.5">
                <Label htmlFor="fullName" className="text-xs font-semibold text-slate-700">
                  Họ và tên <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="fullName"
                  placeholder="Trần Minh Khôi"
                  className="h-[42px] rounded-[10px] border-slate-300 text-base"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-phone" className="text-xs font-semibold text-slate-700">
                  Số điện thoại <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="reg-phone"
                  type="tel"
                  inputMode="numeric"
                  placeholder="0912345678"
                  className="h-[42px] rounded-[10px] border-slate-300 text-base"
                  value={phoneNumber}
                  onChange={(e) => setPhoneNumber(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-email" className="text-xs font-semibold text-slate-700">
                  Email <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="reg-email"
                  type="email"
                  placeholder="khoi.tran@example.com"
                  className="h-[42px] rounded-[10px] border-slate-300 text-base"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-pw" className="text-xs font-semibold text-slate-700">
                  Mật khẩu <span className="text-red-500">*</span>
                </Label>
                <div className="relative">
                  <Input
                    id="reg-pw"
                    type={showPw ? 'text' : 'password'}
                    placeholder="Tối thiểu 8 ký tự"
                    className="h-[42px] rounded-[10px] border-slate-300 pr-10 text-base"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                  />
                  <button
                    type="button"
                    onClick={() => setShowPw((v) => !v)}
                    className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-500"
                  >
                    {showPw ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                  </button>
                </div>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-cpw" className="text-xs font-semibold text-slate-700">
                  Nhập lại mật khẩu <span className="text-red-500">*</span>
                </Label>
                <div className="relative">
                  <Input
                    id="reg-cpw"
                    type={showConfirmPw ? 'text' : 'password'}
                    placeholder="Nhập lại mật khẩu"
                    className="h-[42px] rounded-[10px] border-slate-300 pr-10 text-base"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPw((v) => !v)}
                    className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-500"
                  >
                    {showConfirmPw ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                  </button>
                </div>
              </div>

              <Button
                type="submit"
                disabled={submitting}
                className="mt-2 h-12 w-full rounded-[10px] bg-blue-600 text-sm font-semibold hover:bg-blue-700"
              >
                {submitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Đăng ký tài khoản
              </Button>
            </form>
          </div>

          <p className="mt-5 text-center text-[13px] font-semibold text-blue-600">
            <Link to="/login" className="hover:underline">
              Đã có tài khoản? Đăng nhập
            </Link>
          </p>
        </main>
      </div>
    </div>
  );
}
