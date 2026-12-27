import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ChevronLeft, Loader2, MailCheck } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { authApi } from '@/services/authApi';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

export function VerifyEmailPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const initialEmail = (location.state as { email?: string } | null)?.email || '';

  const [email, setEmail] = useState(initialEmail);
  const [code, setCode] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [resending, setResending] = useState(false);
  const [cooldown, setCooldown] = useState(0);
  const cooldownRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (cooldownRef.current) window.clearInterval(cooldownRef.current);
    };
  }, []);

  const startCooldown = () => {
    setCooldown(60);
    if (cooldownRef.current) window.clearInterval(cooldownRef.current);
    cooldownRef.current = window.setInterval(() => {
      setCooldown((s) => {
        if (s <= 1) {
          if (cooldownRef.current) {
            window.clearInterval(cooldownRef.current);
            cooldownRef.current = null;
          }
          return 0;
        }
        return s - 1;
      });
    }, 1000);
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      toast.error('Vui lòng nhập email hợp lệ');
      return;
    }
    if (!/^\d{6}$/.test(code.trim())) {
      toast.error('Mã xác minh phải gồm đúng 6 chữ số');
      return;
    }
    setSubmitting(true);
    try {
      await authApi.verifyEmail(email.trim(), code.trim());
      toast.success('Xác minh email thành công! Bạn có thể đăng nhập.');
      navigate('/login', { replace: true });
    } catch (err) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || 'Xác minh email thất bại'
        : 'Xác minh email thất bại';
      toast.error(msg);
    } finally {
      setSubmitting(false);
    }
  };

  const handleResend = async () => {
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      toast.error('Vui lòng nhập email hợp lệ');
      return;
    }
    setResending(true);
    try {
      await authApi.resendVerification(email.trim());
      toast.success('Nếu email hợp lệ và chưa xác minh, mã mới đã được gửi. Vui lòng kiểm tra hộp thư.');
      startCooldown();
    } catch (err) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || 'Không gửi lại được mã xác minh'
        : 'Không gửi lại được mã xác minh';
      toast.error(msg);
    } finally {
      setResending(false);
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
          <h1 className="text-base font-bold text-slate-900">Xác minh email</h1>
        </header>

        <main className="flex-1 px-4 pt-6 pb-8">
          <div className="mb-4 flex items-start gap-3 rounded-2xl border border-blue-200 bg-blue-50 p-4 text-[13px] text-blue-800">
            <MailCheck className="mt-0.5 h-5 w-5 shrink-0" />
            <p>
              Chúng tôi đã gửi mã xác minh gồm 6 chữ số (hiệu lực 10 phút) tới email bạn dùng để đăng ký.
              Mỗi tài khoản cần xác minh email thay cho SMS OTP trước khi đăng nhập.
            </p>
          </div>

          <div className="rounded-2xl border border-slate-200 bg-white p-4">
            <form onSubmit={handleSubmit} className="space-y-3.5">
              <div className="space-y-1.5">
                <Label htmlFor="verify-email" className="text-xs font-semibold text-slate-700">
                  Email đã đăng ký <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="verify-email"
                  type="email"
                  placeholder="khoi.tran@example.com"
                  className="h-[42px] rounded-[10px] border-slate-300 text-base"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="verify-code" className="text-xs font-semibold text-slate-700">
                  Mã xác minh (6 chữ số) <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="verify-code"
                  inputMode="numeric"
                  maxLength={6}
                  placeholder="123456"
                  className="h-[42px] rounded-[10px] border-slate-300 text-center font-mono text-lg tracking-[0.4em]"
                  value={code}
                  onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
                />
              </div>

              <Button
                type="submit"
                disabled={submitting}
                className="h-12 w-full rounded-[10px] bg-blue-600 text-sm font-semibold hover:bg-blue-700"
              >
                {submitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Xác minh email
              </Button>

              <Button
                type="button"
                variant="outline"
                disabled={resending || cooldown > 0}
                onClick={handleResend}
                className="h-11 w-full rounded-[10px] text-sm font-semibold"
              >
                {resending && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                {cooldown > 0 ? `Gửi lại mã sau ${cooldown}s` : 'Gửi lại mã xác minh'}
              </Button>
            </form>
          </div>

          <p className="mt-5 text-center text-[13px] font-semibold text-blue-600">
            <Link to="/login" className="hover:underline">
              Đã xác minh? Đăng nhập
            </Link>
          </p>
        </main>
      </div>
    </div>
  );
}
