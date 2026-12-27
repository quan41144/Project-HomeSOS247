import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Loader2, MailCheck } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { authApi } from '@/services/authApi';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

const FIELD_LABEL_CLASS = 'text-xs font-semibold text-slate-700';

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
    <div className="min-h-[100dvh] bg-slate-100 sm:px-4 sm:py-6">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col bg-slate-50 shadow-sm sm:min-h-0 sm:rounded-[28px] sm:border sm:border-slate-200/80 sm:shadow-xl">
        <MobileHeader backTo="/login" backLabel="Quay lại đăng nhập" title="Xác minh email" />

        <main className="flex-1 px-4 pt-5 pb-8">
          <div className="mb-4 flex items-start gap-3 rounded-2xl border border-blue-200 bg-blue-50 p-4 text-sm text-blue-800">
            <MailCheck className="mt-0.5 h-5 w-5 shrink-0" />
            <p className="leading-relaxed">
              Chúng tôi đã gửi mã xác minh gồm 6 chữ số (hiệu lực 10 phút) tới email bạn dùng để đăng ký.
              Mỗi tài khoản cần xác minh email thay cho SMS OTP trước khi đăng nhập.
            </p>
          </div>

          <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm sm:p-5">
            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <Label htmlFor="verify-email" className={FIELD_LABEL_CLASS}>
                  Email đã đăng ký <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="verify-email"
                  type="email"
                  placeholder="khoi.tran@example.com"
                  autoComplete="email"
                  className="h-11 rounded-xl border-slate-300 text-base"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="verify-code" className={FIELD_LABEL_CLASS}>
                  Mã xác minh (6 chữ số) <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="verify-code"
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  maxLength={6}
                  placeholder="123456"
                  className="h-12 rounded-xl border-slate-300 text-center font-mono text-xl tracking-[0.35em]"
                  value={code}
                  onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
                />
              </div>

              <Button
                type="submit"
                disabled={submitting}
                className="h-11 w-full rounded-xl bg-blue-600 text-sm font-semibold text-white hover:bg-blue-700"
              >
                {submitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Xác minh email
              </Button>

              <Button
                type="button"
                variant="outline"
                disabled={resending || cooldown > 0}
                onClick={handleResend}
                className="h-11 w-full rounded-xl border-slate-300 text-sm font-semibold text-slate-700 hover:bg-slate-50"
              >
                {resending && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                {cooldown > 0 ? `Gửi lại mã sau ${cooldown}s` : 'Gửi lại mã xác minh'}
              </Button>
            </form>
          </div>

          <p className="mt-5 text-center text-sm text-slate-500">
            Đã xác minh?{' '}
            <Link to="/login" className="font-semibold text-blue-600 hover:underline">
              Đăng nhập
            </Link>
          </p>
        </main>
      </div>
    </div>
  );
}
