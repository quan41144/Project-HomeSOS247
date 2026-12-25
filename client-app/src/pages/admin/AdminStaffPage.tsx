import { useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import axios from 'axios';
import { CheckCircle2, Loader2, Plus, Search, XCircle } from 'lucide-react';
import { toast } from 'sonner';
import { adminApi } from '@/services/adminApi';
import type { StaffRow } from '@/services/adminApi';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';

function extractError(err: unknown, fallback: string) {
  if (axios.isAxiosError(err)) {
    return err.response?.data?.message || fallback;
  }
  return err instanceof Error ? err.message : fallback;
}

export function AdminStaffPage() {
  const [rows, setRows] = useState<StaffRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [keyword, setKeyword] = useState('');
  const [cccdFilter, setCccdFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');

  // Modal tạo thợ mới
  const [createOpen, setCreateOpen] = useState(false);
  const [creating, setCreating] = useState(false);
  const [form, setForm] = useState({
    fullName: '',
    phoneNumber: '',
    email: '',
    level: 'LEVEL_1',
    cccdNumber: '',
  });

  // Modal duyệt CCCD
  const [reviewTarget, setReviewTarget] = useState<StaffRow | null>(null);
  const [rejectReason, setRejectReason] = useState('');
  const [reviewing, setReviewing] = useState(false);

  // Modal khóa / mở khóa
  const [lockTarget, setLockTarget] = useState<StaffRow | null>(null);
  const [lockReason, setLockReason] = useState('');
  const [lockSubmitting, setLockSubmitting] = useState(false);

  const fetchStaff = async () => {
    setLoading(true);
    try {
      const list = await adminApi.listStaff();
      setRows(list);
    } catch (err) {
      toast.error(extractError(err, 'Không tải được danh sách kỹ thuật viên'));
      setRows([]);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchStaff();
  }, []);

  const filtered = useMemo(() => {
    const q = keyword.trim().toLowerCase();
    return rows.filter((r) => {
      const matchText =
        !q ||
        r.staffCode?.toLowerCase().includes(q) ||
        r.fullName?.toLowerCase().includes(q) ||
        r.phoneNumber?.includes(q);
      const matchCccd = cccdFilter === 'ALL' || r.cccdStatus === cccdFilter;
      const matchStatus = statusFilter === 'ALL' || r.accountStatus === statusFilter;
      return matchText && matchCccd && matchStatus;
    });
  }, [rows, keyword, cccdFilter, statusFilter]);

  const kpi = {
    total: rows.length,
    pendingCccd: rows.filter((r) => r.cccdStatus === 'PENDING').length,
    active: rows.filter((r) => r.accountStatus === 'ACTIVE').length,
    locked: rows.filter((r) => r.accountStatus !== 'ACTIVE').length,
  };

  const handleCreateStaff = async (e: FormEvent) => {
    e.preventDefault();
    if (!form.fullName.trim() || !form.phoneNumber.trim() || !form.cccdNumber.trim()) {
      toast.error('Vui lòng nhập đủ Họ tên, SĐT và Số CCCD');
      return;
    }
    setCreating(true);
    try {
      const res = await adminApi.createStaff({
        fullName: form.fullName.trim(),
        phoneNumber: form.phoneNumber.trim(),
        email: form.email.trim() || undefined,
        level: form.level,
        cccdNumber: form.cccdNumber.trim(),
      });
      toast.success(
        res?.initialPassword
          ? `Đã tạo thợ ${res.staffCode} · Mật khẩu tạm: ${res.initialPassword}`
          : 'Đã tạo tài khoản kỹ thuật viên thành công'
      );
      setCreateOpen(false);
      setForm({ fullName: '', phoneNumber: '', email: '', level: 'LEVEL_1', cccdNumber: '' });
      await fetchStaff();
    } catch (err) {
      toast.error(extractError(err, 'Tạo kỹ thuật viên thất bại'));
    } finally {
      setCreating(false);
    }
  };

  const handleReviewCccd = async (decision: 'APPROVED' | 'REJECTED') => {
    if (!reviewTarget) return;
    if (decision === 'REJECTED' && !rejectReason.trim()) {
      toast.error('Vui lòng nhập lý do từ chối CCCD');
      return;
    }
    setReviewing(true);
    try {
      await adminApi.reviewCccd(reviewTarget.id, decision, rejectReason);
      toast.success(decision === 'APPROVED' ? 'Đã duyệt hồ sơ CCCD' : 'Đã từ chối hồ sơ CCCD');
      setReviewTarget(null);
      setRejectReason('');
      await fetchStaff();
    } catch (err) {
      toast.error(extractError(err, 'Cập nhật trạng thái CCCD thất bại'));
    } finally {
      setReviewing(false);
    }
  };

  const handleToggleLock = async () => {
    if (!lockTarget) return;
    const isActive = lockTarget.accountStatus === 'ACTIVE';
    if (isActive && !lockReason.trim()) {
      toast.error('Vui lòng nhập lý do khóa tài khoản');
      return;
    }
    setLockSubmitting(true);
    try {
      if (isActive) {
        await adminApi.lockStaff(lockTarget.id, lockReason.trim(), false);
        toast.success(`Đã tạm khóa tài khoản ${lockTarget.staffCode}`);
      } else {
        await adminApi.unlockStaff(lockTarget.id);
        toast.success(`Đã mở khóa tài khoản ${lockTarget.staffCode}`);
      }
      setLockTarget(null);
      setLockReason('');
      await fetchStaff();
    } catch (err) {
      toast.error(extractError(err, 'Thao tác khóa/mở khóa thất bại'));
    } finally {
      setLockSubmitting(false);
    }
  };

  return (
    <div className="space-y-5">
      {/* Tiêu đề + nút thêm thợ */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-extrabold text-slate-900">
            Danh sách Kỹ thuật viên &amp; Duyệt CCCD
          </h2>
          <p className="mt-0.5 text-xs text-slate-500">Quản lý hồ sơ nhân sự và trạng thái hoạt động</p>
        </div>
        <Button
          type="button"
          onClick={() => setCreateOpen(true)}
          className="h-10 rounded-lg bg-blue-600 px-4 text-xs font-semibold hover:bg-blue-700"
        >
          <Plus className="mr-1.5 h-4 w-4" />
          Thêm kỹ thuật viên
        </Button>
      </div>

      {/* 4 thẻ KPI */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-xl border border-slate-200 bg-white p-4">
          <p className="text-xs font-medium text-slate-500">Tổng kỹ thuật viên</p>
          <p className="mt-1.5 text-2xl font-extrabold text-slate-900">{kpi.total}</p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-4">
          <p className="text-xs font-medium text-slate-500">Chờ duyệt CCCD</p>
          <p className="mt-1.5 text-2xl font-extrabold text-orange-500">{kpi.pendingCccd}</p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-4">
          <p className="text-xs font-medium text-slate-500">Đang hoạt động</p>
          <p className="mt-1.5 text-2xl font-extrabold text-green-600">{kpi.active}</p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-4">
          <p className="text-xs font-medium text-slate-500">Tài khoản tạm khóa</p>
          <p className="mt-1.5 text-2xl font-extrabold text-red-600">{kpi.locked}</p>
        </div>
      </div>

      {/* Thanh tìm kiếm & bộ lọc */}
      <div className="flex flex-wrap items-center gap-3 rounded-xl border border-slate-200 bg-white p-3">
        <div className="relative min-w-[260px] max-w-sm flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <Input
            placeholder="Tìm theo mã thợ, họ tên hoặc SĐT..."
            className="h-9 pl-9 text-xs"
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
        </div>

        <select
          value={cccdFilter}
          onChange={(e) => setCccdFilter(e.target.value)}
          className="h-9 rounded-lg border border-slate-200 bg-white px-3 text-xs font-medium text-slate-700"
        >
          <option value="ALL">Trạng thái CCCD: Tất cả</option>
          <option value="PENDING">Chờ duyệt</option>
          <option value="APPROVED">Đã duyệt</option>
          <option value="REJECTED">Từ chối</option>
        </select>

        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="h-9 rounded-lg border border-slate-200 bg-white px-3 text-xs font-medium text-slate-700"
        >
          <option value="ALL">Làm việc: Tất cả</option>
          <option value="ACTIVE">Đang hoạt động</option>
          <option value="LOCKED">Tạm khóa</option>
          <option value="TERMINATED">Đã nghỉ việc</option>
        </select>
      </div>

      {/* Bảng nhân sự */}
      <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white">
        <table className="w-full text-left text-xs">
          <thead className="border-b border-slate-200 bg-slate-50 text-[11px] font-bold uppercase text-slate-500">
            <tr>
              <th className="px-4 py-3">Mã thợ</th>
              <th className="px-4 py-3">Họ tên &amp; SĐT</th>
              <th className="px-4 py-3">Cấp bậc</th>
              <th className="px-4 py-3">Số CCCD</th>
              <th className="px-4 py-3">Duyệt CCCD</th>
              <th className="px-4 py-3">Trạng thái</th>
              <th className="px-4 py-3 text-right">Thao tác</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr>
                <td colSpan={7} className="py-10 text-center text-slate-500">
                  <Loader2 className="mr-2 inline h-4 w-4 animate-spin" />
                  Đang tải danh sách kỹ thuật viên...
                </td>
              </tr>
            ) : filtered.length === 0 ? (
              <tr>
                <td colSpan={7} className="py-10 text-center text-slate-500">
                  Không có kỹ thuật viên nào phù hợp.
                </td>
              </tr>
            ) : (
              filtered.map((s) => {
                const isApproved = s.cccdStatus === 'APPROVED';
                const isRejected = s.cccdStatus === 'REJECTED';
                const isActive = s.accountStatus === 'ACTIVE';
                const isTerminated = s.accountStatus === 'TERMINATED';

                return (
                  <tr key={s.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3.5 font-bold text-blue-600">{s.staffCode}</td>
                    <td className="px-4 py-3.5">
                      <p className="font-bold text-slate-900">{s.fullName}</p>
                      <p className="text-[11px] text-slate-500">{s.phoneNumber}</p>
                    </td>
                    <td className="px-4 py-3.5 font-semibold text-slate-600">{s.level}</td>
                    <td className="px-4 py-3.5 font-mono tracking-widest text-slate-700">
                      {s.maskedCccd || '************'}
                    </td>
                    <td className="px-4 py-3.5">
                      {isApproved ? (
                        <span className="rounded-full bg-green-50 px-2.5 py-1 text-[11px] font-semibold text-green-600">
                          Đã duyệt
                        </span>
                      ) : isRejected ? (
                        <span className="rounded-full bg-red-50 px-2.5 py-1 text-[11px] font-semibold text-red-600">
                          Từ chối
                        </span>
                      ) : (
                        <span className="rounded-full bg-amber-50 px-2.5 py-1 text-[11px] font-semibold text-amber-600">
                          Chờ duyệt
                        </span>
                      )}
                    </td>
                    <td className="px-4 py-3.5">
                      {isActive ? (
                        <span className="rounded-full bg-green-50 px-2.5 py-1 text-[11px] font-semibold text-green-600">
                          Hoạt động
                        </span>
                      ) : isTerminated ? (
                        <span className="rounded-full bg-slate-100 px-2.5 py-1 text-[11px] font-semibold text-slate-600">
                          Nghỉ việc
                        </span>
                      ) : (
                        <span className="rounded-full bg-red-50 px-2.5 py-1 text-[11px] font-semibold text-red-600">
                          Tạm khóa
                        </span>
                      )}
                    </td>
                    <td className="px-4 py-3.5 text-right">
                      <div className="inline-flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => {
                            setReviewTarget(s);
                            setRejectReason('');
                          }}
                          className="rounded-lg border border-blue-200 bg-blue-50 px-2.5 py-1 text-[11px] font-semibold text-blue-600 hover:bg-blue-100"
                        >
                          {isApproved ? 'Hồ sơ' : 'Duyệt CCCD'}
                        </button>
                        {!isTerminated && (
                          <button
                            type="button"
                            onClick={() => {
                              setLockTarget(s);
                              setLockReason('');
                            }}
                            className={`rounded-lg border px-2.5 py-1 text-[11px] font-semibold ${
                              isActive
                                ? 'border-red-200 bg-red-50 text-red-600 hover:bg-red-100'
                                : 'border-slate-300 bg-white text-slate-800 hover:bg-slate-100'
                            }`}
                          >
                            {isActive ? 'Khóa' : 'Mở khóa'}
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      {/* Modal 1: Thêm kỹ thuật viên */}
      <Dialog open={createOpen} onOpenChange={setCreateOpen}>
        <DialogContent className="max-w-md rounded-2xl">
          <DialogHeader>
            <DialogTitle>Thêm kỹ thuật viên mới</DialogTitle>
            <DialogDescription>
              Tài khoản mới sẽ yêu cầu đổi mật khẩu ngay lần đăng nhập đầu tiên.
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleCreateStaff} className="space-y-3">
            <div className="space-y-1">
              <Label htmlFor="staff-name">Họ và tên *</Label>
              <Input
                id="staff-name"
                value={form.fullName}
                onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                placeholder="Nguyễn Văn A"
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="staff-phone">Số điện thoại *</Label>
              <Input
                id="staff-phone"
                value={form.phoneNumber}
                onChange={(e) => setForm({ ...form, phoneNumber: e.target.value })}
                placeholder="0912345678"
              />
            </div>
            <div className="space-y-1">
              <Label htmlFor="staff-email">Email</Label>
              <Input
                id="staff-email"
                type="email"
                value={form.email}
                onChange={(e) => setForm({ ...form, email: e.target.value })}
                placeholder="tho@homesos247.vn"
              />
            </div>
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1">
                <Label htmlFor="staff-cccd">Số CCCD (12 số) *</Label>
                <Input
                  id="staff-cccd"
                  value={form.cccdNumber}
                  onChange={(e) => setForm({ ...form, cccdNumber: e.target.value })}
                  placeholder="001200012345"
                />
              </div>
              <div className="space-y-1">
                <Label htmlFor="staff-level">Cấp bậc</Label>
                <select
                  id="staff-level"
                  value={form.level}
                  onChange={(e) => setForm({ ...form, level: e.target.value })}
                  className="h-9 w-full rounded-md border border-slate-200 bg-white px-3 text-xs"
                >
                  <option value="LEVEL_1">LEVEL_1 (Cơ bản)</option>
                  <option value="LEVEL_2">LEVEL_2 (Chuyên sâu)</option>
                  <option value="LEVEL_3">LEVEL_3 (Trưởng nhóm)</option>
                </select>
              </div>
            </div>
            <DialogFooter className="pt-2">
              <Button type="button" variant="outline" onClick={() => setCreateOpen(false)}>
                Hủy
              </Button>
              <Button type="submit" disabled={creating} className="bg-blue-600 hover:bg-blue-700">
                {creating && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Tạo tài khoản
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Modal 2: Duyệt hồ sơ CCCD */}
      <Dialog open={!!reviewTarget} onOpenChange={(open) => !open && setReviewTarget(null)}>
        <DialogContent className="max-w-md rounded-2xl">
          <DialogHeader>
            <DialogTitle>Hồ sơ CCCD · {reviewTarget?.staffCode}</DialogTitle>
            <DialogDescription>
              {reviewTarget?.fullName} — {reviewTarget?.phoneNumber}
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-3 text-xs">
            <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
              <p>
                <span className="text-slate-500">Số CCCD:</span>{' '}
                <strong className="font-mono">{reviewTarget?.maskedCccd || '************'}</strong>
              </p>
              <p className="mt-1">
                <span className="text-slate-500">Trạng thái hiện tại:</span>{' '}
                <strong>{reviewTarget?.cccdStatus}</strong>
              </p>
            </div>
            <div className="space-y-1">
              <Label htmlFor="reject-reason">Lý do từ chối (chỉ cần nhập khi từ chối)</Label>
              <Input
                id="reject-reason"
                value={rejectReason}
                onChange={(e) => setRejectReason(e.target.value)}
                placeholder="Ảnh mờ, thiếu mặt sau..."
              />
            </div>
          </div>
          <DialogFooter className="gap-2">
            <Button
              type="button"
              variant="outline"
              disabled={reviewing}
              onClick={() => handleReviewCccd('REJECTED')}
              className="border-red-200 text-red-600 hover:bg-red-50"
            >
              <XCircle className="mr-1.5 h-4 w-4" />
              Từ chối
            </Button>
            <Button
              type="button"
              disabled={reviewing}
              onClick={() => handleReviewCccd('APPROVED')}
              className="bg-green-600 hover:bg-green-700"
            >
              {reviewing ? (
                <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
              ) : (
                <CheckCircle2 className="mr-1.5 h-4 w-4" />
              )}
              Phê duyệt CCCD
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Modal 3: Khóa / Mở khóa tài khoản */}
      <Dialog open={!!lockTarget} onOpenChange={(open) => !open && setLockTarget(null)}>
        <DialogContent className="max-w-sm rounded-2xl">
          <DialogHeader>
            <DialogTitle>
              {lockTarget?.accountStatus === 'ACTIVE'
                ? `Khóa tài khoản ${lockTarget.staffCode}`
                : `Mở khóa tài khoản ${lockTarget?.staffCode}`}
            </DialogTitle>
            <DialogDescription>
              {lockTarget?.accountStatus === 'ACTIVE'
                ? 'Kỹ thuật viên sẽ không thể đăng nhập hoặc nhận đơn mới trong thời gian bị khóa.'
                : 'Khôi phục quyền đăng nhập cho kỹ thuật viên này.'}
            </DialogDescription>
          </DialogHeader>
          {lockTarget?.accountStatus === 'ACTIVE' && (
            <div className="space-y-1">
              <Label htmlFor="lock-reason">Lý do khóa *</Label>
              <Input
                id="lock-reason"
                value={lockReason}
                onChange={(e) => setLockReason(e.target.value)}
                placeholder="Vi phạm quy định trực ca..."
              />
            </div>
          )}
          <DialogFooter>
            <Button type="button" variant="outline" onClick={() => setLockTarget(null)}>
              Hủy
            </Button>
            <Button
              type="button"
              disabled={lockSubmitting}
              onClick={handleToggleLock}
              className={
                lockTarget?.accountStatus === 'ACTIVE'
                  ? 'bg-red-600 hover:bg-red-700'
                  : 'bg-blue-600 hover:bg-blue-700'
              }
            >
              {lockSubmitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Xác nhận
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
