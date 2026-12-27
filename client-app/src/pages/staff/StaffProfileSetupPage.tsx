import { useEffect, useState } from 'react';
import type { ChangeEvent, FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { Loader2, Upload } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { staffApi } from '@/services/staffApi';
import type { StaffProfileData } from '@/services/staffApi';
import { authApi } from '@/services/authApi';
import { addressApi } from '@/services/addressApi';
import type { ServiceZoneItem } from '@/services/addressApi';
import { consentApi } from '@/services/consentApi';
import { compressImage, formatFileSize, revokePreviewUrl } from '@/lib/imageCompressor';
import type { CompressedImageResult } from '@/lib/imageCompressor';
import { useAuth } from '@/hooks/useAuth';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Checkbox } from '@/components/ui/checkbox';

const DEVICE_OPTIONS = [
  { value: 'TV', label: 'Tivi' },
  { value: 'AIR_CONDITIONER', label: 'Điều hòa' },
  { value: 'WASHING_MACHINE', label: 'Máy giặt' },
  { value: 'FRIDGE', label: 'Tủ lạnh' },
  { value: 'ROLLING_DOOR', label: 'Cửa cuốn' },
];

const SELF_SELECTABLE_LEVELS = [
  { value: 'LEVEL_1', label: 'LEVEL_1 (Cơ bản)' },
  { value: 'LEVEL_2', label: 'LEVEL_2 (Chuyên sâu)' },
];

const ADMIN_ONLY_LEVEL = { value: 'LEVEL_3', label: 'LEVEL_3 (Trưởng nhóm - do Admin duyệt)' };

const FIELD_LABEL_CLASS = 'text-xs font-semibold text-slate-700';
const FIELD_INPUT_CLASS = 'h-11 rounded-xl border-slate-300 text-base';

function extractError(err: unknown, fallback: string) {
  if (axios.isAxiosError(err)) {
    return err.response?.data?.message || fallback;
  }
  return err instanceof Error ? err.message : fallback;
}

