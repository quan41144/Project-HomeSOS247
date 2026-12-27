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

const CCCD_STATUS_LABELS: Record<string, string> = {
  PENDING: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  REJECTED: 'Từ chối',
  NOT_SUBMITTED: 'Chưa nộp CCCD',
};

const FILTER_SELECT_CLASS =
  'h-10 rounded-xl border border-slate-200 bg-white px-3 text-sm font-medium text-slate-700 outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50';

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

  // Modal tạo thợ mới (admin chỉ cấp SĐT; backend sinh mật khẩu tạm ngẫu nhiên, trả về 1 lần)
  const [createOpen, setCreateOpen] = useState(false);
  const [creating, setCreating] = useState(false);
  const [createdStaff, setCreatedStaff] = useState<{
    staffCode: string;
    phone: string;
    initialPassword: string;
  } | null>(null);
  const [form, setForm] = useState({
    phoneNumber: '',
  });

  // Modal duyệt CCCD
  const [reviewTarget, setReviewTarget] = useState<StaffRow | null>(null);
  const [rejectReason, setRejectReason] = useState('');
  const [reviewing, setReviewing] = useState(false);

  // Modal khóa / mở khóa
  const [lockTarget, setLockTarget] = useState<StaffRow | null>(null);
  const [lockReason, setLockReason] = useState('');
  const [lockSubmitting, setLockSubmitting] = useState(false);

  const refreshStaff = async () => {
    setLoading(true);
    try {
      const list = await adminApi.listStaff();
      setRows(list);
    } catch (err) {
      toast.error(extractError(err, 'Không tải được danh sách kỹ thuật viên'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    adminApi
      .listStaff()
      .then((list) => {
        if (!cancelled) setRows(list);
      })
      .catch((err) => {
        if (!cancelled) {
          toast.error(extractError(err, 'Không tải được danh sách kỹ thuật viên'));
          setRows([]);
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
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
    pendingCccd: rows.filter((r) => r.cccdSubmitted && r.cccdStatus === 'PENDING').length,
    active: rows.filter((r) => r.accountStatus === 'ACTIVE').length,
    locked: rows.filter((r) => r.accountStatus !== 'ACTIVE').length,
  };

  const handleCreateStaff = async (e: FormEvent) => {
    e.preventDefault();
    const phone = form.phoneNumber.trim();
    if (!/^0\d{9}$/.test(phone)) {
      toast.error('Số điện thoại phải gồm 10 chữ số, bắt đầu bằng số 0');
      return;
    }
    setCreating(true);
    try {
      const res = await adminApi.createStaff({ phoneNumber: phone });
      setCreatedStaff({
        staffCode: res.staffCode,
        phone,
        initialPassword: res.initialPassword,
      });
      setCreateOpen(false);
      setForm({ phoneNumber: '' });
      await refreshStaff();
    } catch (err) {
      toast.error(extractError(err, 'Tạo tài khoản kỹ thuật viên thất bại'));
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
      await refreshStaff();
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
      await refreshStaff();
    } catch (err) {
      toast.error(extractError(err, 'Thao tác khóa/mở khóa thất bại'));
    } finally {
      setLockSubmitting(false);
    }
  };

  return (
    <div className="space-y-5">
      {/* Tiêu đề + nút thêm thợ */}
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-slate-900">Danh sách Kỹ thuật viên</h2>
          <p className="mt-1 text-sm text-slate-500">
            Quản lý hồ sơ nhân sự, duyệt CCCD và trạng thái hoạt động
          </p>
        </div>
        <Button
          type="button"
          onClick={() => setCreateOpen(true)}
          className="h-10 rounded-xl bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-700"
        >
          <Plus className="mr-1.5 h-4 w-4" />
          Thêm kỹ thuật viên
        </Button>
      </div>

      {/* 4 thẻ KPI */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4 lg:gap-4">
        <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
          <p className="text-xs font-medium text-slate-500">Tổng kỹ thuật viên</p>
          <p className="mt-1.5 text-2xl font-bold text-slate-900">{kpi.total}</p>
        </div>
        <div className="rounded-2xl border border-orange-200/80 bg-orange-50/60 p-4">
          <p className="text-xs font-medium text-slate-600">Chờ duyệt CCCD</p>
          <p className="mt-1.5 text-2xl font-bold text-orange-600">{kpi.pendingCccd}</p>
        </div>
        <div className="rounded-2xl border border-green-200/80 bg-green-50/60 p-4">
          <p className="text-xs font-medium text-slate-600">Đang hoạt động</p>
          <p className="mt-1.5 text-2xl font-bold text-green-700">{kpi.active}</p>
        </div>
        <div className="rounded-2xl border border-red-200/80 bg-red-50/60 p-4">
          <p className="text-xs font-medium text-slate-600">Tài khoản tạm khóa</p>
          <p className="mt-1.5 text-2xl font-bold text-red-600">{kpi.locked}</p>
        </div>
      </div>

      {/* Thanh tìm kiếm & bộ lọc */}
      <div className="flex flex-col gap-2.5 rounded-2xl border border-slate-200/80 bg-white p-3 shadow-[0_1px_2px_rgba(15,23,42,0.03)] sm:flex-row sm:flex-wrap sm:items-center">
        <div className="relative min-w-0 flex-1 sm:basis-64">
          <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <Input
            placeholder="Tìm theo mã thợ, họ tên hoặc SĐT..."
            className="h-10 rounded-xl border-slate-200 pl-9 text-sm"
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
            aria-label="Tìm kiếm kỹ thuật viên"
          />
        </div>

        <select
          value={cccdFilter}
          onChange={(e) => setCccdFilter(e.target.value)}
          aria-label="Lọc theo trạng thái CCCD"
          className={FILTER_SELECT_CLASS}
        >
          <option value="ALL">Trạng thái CCCD: Tất cả</option>
          <option value="PENDING">Chờ duyệt</option>
          <option value="APPROVED">Đã duyệt</option>
          <option value="REJECTED">Từ chối</option>
        </select>

        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          aria-label="Lọc theo trạng thái làm việc"
          className={FILTER_SELECT_CLASS}
        >
          <option value="ALL">Làm việc: Tất cả</option>
          <option value="ACTIVE">Đang hoạt động</option>
          <option value="LOCKED">Tạm khóa</option>
          <option value="TERMINATED">Đã nghỉ việc</option>
        </select>
      </div>

      {/* Bảng nhân sự */}
      <div className="overflow-x-auto rounded-2xl border border-slate-200/80 bg-white shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
        <table className="w-full min-w-[860px] text-left text-sm">
          <thead className="border-b border-slate-200/80 bg-slate-50/80 text-xs font-semibold text-slate-500">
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
                <td colSpan={7} className="py-10 text-center text-sm text-slate-500">
                  <Loader2 className="mr-2 inline h-4 w-4 animate-spin" />
                  Đang tải danh sách kỹ thuật viên...
                </td>
              </tr>
            ) : filtered.length === 0 ? (
              <tr>
                <td colSpan={7} className="py-10 text-center text-sm text-slate-500">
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
                  <tr key={s.id} className="transition-colors hover:bg-slate-50/70">
                    <td className="px-4 py-3.5 font-semibold text-blue-700">{s.staffCode}</td>
                    <td className="px-4 py-3.5">
                      <p className="font-semibold text-slate-900">
                        {s.fullName || (
                          <span className="font-medium text-slate-400 italic">Chưa khai hồ sơ</span>
                        )}
                      </p>
                      <p className="mt-0.5 text-xs text-slate-500">{s.phoneNumber}</p>
                    </td>
                    <td className="px-4 py-3.5 font-medium text-slate-600">{s.level}</td>
                    <td className="px-4 py-3.5 font-mono tracking-wider text-slate-700">
                      {s.maskedCccd || '—'}
                    </td>
                    <td className="px-4 py-3.5">
                      {!s.cccdSubmitted ? (
                        <span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600">
                          Chưa nộp CCCD
                        </span>
                      ) : isApproved ? (
                        <span className="rounded-full bg-green-50 px-2.5 py-1 text-xs font-medium text-green-700">
                          Đã duyệt
                        </span>
                      ) : isRejected ? (
                        <span className="rounded-full bg-red-50 px-2.5 py-1 text-xs font-medium text-red-600">
                          Từ chối
                        </span>
                      ) : (
                        <span className="rounded-full bg-amber-50 px-2.5 py-1 text-xs font-medium text-amber-700">
                          Chờ duyệt
                        </span>
                      )}
                    </td>
                    <td className="px-4 py-3.5">
                      {isActive ? (
                        <span className="rounded-full bg-green-50 px-2.5 py-1 text-xs font-medium text-green-700">
                          Hoạt động
                        </span>
                      ) : isTerminated ? (
                        <span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600">
                          Nghỉ việc
                        </span>
                      ) : (
                        <span className="rounded-full bg-red-50 px-2.5 py-1 text-xs font-medium text-red-600">
                          Tạm khóa
                        </span>
                      )}
                    </td>
                    <td className="px-4 py-3.5 text-right">
                      <div className="inline-flex items-center gap-2">
                        <button
                          type="button"
                          disabled={!s.cccdSubmitted}
                          onClick={() => {
                            setReviewTarget(s);
                            setRejectReason('');
                          }}
                          className={`h-8 rounded-lg border px-2.5 text-xs font-semibold transition-colors ${
                            s.cccdSubmitted
                              ? 'border-blue-200 bg-blue-50 text-blue-700 hover:bg-blue-100'
                              : 'cursor-not-allowed border-slate-200 bg-slate-100 text-slate-400'
                          }`}
                        >
                          {!s.cccdSubmitted ? 'Chờ nộp CCCD' : isApproved ? 'Hồ sơ' : 'Duyệt CCCD'}
                        </button>
                        {!isTerminated && (
                          <button
                            type="button"
                            onClick={() => {
                              setLockTarget(s);
                              setLockReason('');
                            }}
                            className={`h-8 rounded-lg border px-2.5 text-xs font-semibold transition-colors ${
                              isActive
                                ? 'border-red-200 bg-red-50 text-red-600 hover:bg-red-100'
                                : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-100'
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
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Tạo tài khoản kỹ thuật viên</DialogTitle>
            <DialogDescription>
              Chỉ cấp SĐT; hệ thống sinh mật khẩu tạm ngẫu nhiên và hiển thị một lần sau khi tạo.
              Thợ tự đổi mật khẩu và tự khai hồ sơ cá nhân, CCCD (mã hóa) ở lần đăng nhập đầu tiên.
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleCreateStaff} className="space-y-3">
            <div className="space-y-1.5">
              <Label htmlFor="staff-phone" className="text-xs font-semibold text-slate-700">
                Số điện thoại thợ *
              </Label>
              <Input
                id="staff-phone"
                value={form.phoneNumber}
                onChange={(e) => setForm({ phoneNumber: e.target.value })}
                placeholder="0912345678"
                className="h-10 rounded-xl border-slate-300 text-sm"
              />
            </div>
            <div className="rounded-xl border border-blue-200 bg-blue-50 px-3 py-2.5 text-xs leading-relaxed text-blue-800">
              Mật khẩu tạm sinh ngẫu nhiên (12 ký tự) và chỉ hiển thị duy nhất 1 lần · Mã thợ được
              sinh tự động (KTV-xxxxxx).
            </div>
            <DialogFooter className="mt-1 pt-4">
              <Button
                type="button"
                variant="outline"
                onClick={() => setCreateOpen(false)}
                className="h-10 rounded-xl border-slate-300 text-sm font-semibold text-slate-700"
              >
                Hủy
              </Button>
              <Button
                type="submit"
                disabled={creating}
                className="h-10 rounded-xl bg-blue-600 text-sm font-semibold text-white hover:bg-blue-700"
              >
                {creating && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Tạo tài khoản
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Modal 2: Duyệt hồ sơ CCCD */}
      <Dialog open={!!reviewTarget} onOpenChange={(open) => !open && setReviewTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Hồ sơ CCCD · {reviewTarget?.staffCode}</DialogTitle>
            <DialogDescription>
              {reviewTarget?.fullName || 'Chưa khai hồ sơ'} — {reviewTarget?.phoneNumber}
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-3 text-sm">
            <div className="space-y-1.5 rounded-xl border border-slate-200 bg-slate-50 p-3.5 text-xs">
              <p>
                <span className="text-slate-500">Hồ sơ cá nhân:</span>{' '}
                <strong className="font-semibold text-slate-800">
                  {reviewTarget?.profileCompleted ? 'Đã khai' : 'Chưa hoàn thiện'}
                </strong>
              </p>
              <p>
                <span className="text-slate-500">Số CCCD:</span>{' '}
                <strong className="font-mono tracking-wider text-slate-800">
                  {reviewTarget?.maskedCccd || 'Chưa nộp CCCD'}
                </strong>
              </p>
              <p>
                <span className="text-slate-500">Trạng thái hiện tại:</span>{' '}
                <strong className="font-semibold text-slate-800">
                  {reviewTarget
                    ? CCCD_STATUS_LABELS[reviewTarget.cccdStatus] || reviewTarget.cccdStatus
                    : '—'}
                </strong>
              </p>
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="reject-reason" className="text-xs font-semibold text-slate-700">
                Lý do từ chối (chỉ cần nhập khi từ chối)
              </Label>
              <Input
                id="reject-reason"
                value={rejectReason}
                onChange={(e) => setRejectReason(e.target.value)}
                placeholder="Ảnh mờ, thiếu mặt sau..."
                className="h-10 rounded-xl border-slate-300 text-sm"
              />
            </div>
          </div>
          <DialogFooter className="gap-2">
            <Button
              type="button"
              variant="outline"
              disabled={reviewing || !reviewTarget?.cccdSubmitted}
              onClick={() => void handleReviewCccd('REJECTED')}
              className="h-10 rounded-xl border-red-200 text-sm font-semibold text-red-600 hover:bg-red-50"
            >
              <XCircle className="mr-1.5 h-4 w-4" />
              Từ chối
            </Button>
            <Button
              type="button"
              disabled={reviewing || !reviewTarget?.cccdSubmitted}
              onClick={() => void handleReviewCccd('APPROVED')}
              className="h-10 rounded-xl bg-green-600 text-sm font-semibold text-white hover:bg-green-700"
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
        <DialogContent className="max-w-[400px]">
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
            <div className="space-y-1.5">
              <Label htmlFor="lock-reason" className="text-xs font-semibold text-slate-700">
                Lý do khóa *
              </Label>
              <Input
                id="lock-reason"
                value={lockReason}
                onChange={(e) => setLockReason(e.target.value)}
                placeholder="Vi phạm quy định trực ca..."
                className="h-10 rounded-xl border-slate-300 text-sm"
              />
            </div>
          )}
          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              onClick={() => setLockTarget(null)}
              className="h-10 rounded-xl border-slate-300 text-sm font-semibold text-slate-700"
            >
              Hủy
            </Button>
            <Button
              type="button"
              disabled={lockSubmitting}
              onClick={() => void handleToggleLock()}
              className={`h-10 rounded-xl text-sm font-semibold text-white ${
                lockTarget?.accountStatus === 'ACTIVE'
                  ? 'bg-red-600 hover:bg-red-700'
                  : 'bg-blue-600 hover:bg-blue-700'
              }`}
            >
              {lockSubmitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Xác nhận
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Modal 4: Thông tin tài khoản vừa tạo (mật khẩu tạm chỉ hiển thị 1 lần) */}
      <Dialog open={!!createdStaff} onOpenChange={(open) => !open && setCreatedStaff(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Đã tạo tài khoản kỹ thuật viên</DialogTitle>
            <DialogDescription>
              Mật khẩu tạm chỉ hiển thị một lần. Hãy sao chép và gửi cho thợ; thợ bắt buộc đổi mật khẩu
              ở lần đăng nhập đầu tiên trước khi dùng các chức năng khác.
            </DialogDescription>
          </DialogHeader>
          {createdStaff && (
            <div className="space-y-1.5 rounded-xl border border-emerald-200 bg-emerald-50 p-3.5 text-xs text-emerald-900">
              <p>
                Mã thợ: <strong className="font-semibold">{createdStaff.staffCode}</strong>
              </p>
              <p>
                Số điện thoại: <strong className="font-semibold">{createdStaff.phone}</strong>
              </p>
              <p>
                Mật khẩu tạm:{' '}
                <strong className="font-mono text-sm tracking-wide">
                  {createdStaff.initialPassword}
                </strong>
              </p>
            </div>
          )}
          <DialogFooter className="gap-2">
            <Button
              type="button"
              variant="outline"
              className="h-10 rounded-xl border-slate-300 text-sm font-semibold text-slate-700"
              onClick={async () => {
                if (!createdStaff) return;
                try {
                  await navigator.clipboard.writeText(
                    `SĐT: ${createdStaff.phone} | Mật khẩu tạm: ${createdStaff.initialPassword}`
                  );
                  toast.success('Đã sao chép thông tin đăng nhập');
                } catch {
                  toast.error('Trình duyệt không cho phép sao chép tự động, vui lòng ghi lại thủ công');
                }
              }}
            >
              Sao chép
            </Button>
            <Button
              type="button"
              className="h-10 rounded-xl bg-blue-600 text-sm font-semibold text-white hover:bg-blue-700"
              onClick={() => setCreatedStaff(null)}
            >
              Đã lưu mật khẩu
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
