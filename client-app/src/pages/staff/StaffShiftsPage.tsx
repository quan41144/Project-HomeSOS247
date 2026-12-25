import { useEffect, useState } from 'react';
import { ChevronLeft, ChevronRight, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import { staffApi } from '@/services/staffApi';
import type { StaffShiftItem } from '@/services/staffApi';

function getMonthRange(year: number, monthIndex: number) {
  const first = new Date(year, monthIndex, 1);
  const last = new Date(year, monthIndex + 1, 0);
  const fmt = (d: Date) =>
    `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  return { fromDate: fmt(first), toDate: fmt(last) };
}

function formatDateVN(isoDate: string) {
  const parts = isoDate.split('-');
  return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : isoDate;
}

const STATUS_META: Record<string, { label: string; cls: string }> = {
  COMPLETED: { label: 'Hoàn thành', cls: 'border-green-200 bg-green-50 text-green-600' },
  CHECKED_IN: { label: 'Đang trực', cls: 'border-orange-200 bg-orange-50 text-orange-600' },
  REGISTERED: { label: 'Đã đăng ký', cls: 'border-blue-200 bg-blue-50 text-blue-600' },
  SCHEDULED: { label: 'Đã đăng ký', cls: 'border-blue-200 bg-blue-50 text-blue-600' },
  CANCELLED: { label: 'Đã hủy', cls: 'border-slate-200 bg-slate-100 text-slate-500' },
};

export function StaffShiftsPage() {
  const now = new Date();
  const [year, setYear] = useState(now.getFullYear());
  const [month, setMonth] = useState(now.getMonth());
  const [shifts, setShifts] = useState<StaffShiftItem[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const { fromDate, toDate } = getMonthRange(year, month);
    setLoading(true);
    staffApi
      .listMyShifts(fromDate, toDate)
      .then(setShifts)
      .catch(() => toast.error('Không tải được danh sách ca trực'))
      .finally(() => setLoading(false));
  }, [year, month]);

  const changeMonth = (delta: number) => {
    const next = new Date(year, month + delta, 1);
    setYear(next.getFullYear());
    setMonth(next.getMonth());
  };

  const stats = {
    total: shifts.length,
    completed: shifts.filter((s) => s.status === 'COMPLETED').length,
    checkedIn: shifts.filter((s) => s.status === 'CHECKED_IN').length,
    cancelled: shifts.filter((s) => s.status === 'CANCELLED').length,
  };

  return (
    <div className="flex flex-1 flex-col">
      <header className="sticky top-0 z-20 flex h-14 items-center border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
        <h1 className="text-base font-bold text-slate-900">Thống kê ca trực</h1>
      </header>

      <main className="flex-1 space-y-4 px-4 pt-4 pb-6">
        <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-3 py-2.5">
          <button
            type="button"
            onClick={() => changeMonth(-1)}
            className="rounded-lg p-1 text-slate-600 hover:bg-slate-100"
          >
            <ChevronLeft className="h-4 w-4" />
          </button>
          <span className="text-sm font-bold text-slate-900">
            Tháng {String(month + 1).padStart(2, '0')} / {year}
          </span>
          <button
            type="button"
            onClick={() => changeMonth(1)}
            className="rounded-lg p-1 text-slate-600 hover:bg-slate-100"
          >
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>

        <div className="grid grid-cols-2 gap-3">
          <div className="rounded-xl border border-blue-200 bg-blue-50/70 p-3.5">
            <p className="text-xs font-medium text-slate-600">Tổng ca đăng ký</p>
            <p className="mt-1 text-2xl font-extrabold text-blue-600">{stats.total}</p>
          </div>
          <div className="rounded-xl border border-green-200 bg-green-50/70 p-3.5">
            <p className="text-xs font-medium text-slate-600">Đã hoàn thành</p>
            <p className="mt-1 text-2xl font-extrabold text-green-600">{stats.completed}</p>
          </div>
          <div className="rounded-xl border border-orange-200 bg-orange-50/70 p-3.5">
            <p className="text-xs font-medium text-slate-600">Đang trực</p>
            <p className="mt-1 text-2xl font-extrabold text-orange-500">{stats.checkedIn}</p>
          </div>
          <div className="rounded-xl border border-slate-200 bg-slate-100/80 p-3.5">
            <p className="text-xs font-medium text-slate-600">Đã hủy</p>
            <p className="mt-1 text-2xl font-extrabold text-slate-600">{stats.cancelled}</p>
          </div>
        </div>

        <section className="space-y-2.5">
          <h2 className="text-sm font-bold text-slate-900">Chi tiết ca trực</h2>
          {loading ? (
            <div className="flex items-center justify-center py-8 text-sm text-slate-500">
              <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              Đang tải lịch ca...
            </div>
          ) : shifts.length === 0 ? (
            <div className="rounded-xl border border-dashed border-slate-300 bg-white py-8 text-center text-xs text-slate-500">
              Chưa có ca trực nào trong tháng này.
            </div>
          ) : (
            shifts.map((s) => {
              const st = STATUS_META[s.status] || {
                label: s.status,
                cls: 'border-slate-200 bg-slate-100 text-slate-600',
              };
              const timeRange =
                s.startTime && s.endTime
                  ? `${s.startTime} – ${s.endTime}${s.crossesMidnight ? ' (Qua 00:00 hôm sau)' : ''}`
                  : '';

              return (
                <div
                  key={s.id}
                  className="flex items-center justify-between gap-2 rounded-xl border border-slate-200 bg-white p-3.5"
                >
                  <div className="min-w-0">
                    <p className="truncate text-[13.5px] font-bold text-slate-900">
                      {formatDateVN(s.shiftDate)} · {s.slotName || s.slotCode}
                    </p>
                    {timeRange && <p className="mt-0.5 text-xs text-slate-500">{timeRange}</p>}
                  </div>
                  <span
                    className={`shrink-0 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${st.cls}`}
                  >
                    {st.label}
                  </span>
                </div>
              );
            })
          )}
        </section>
      </main>
    </div>
  );
}