export function StaffProfileSetupPage() {
  const navigate = useNavigate();
  const { logout } = useAuth();

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [profile, setProfile] = useState<StaffProfileData | null>(null);
  const [zones, setZones] = useState<ServiceZoneItem[]>([]);

  const [consentActive, setConsentActive] = useState(false);
  const [consentChecked, setConsentChecked] = useState(false);

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [emailVerified, setEmailVerified] = useState(false);
  const [verifyCode, setVerifyCode] = useState('');
  const [verifyingEmail, setVerifyingEmail] = useState(false);
  const [sendingCode, setSendingCode] = useState(false);
  const [level, setLevel] = useState('LEVEL_1');
  const [specialties, setSpecialties] = useState<string[]>([]);
  const [zoneIds, setZoneIds] = useState<number[]>([]);

  const [cccdNumber, setCccdNumber] = useState('');
  const [frontImage, setFrontImage] = useState<CompressedImageResult | null>(null);
  const [backImage, setBackImage] = useState<CompressedImageResult | null>(null);
  const [compressingSide, setCompressingSide] = useState<'FRONT' | 'BACK' | null>(null);

  // CCCD đã được admin duyệt thì không cần nhập lại số/ảnh; chỉ còn bước xác minh email
  const cccdApproved = profile?.cccdStatus === 'APPROVED';
  const submitLabel = cccdApproved ? 'Lưu thông tin & nhận mã xác minh' : 'Gửi hồ sơ & CCCD';

  useEffect(() => {
    let cancelled = false;
    Promise.all([staffApi.getMyProfile(), addressApi.listServiceZones(), consentApi.listMine(true)])
      .then(([p, zs, consents]) => {
        if (cancelled) return;
        setProfile(p);
        setZones(zs);
        setConsentActive(consents.some((c) => c.consentType === 'CCCD' && !c.revokedAt));
        setFullName(p.fullName || '');
        setEmail(p.email || '');
        setEmailVerified(Boolean(p.emailVerified));
        setLevel(p.level || 'LEVEL_1');
        setSpecialties(p.specialties || []);
        setZoneIds((p.serviceZones || []).map((z) => z.id));
        if (p.profileCompleted) {
          navigate('/staff', { replace: true });
        }
      })
      .catch(() => {
        if (!cancelled) toast.error('Không tải được hồ sơ kỹ thuật viên');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [navigate]);

  // Thu hồi blob URL của ảnh CCCD khi đổi ảnh hoặc rời trang.
  useEffect(() => {
    const url = frontImage?.previewUrl;
    return () => revokePreviewUrl(url);
  }, [frontImage?.previewUrl]);

  useEffect(() => {
    const url = backImage?.previewUrl;
    return () => revokePreviewUrl(url);
  }, [backImage?.previewUrl]);

  const toggleSpecialty = (value: string) => {
    setSpecialties((prev) =>
      prev.includes(value) ? prev.filter((v) => v !== value) : [...prev, value]
    );
  };

  const toggleZone = (id: number) => {
    setZoneIds((prev) => (prev.includes(id) ? prev.filter((v) => v !== id) : [...prev, id]));
  };

  const handlePickPhoto = async (side: 'FRONT' | 'BACK', e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      toast.error('Vui lòng chọn ảnh JPG/PNG');
      e.target.value = '';
      return;
    }
    setCompressingSide(side);
    try {
      const res = await compressImage(file);
      if (side === 'FRONT') setFrontImage(res);
      else setBackImage(res);
      toast.success(
        `Đã nén ảnh ${side === 'FRONT' ? 'mặt trước' : 'mặt sau'} ${res.width}×${res.height}px (${formatFileSize(res.compressedSizeBytes)})`
      );
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Lỗi nén ảnh');
    } finally {
      setCompressingSide(null);
      e.target.value = '';
    }
  };

  const handleVerifyEmail = async () => {
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      toast.error('Vui lòng nhập email hợp lệ');
      return;
    }
    if (email.trim().toLowerCase() !== (profile?.email || '').trim().toLowerCase()) {
      toast.error(`Vui lòng bấm "${submitLabel}" để lưu email mới trước khi xác minh`);
      return;
    }
    if (!/^\d{6}$/.test(verifyCode.trim())) {
      toast.error('Mã xác minh phải gồm đúng 6 chữ số');
      return;
    }
    setVerifyingEmail(true);
    try {
      await authApi.verifyEmail(email.trim(), verifyCode.trim());
      toast.success('Xác minh email thành công!');
      setVerifyCode('');
      const fresh = await staffApi.getMyProfile();
      setProfile(fresh);
      setEmailVerified(Boolean(fresh.emailVerified));
      if (fresh.profileCompleted) {
        navigate('/staff', { replace: true });
      }
    } catch (err) {
      toast.error(extractError(err, 'Xác minh email thất bại, vui lòng thử lại'));
    } finally {
      setVerifyingEmail(false);
    }
  };

  const handleResendEmailCode = async () => {
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      toast.error('Vui lòng nhập email hợp lệ');
      return;
    }
    if (email.trim().toLowerCase() !== (profile?.email || '').trim().toLowerCase()) {
      toast.error(`Vui lòng bấm "${submitLabel}" để lưu email mới trước khi gửi mã xác minh`);
      return;
    }
    setSendingCode(true);
    try {
      await authApi.resendVerification(email.trim());
      toast.success('Nếu email hợp lệ và chưa xác minh, mã xác minh mới đã được gửi');
    } catch (err) {
      toast.error(extractError(err, 'Không gửi lại được mã xác minh'));
    } finally {
      setSendingCode(false);
    }
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!consentActive && !consentChecked) {
      toast.error('Bạn cần đọc và tick đồng ý xử lý dữ liệu CCCD trước khi nộp hồ sơ');
      return;
    }
    if (fullName.trim().length < 2) {
      toast.error('Vui lòng nhập họ và tên');
      return;
    }
    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      toast.error('Vui lòng nhập email hợp lệ để nhận mã xác minh');
      return;
    }
    if (specialties.length === 0) {
      toast.error('Chọn ít nhất 1 chuyên môn thiết bị');
      return;
    }
    if (zoneIds.length === 0) {
      toast.error('Chọn ít nhất 1 khu vực phục vụ');
      return;
    }
    if (!cccdApproved && !/^\d{12}$/.test(cccdNumber.trim())) {
      toast.error('Số CCCD phải gồm đúng 12 chữ số');
      return;
    }
    if (!cccdApproved && !frontImage && !profile?.hasTempFrontPhoto) {
      toast.error('Vui lòng chụp/tải ảnh CCCD mặt trước');
      return;
    }
    if (!cccdApproved && !backImage && !profile?.hasTempBackPhoto) {
      toast.error('Vui lòng chụp/tải ảnh CCCD mặt sau');
      return;
    }

    const emailChanged =
      email.trim().toLowerCase() !== (profile?.email || '').trim().toLowerCase();

    setSaving(true);
    try {
      if (!consentActive) {
        await consentApi.accept('CCCD');
        setConsentActive(true);
      }
      const updated = await staffApi.updateMyProfile({
        fullName: fullName.trim(),
        email: email.trim(),
        level,
        specialties,
        zoneIds,
      });
      setProfile(updated);
      setEmailVerified(Boolean(updated.emailVerified));
      if (!cccdApproved) {
        await staffApi.submitMyCccd(cccdNumber.trim());
        if (frontImage) await staffApi.uploadMyCccdPhoto('FRONT', frontImage.file);
        if (backImage) await staffApi.uploadMyCccdPhoto('BACK', backImage.file);
      }

      if (!updated.emailVerified) {
        const fresh = await staffApi.getMyProfile();
        setProfile(fresh);
        setEmailVerified(Boolean(fresh.emailVerified));
        toast.success(
          emailChanged
            ? `Đã lưu hồ sơ. Mã xác minh đã gửi tới ${updated.email || email.trim()} — nhập mã để hoàn tất hồ sơ.`
            : 'Đã lưu hồ sơ. Nếu chưa nhận được mã (hoặc mã đã hết hạn), bấm "Gửi lại mã xác minh" để nhận mã mới.'
        );
        return;
      }
      toast.success(
        cccdApproved
          ? 'Đã lưu thông tin cá nhân.'
          : 'Đã gửi hồ sơ cá nhân & CCCD (mã hóa). Chờ quản trị viên duyệt CCCD.'
      );
      navigate('/staff', { replace: true });
    } catch (err) {
      toast.error(extractError(err, 'Không gửi được hồ sơ, vui lòng thử lại'));
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-[100dvh] items-center justify-center bg-slate-50 text-sm text-slate-500">
        <Loader2 className="mr-2 h-4 w-4 animate-spin" />
        Đang tải hồ sơ...
      </div>
    );
  }

  const emailMatchesSaved =
    email.trim().toLowerCase() === (profile?.email || '').trim().toLowerCase();

  return (
    <div className="min-h-[100dvh] bg-slate-100 sm:px-4 sm:py-6">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[480px] flex-col bg-slate-50 shadow-sm sm:min-h-0 sm:rounded-[28px] sm:border sm:border-slate-200/80 sm:shadow-xl">
        <MobileHeader
          title="Hoàn thiện hồ sơ"
          subtitle={
            profile?.staffCode ? `Mã thợ: ${profile.staffCode} · SĐT: ${profile.phoneNumber}` : undefined
          }
          right={
            <button
              type="button"
              onClick={() => void logout(false)}
              className="rounded-lg px-2.5 py-1.5 text-xs font-semibold text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-800"
            >
              Đăng xuất
            </button>
          }
        />

        <main className="flex-1 space-y-4 px-4 pt-4 pb-10">
          {cccdApproved ? (
            <div className="rounded-2xl border border-green-200 bg-green-50 px-4 py-3 text-xs leading-relaxed text-green-800">
              CCCD của bạn đã được quản trị viên duyệt. Hãy xác minh email ở mục 2 (bấm “Gửi lại mã
              xác minh” nếu mã cũ đã hết hạn) để hoàn tất hồ sơ và vào giao diện làm việc.
            </div>
          ) : (
            <div className="rounded-2xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs leading-relaxed text-amber-800">
              Tài khoản do quản trị viên cấp chỉ gồm SĐT + mật khẩu tạm. Bạn cần tự khai thông tin
              cá nhân và CCCD để quản trị viên duyệt trước khi có thể mở ca trực.
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            {/* 1. Consent CCCD */}
            <section className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] sm:p-5">
              <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-blue-50 text-xs font-bold text-blue-700">
                  1
                </span>
                Đồng ý xử lý dữ liệu CCCD
              </h2>
              {consentActive ? (
                <p className="mt-3 rounded-xl bg-green-50 px-3.5 py-2.5 text-xs font-medium text-green-700">
                  Bạn đã đồng ý chính sách xử lý dữ liệu CCCD (đã ghi nhận policy_version, accepted_at).
                </p>
              ) : (
                <div className="mt-3 space-y-3 text-xs leading-relaxed text-slate-600">
                  <p>
                    Số CCCD của bạn được mã hóa AES-256-GCM và băm HMAC-SHA256; hệ thống chỉ hiển thị dạng
                    che. Ảnh CCCD được lưu tạm ở vùng mã hóa riêng và tự xóa sau khi duyệt/từ chối hoặc tối
                    đa 7 ngày. Bạn có thể thu hồi đồng ý bất cứ lúc nào.
                  </p>
                  <div className="flex items-start gap-2.5 rounded-xl border border-slate-200 bg-slate-50 px-3 py-3">
                    <Checkbox
                      id="consent-cccd"
                      checked={consentChecked}
                      onCheckedChange={(v) => setConsentChecked(v === true)}
                      className="mt-0.5 h-[18px] w-[18px] rounded-md border-slate-300 data-checked:border-blue-600 data-checked:bg-blue-600"
                    />
                    <Label htmlFor="consent-cccd" className="cursor-pointer text-xs leading-relaxed font-medium text-slate-700">
                      Tôi đồng ý xử lý số CCCD và ảnh CCCD theo chính sách bảo mật dữ liệu cá nhân (Luật
                      91/2025/QH15 &amp; NĐ 356/2025/NĐ-CP).
                    </Label>
                  </div>
                </div>
              )}
            </section>

            {/* 2. Thông tin cá nhân & chuyên môn */}
            <section className="space-y-4 rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] sm:p-5">
              <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-blue-50 text-xs font-bold text-blue-700">
                  2
                </span>
                Thông tin cá nhân &amp; chuyên môn
              </h2>

              <div className="space-y-1.5">
                <Label htmlFor="staff-fullname" className={FIELD_LABEL_CLASS}>
                  Họ và tên <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="staff-fullname"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  placeholder="Nguyễn Văn A"
                  autoComplete="name"
                  className={FIELD_INPUT_CLASS}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="staff-email" className={FIELD_LABEL_CLASS}>
                  Email <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="staff-email"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="tho@example.com"
                  autoComplete="email"
                  className={FIELD_INPUT_CLASS}
                />
                {emailVerified ? (
                  <p className="rounded-xl bg-green-50 px-3 py-2.5 text-xs font-medium text-green-700">
                    Email đã được xác minh.
                  </p>
                ) : (
                  <div className="space-y-2.5 rounded-xl border border-amber-200 bg-amber-50 p-3">
                    <p className="text-xs leading-relaxed text-amber-800">
                      {!emailMatchesSaved
                        ? `Email đã thay đổi. Bấm "${submitLabel}" để lưu email và nhận mã xác minh mới tại hộp thư này.`
                        : cccdApproved
                          ? 'Email chưa xác minh. Bấm "Gửi lại mã xác minh" để nhận mã 6 chữ số hiệu lực 10 phút tại hộp thư này. Hồ sơ chỉ hoàn tất sau khi email được xác minh.'
                          : 'Email chưa xác minh. Gửi hồ sơ (hoặc bấm gửi lại mã) để nhận mã 6 chữ số hiệu lực 10 phút tại hộp thư này. Hồ sơ chỉ hoàn tất sau khi email được xác minh.'}
                    </p>
                    <div className="flex gap-2">
                      <Input
                        id="staff-email-code"
                        inputMode="numeric"
                        autoComplete="one-time-code"
                        maxLength={6}
                        placeholder="Mã 6 số"
                        className="h-11 flex-1 rounded-xl border-amber-200 bg-white text-center font-mono text-base tracking-[0.25em]"
                        value={verifyCode}
                        onChange={(e) => setVerifyCode(e.target.value.replace(/\D/g, ''))}
                      />
                      <Button
                        type="button"
                        disabled={verifyingEmail || !emailMatchesSaved}
                        onClick={() => void handleVerifyEmail()}
                        className="h-11 shrink-0 rounded-xl bg-blue-600 px-4 text-xs font-semibold text-white hover:bg-blue-700"
                      >
                        {verifyingEmail && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
                        Xác minh
                      </Button>
                    </div>
                    <button
                      type="button"
                      disabled={sendingCode || !emailMatchesSaved}
                      onClick={() => void handleResendEmailCode()}
                      className="text-xs font-semibold text-blue-700 hover:underline disabled:opacity-60"
                    >
                      {sendingCode ? 'Đang gửi lại mã...' : 'Gửi lại mã xác minh'}
                    </button>
                  </div>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="staff-level" className={FIELD_LABEL_CLASS}>
                  Cấp bậc
                </Label>
                <select
                  id="staff-level"
                  value={level}
                  onChange={(e) => setLevel(e.target.value)}
                  className="h-11 w-full rounded-xl border border-slate-300 bg-white px-3 text-base text-slate-900 outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                >
                  {SELF_SELECTABLE_LEVELS.map((l) => (
                    <option key={l.value} value={l.value}>
                      {l.label}
                    </option>
                  ))}
                  {profile?.level === 'LEVEL_3' && (
                    <option value={ADMIN_ONLY_LEVEL.value} disabled={level !== ADMIN_ONLY_LEVEL.value}>
                      {ADMIN_ONLY_LEVEL.label}
                    </option>
                  )}
                </select>
                <p className="text-xs leading-relaxed text-slate-500">
                  Kỹ thuật viên chỉ tự chọn LEVEL_1 hoặc LEVEL_2. Cấp LEVEL_3 (Trưởng nhóm) do quản trị
                  viên phân cấp.
                </p>
              </div>

              <div className="space-y-2">
                <Label className={FIELD_LABEL_CLASS}>Chuyên môn thiết bị *</Label>
                <div className="grid grid-cols-2 gap-2">
                  {DEVICE_OPTIONS.map((d) => {
                    const checked = specialties.includes(d.value);
                    const inputId = `spec-${d.value}`;
                    return (
                      <div
                        key={d.value}
                        className={`flex items-center gap-2.5 rounded-xl border px-3 py-2.5 transition-colors ${
                          checked
                            ? 'border-blue-200 bg-blue-50/60'
                            : 'border-slate-200 bg-white'
                        }`}
                      >
                        <Checkbox
                          id={inputId}
                          checked={checked}
                          onCheckedChange={() => toggleSpecialty(d.value)}
                          className="h-[18px] w-[18px] rounded-md border-slate-300 data-checked:border-blue-600 data-checked:bg-blue-600"
                        />
                        <Label
                          htmlFor={inputId}
                          className="cursor-pointer text-sm font-medium text-slate-700"
                        >
                          {d.label}
                        </Label>
                      </div>
                    );
                  })}
                </div>
              </div>

              <div className="space-y-2">
                <Label className={FIELD_LABEL_CLASS}>Khu vực phục vụ *</Label>
                <div className="flex flex-wrap gap-2">
                  {zones.map((z) => {
                    const selected = zoneIds.includes(z.id);
                    return (
                      <button
                        key={z.id}
                        type="button"
                        aria-pressed={selected}
                        onClick={() => toggleZone(z.id)}
                        className={`rounded-full border px-3 py-1.5 text-xs font-medium transition-colors ${
                          selected
                            ? 'border-blue-300 bg-blue-50 text-blue-700'
                            : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                        }`}
                      >
                        {z.name}
                      </button>
                    );
                  })}
                </div>
              </div>
            </section>

            {/* 3. CCCD */}
            <section className="space-y-4 rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] sm:p-5">
              <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-blue-50 text-xs font-bold text-blue-700">
                  3
                </span>
                CCCD (mã hóa &amp; ảnh tạm)
              </h2>

              {cccdApproved ? (
                <div className="space-y-2">
                  <p className="rounded-xl bg-green-50 px-3.5 py-2.5 text-xs leading-relaxed font-medium text-green-700">
                    CCCD đã được quản trị viên duyệt
                    {profile?.cccdMasked ? ` (số đã lưu: ${profile.cccdMasked})` : ''}. Bạn không cần
                    nhập lại số CCCD hoặc tải lại ảnh.
                  </p>
                  {!emailVerified && (
                    <p className="text-xs leading-relaxed text-slate-500">
                      Chỉ còn bước xác minh email ở mục 2 để vào giao diện làm việc.
                    </p>
                  )}
                </div>
              ) : (
                <>
                  {profile?.cccdStatus === 'REJECTED' && (
                    <p className="rounded-xl bg-red-50 px-3.5 py-2.5 text-xs leading-relaxed text-red-700">
                      CCCD trước đó bị từ chối. Vui lòng kiểm tra lại số CCCD/ảnh và gửi lại.
                    </p>
                  )}

                  <div className="space-y-1.5">
                    <Label htmlFor="staff-cccd" className={FIELD_LABEL_CLASS}>
                      Số CCCD (12 chữ số) <span className="text-red-500">*</span>
                    </Label>
                    <Input
                      id="staff-cccd"
                      inputMode="numeric"
                      maxLength={12}
                      value={cccdNumber}
                      onChange={(e) => setCccdNumber(e.target.value.replace(/\D/g, ''))}
                      placeholder="001200012345"
                      className={`${FIELD_INPUT_CLASS} font-mono tracking-wider`}
                    />
                    {profile?.cccdMasked && (
                      <p className="text-xs text-slate-500">
                        Số đã lưu (che): <span className="font-mono">{profile.cccdMasked}</span>
                      </p>
                    )}
                  </div>

                  <div className="grid grid-cols-2 gap-3">
                    {(['FRONT', 'BACK'] as const).map((side) => {
                      const img = side === 'FRONT' ? frontImage : backImage;
                      const hasTemp = side === 'FRONT' ? profile?.hasTempFrontPhoto : profile?.hasTempBackPhoto;
                      const sideLabel = side === 'FRONT' ? 'mặt trước' : 'mặt sau';
                      return (
                        <div key={side} className="space-y-1.5">
                          <Label className={FIELD_LABEL_CLASS}>
                            Ảnh {sideLabel} <span className="text-red-500">*</span>
                          </Label>
                          <label
                            className={`relative flex h-28 cursor-pointer items-center justify-center overflow-hidden rounded-2xl border border-dashed bg-slate-50 transition-colors hover:border-blue-400 ${
                              img ? 'border-blue-300' : 'border-slate-300'
                            }`}
                          >
                            {compressingSide === side ? (
                              <Loader2 className="h-5 w-5 animate-spin text-slate-400" />
                            ) : img?.previewUrl ? (
                              <>
                                <img
                                  src={img.previewUrl}
                                  alt={`CCCD ${sideLabel}`}
                                  className="h-full w-full object-cover"
                                />
                                <span className="absolute right-1.5 bottom-1.5 rounded-md bg-slate-900/70 px-1.5 py-0.5 text-[11px] font-medium text-white">
                                  Đổi ảnh
                                </span>
                              </>
                            ) : (
                              <span className="flex flex-col items-center gap-1.5 px-2 text-center text-xs text-slate-500">
                                <Upload className="h-5 w-5 text-slate-400" />
                                {hasTemp ? 'Đã tải ảnh — chọn để thay' : 'Chọn ảnh'}
                              </span>
                            )}
                            <input
                              type="file"
                              accept="image/*"
                              className="sr-only"
                              disabled={compressingSide !== null}
                              onChange={(e) => void handlePickPhoto(side, e)}
                            />
                          </label>
                          {img ? (
                            <p className="text-xs font-medium text-green-700">
                              Đã nén {img.width}×{img.height}px ({formatFileSize(img.compressedSizeBytes)})
                            </p>
                          ) : hasTemp ? (
                            <p className="text-xs text-slate-500">Đã có ảnh tạm trên hệ thống</p>
                          ) : (
                            <p className="text-xs text-slate-400">Tự nén cạnh dài ≤ 1600px</p>
                          )}
                        </div>
                      );
                    })}
                  </div>
                </>
              )}
            </section>

            <Button
              type="submit"
              disabled={saving}
              className="h-11 w-full rounded-xl bg-blue-600 text-sm font-semibold text-white hover:bg-blue-700"
            >
              {saving && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              {submitLabel}
            </Button>
          </form>
        </main>
      </div>
    </div>
  );
}
