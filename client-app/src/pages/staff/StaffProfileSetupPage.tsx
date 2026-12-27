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
import { compressImage, formatFileSize } from '@/lib/imageCompressor';
import type { CompressedImageResult } from '@/lib/imageCompressor';
import { useAuth } from '@/contexts/AuthContext';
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

  useEffect(() => {
    Promise.all([staffApi.getMyProfile(), addressApi.listServiceZones(), consentApi.listMine(true)])
      .then(([p, zs, consents]) => {
        setProfile(p);
        setZones(zs);
        setConsentActive(consents.some((c) => c.consentType === 'CCCD' && !c.revokedAt));
        setFullName(p.fullName || '');
        setEmail(p.email || '');
        setEmailVerified(Boolean(p.emailVerified));
        setLevel(p.level || 'LEVEL_1');
        setSpecialties(p.specialties || []);
        setZoneIds((p.serviceZones || []).map((z) => z.id));
        if (p.profileCompleted && p.cccdStatus === 'APPROVED') {
          navigate('/staff', { replace: true });
        }
      })
      .catch(() => toast.error('Không tải được hồ sơ kỹ thuật viên'))
      .finally(() => setLoading(false));
  }, [navigate]);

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
      const res = await compressImage(file, 1600, 0.82);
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
      toast.error('Vui lòng bấm "Gửi hồ sơ & CCCD" để lưu email mới trước khi xác minh');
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
      toast.error('Vui lòng bấm "Gửi hồ sơ & CCCD" để lưu email mới trước khi gửi mã xác minh');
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
    if (!/^\d{12}$/.test(cccdNumber.trim())) {
      toast.error('Số CCCD phải gồm đúng 12 chữ số');
      return;
    }
    if (!frontImage && !profile?.hasTempFrontPhoto) {
      toast.error('Vui lòng chụp/tải ảnh CCCD mặt trước');
      return;
    }
    if (!backImage && !profile?.hasTempBackPhoto) {
      toast.error('Vui lòng chụp/tải ảnh CCCD mặt sau');
      return;
    }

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
      await staffApi.submitMyCccd(cccdNumber.trim());
      if (frontImage) await staffApi.uploadMyCccdPhoto('FRONT', frontImage.file);
      if (backImage) await staffApi.uploadMyCccdPhoto('BACK', backImage.file);

      if (!updated.emailVerified) {
        const fresh = await staffApi.getMyProfile();
        setProfile(fresh);
        setEmailVerified(Boolean(fresh.emailVerified));
        toast.success(
          `Đã gửi hồ sơ & CCCD. Mã xác minh đã gửi tới ${updated.email || email.trim()} — nhập mã để hoàn tất hồ sơ.`
        );
        return;
      }
      toast.success('Đã gửi hồ sơ cá nhân & CCCD (mã hóa). Chờ quản trị viên duyệt CCCD.');
      navigate('/staff', { replace: true });
    } catch (err) {
      toast.error(extractError(err, 'Không gửi được hồ sơ, vui lòng thử lại'));
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-[100dvh] items-center justify-center text-sm text-slate-500">
        <Loader2 className="mr-2 h-4 w-4 animate-spin" />
        Đang tải hồ sơ...
      </div>
    );
  }

  return (
    <div className="min-h-[100dvh] bg-slate-200/70">
      <div className="mx-auto flex min-h-[100dvh] w-full max-w-[520px] flex-col bg-slate-50 shadow-sm">
        <header className="sticky top-0 z-20 flex h-14 items-center justify-between border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
          <div>
            <h1 className="text-base font-bold text-slate-900">Hoàn thiện hồ sơ kỹ thuật viên</h1>
            {profile?.staffCode && (
              <p className="text-[11px] text-slate-500">
                Mã thợ: {profile.staffCode} · SĐT: {profile.phoneNumber}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={() => logout(false)}
            className="text-xs font-semibold text-slate-500 hover:text-slate-800"
          >
            Đăng xuất
          </button>
        </header>

        <main className="flex-1 space-y-4 px-4 pt-4 pb-10">
          <div className="rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-[12px] text-amber-800">
            Tài khoản được cấp bởi quản trị viên chỉ gồm SĐT + mật khẩu tạm. Bạn cần tự khai thông tin cá
            nhân và CCCD để quản trị viên duyệt trước khi có thể mở ca trực.
          </div>

          <form onSubmit={handleSubmit} className="space-y-4">
            {/* 1. Consent CCCD */}
            <section className="rounded-2xl border border-slate-200 bg-white p-4">
              <h2 className="text-sm font-bold text-slate-900">1. Đồng ý xử lý dữ liệu CCCD</h2>
              {consentActive ? (
                <p className="mt-2 rounded-lg bg-green-50 px-3 py-2 text-xs font-semibold text-green-700">
                  Bạn đã đồng ý chính sách xử lý dữ liệu CCCD (đã ghi nhận policy_version, accepted_at).
                </p>
              ) : (
                <div className="mt-2 space-y-2 text-[12px] leading-relaxed text-slate-600">
                  <p>
                    Số CCCD của bạn được mã hóa AES-256-GCM và băm HMAC-SHA256; hệ thống chỉ hiển thị dạng
                    che. Ảnh CCCD được lưu tạm ở vùng mã hóa riêng và tự xóa sau khi duyệt/từ chối hoặc tối
                    đa 7 ngày. Bạn có thể thu hồi đồng ý bất cứ lúc nào.
                  </p>
                  <div className="flex items-start gap-2.5 rounded-lg border border-slate-200 p-3">
                    <Checkbox
                      id="consent-cccd"
                      checked={consentChecked}
                      onCheckedChange={(v) => setConsentChecked(v === true)}
                    />
                    <Label htmlFor="consent-cccd" className="text-xs font-medium text-slate-700">
                      Tôi đồng ý xử lý số CCCD và ảnh CCCD theo chính sách bảo mật dữ liệu cá nhân (Luật
                      91/2025/QH15 &amp; NĐ 356/2025/NĐ-CP).
                    </Label>
                  </div>
                </div>
              )}
            </section>

            {/* 2. Thông tin cá nhân & chuyên môn */}
            <section className="space-y-3 rounded-2xl border border-slate-200 bg-white p-4">
              <h2 className="text-sm font-bold text-slate-900">2. Thông tin cá nhân &amp; chuyên môn</h2>

              <div className="space-y-1">
                <Label htmlFor="staff-fullname" className="text-xs font-semibold text-slate-700">
                  Họ và tên *
                </Label>
                <Input
                  id="staff-fullname"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  placeholder="Nguyễn Văn A"
                />
              </div>

              <div className="space-y-1">
                <Label htmlFor="staff-email" className="text-xs font-semibold text-slate-700">
                  Email <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="staff-email"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="tho@example.com"
                />
                {emailVerified ? (
                  <p className="rounded-lg bg-green-50 px-3 py-2 text-[11px] font-semibold text-green-700">
                    Email đã được xác minh.
                  </p>
                ) : (
                  <div className="space-y-2 rounded-lg border border-amber-200 bg-amber-50 p-3">
                    <p className="text-[11px] leading-relaxed text-amber-800">
                      {email.trim().toLowerCase() !== (profile?.email || '').trim().toLowerCase()
                        ? 'Email đã thay đổi. Bấm "Gửi hồ sơ & CCCD" để lưu email và nhận mã xác minh mới tại hộp thư này.'
                        : 'Email chưa xác minh. Gửi hồ sơ (hoặc bấm gửi lại mã) để nhận mã 6 chữ số hiệu lực 10 phút tại hộp thư này. Hồ sơ chỉ hoàn tất sau khi email được xác minh.'}
                    </p>
                    <div className="flex gap-2">
                      <Input
                        id="staff-email-code"
                        inputMode="numeric"
                        maxLength={6}
                        placeholder="Mã 6 số"
                        className="h-9 flex-1 bg-white text-center font-mono text-sm tracking-[0.3em]"
                        value={verifyCode}
                        onChange={(e) => setVerifyCode(e.target.value.replace(/\D/g, ''))}
                      />
                      <Button
                        type="button"
                        disabled={
                          verifyingEmail ||
                          email.trim().toLowerCase() !== (profile?.email || '').trim().toLowerCase()
                        }
                        onClick={handleVerifyEmail}
                        className="h-9 rounded-lg bg-blue-600 px-3 text-xs font-semibold hover:bg-blue-700"
                      >
                        {verifyingEmail && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
                        Xác minh
                      </Button>
                    </div>
                    <button
                      type="button"
                      disabled={
                        sendingCode ||
                        email.trim().toLowerCase() !== (profile?.email || '').trim().toLowerCase()
                      }
                      onClick={handleResendEmailCode}
                      className="text-[11px] font-semibold text-blue-600 hover:underline disabled:opacity-60"
                    >
                      {sendingCode ? 'Đang gửi lại mã...' : 'Gửi lại mã xác minh'}
                    </button>
                  </div>
                )}
              </div>

              <div className="space-y-1">
                <Label htmlFor="staff-level" className="text-xs font-semibold text-slate-700">
                  Cấp bậc
                </Label>
                <select
                  id="staff-level"
                  value={level}
                  onChange={(e) => setLevel(e.target.value)}
                  className="h-9 w-full rounded-md border border-slate-200 bg-white px-3 text-xs"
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
                <p className="text-[11px] text-slate-500">
                  Kỹ thuật viên chỉ tự chọn LEVEL_1 hoặc LEVEL_2. Cấp LEVEL_3 (Trưởng nhóm) do quản trị
                  viên phân cấp.
                </p>
              </div>

              <div className="space-y-1.5">
                <Label className="text-xs font-semibold text-slate-700">Chuyên môn thiết bị *</Label>
                <div className="grid grid-cols-2 gap-2">
                  {DEVICE_OPTIONS.map((d) => (
                    <label
                      key={d.value}
                      className="flex items-center gap-2 rounded-lg border border-slate-200 px-2.5 py-2 text-xs text-slate-700"
                    >
                      <Checkbox
                        checked={specialties.includes(d.value)}
                        onCheckedChange={() => toggleSpecialty(d.value)}
                      />
                      {d.label}
                    </label>
                  ))}
                </div>
              </div>

              <div className="space-y-1.5">
                <Label className="text-xs font-semibold text-slate-700">Khu vực phục vụ *</Label>
                <div className="flex flex-wrap gap-2">
                  {zones.map((z) => (
                    <button
                      key={z.id}
                      type="button"
                      onClick={() => toggleZone(z.id)}
                      className={`rounded-full border px-3 py-1 text-[11px] font-semibold ${
                        zoneIds.includes(z.id)
                          ? 'border-blue-300 bg-blue-50 text-blue-700'
                          : 'border-slate-200 bg-white text-slate-600'
                      }`}
                    >
                      {z.name}
                    </button>
                  ))}
                </div>
              </div>
            </section>

            {/* 3. CCCD */}
            <section className="space-y-3 rounded-2xl border border-slate-200 bg-white p-4">
              <h2 className="text-sm font-bold text-slate-900">3. CCCD (mã hóa &amp; ảnh tạm)</h2>

              {profile?.cccdStatus === 'REJECTED' && (
                <p className="rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">
                  CCCD trước đó bị từ chối. Vui lòng kiểm tra lại số CCCD/ảnh và gửi lại.
                </p>
              )}

              <div className="space-y-1">
                <Label htmlFor="staff-cccd" className="text-xs font-semibold text-slate-700">
                  Số CCCD (12 chữ số) *
                </Label>
                <Input
                  id="staff-cccd"
                  inputMode="numeric"
                  maxLength={12}
                  value={cccdNumber}
                  onChange={(e) => setCccdNumber(e.target.value.replace(/\D/g, ''))}
                  placeholder="001200012345"
                />
                {profile?.cccdMasked && (
                  <p className="text-[11px] text-slate-500">
                    Số đã lưu (che): <span className="font-mono">{profile.cccdMasked}</span>
                  </p>
                )}
              </div>

              <div className="grid grid-cols-2 gap-3">
                {(['FRONT', 'BACK'] as const).map((side) => {
                  const img = side === 'FRONT' ? frontImage : backImage;
                  const hasTemp = side === 'FRONT' ? profile?.hasTempFrontPhoto : profile?.hasTempBackPhoto;
                  return (
                    <div key={side} className="space-y-1.5">
                      <Label className="text-xs font-semibold text-slate-700">
                        Ảnh {side === 'FRONT' ? 'mặt trước' : 'mặt sau'} *
                      </Label>
                      <label className="relative flex h-24 cursor-pointer items-center justify-center overflow-hidden rounded-xl border border-dashed border-slate-300 bg-slate-50 text-center text-[11px] text-slate-500">
                        {compressingSide === side ? (
                          <Loader2 className="h-4 w-4 animate-spin" />
                        ) : img?.previewUrl ? (
                          <img src={img.previewUrl} alt={side} className="h-full w-full object-cover" />
                        ) : (
                          <span className="flex flex-col items-center gap-1">
                            <Upload className="h-4 w-4" />
                            {hasTemp ? 'Đã tải ảnh — chọn để thay' : 'Chọn ảnh'}
                          </span>
                        )}
                        <input
                          type="file"
                          accept="image/*"
                          className="hidden"
                          onChange={(e) => handlePickPhoto(side, e)}
                        />
                      </label>
                      {img && (
                        <p className="text-[10px] text-green-700">
                          Đã nén {img.width}×{img.height}px ({formatFileSize(img.compressedSizeBytes)})
                        </p>
                      )}
                    </div>
                  );
                })}
              </div>
            </section>

            <Button
              type="submit"
              disabled={saving}
              className="h-12 w-full rounded-[10px] bg-blue-600 text-sm font-semibold hover:bg-blue-700"
            >
              {saving && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Gửi hồ sơ &amp; CCCD
            </Button>
          </form>
        </main>
      </div>
    </div>
  );
}
