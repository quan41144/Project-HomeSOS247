import { useEffect, useState } from 'react';
import { CalendarDays, ChevronLeft, ChevronRight, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import { staffApi } from '@/services/staffApi';
import type { StaffShiftItem } from '@/services/staffApi';
import { MobileHeader } from '@/components/layout/MobileHeader';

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
  COMPLETED: { label: 'Hoàn thành', cls: 'border-green-200 bg-green-50 text-green-700' },
  CHECKED_IN: { label: 'Đang trực', cls: 'border-orange-200 bg-orange-50 text-orange-700' },
  REGISTERED: { label: 'Đã đăng ký', cls: 'border-blue-200 bg-blue-50 text-blue-700' },
  SCHEDULED: { label: 'Đã đăng ký', cls: 'border-blue-200 bg-blue-50 text-blue-700' },
  CANCELLED: { label: 'Đã hủy', cls: 'border-slate-200 bg-slate-100 text-slate-600' },
};

export function StaffShiftsPage() {
  const [year, setYear] = useState(() => new Date().getFullYear());
  const [month, setMonth] = useState(() => new Date().getMonth());
  const [shifts, setShifts] = useState<StaffShiftItem[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    const { fromDate, toDate } = getMonthRange(year, month);
    staffApi
      .listMyShifts(fromDate, toDate)
      .then((list) => {
        if (!cancelled) setShifts(list);
      })
      .catch(() => {
        if (!cancelled) toast.error('Không tải được danh sách ca trực');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [year, month]);

  const changeMonth = (delta: number) => {
    setLoading(true);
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
      <MobileHeader title="Lịch ca trực" />

      <main className="flex-1 space-y-4 px-4 pt-4 pb-6">
        <div className="flex items-center justify-between rounded-2xl border border-slate-200/80 bg-white p-1.5 shadow-[0_1px_2px_rgba(15,23,42,0.03)]">
          <button
            type="button"
            onClick={() => changeMonth(-1)}
            aria-label="Tháng trước"
            className="flex h-10 w-10 items-center justify-center rounded-xl text-slate-600 transition-colors hover:bg-slate-100"
          >
            <ChevronLeft className="h-5 w-5" />
          </button>
          <span className="text-sm font-semibold text-slate-900">
            Tháng {String(month + 1).padStart(2, '0')} / {year}
          </span>
          <button
            type="button"
            onClick={() => changeMonth(1)}
            aria-label="Tháng sau"
            className="flex h-10 w-10 items-center justify-center rounded-xl text-slate-600 transition-colors hover:bg-slate-100"
          >
            <ChevronRight className="h-5 w-5" />
          </button>
        </div>

        <div className="grid grid-cols-2 gap-3">
          <div className="rounded-2xl border border-blue-200/80 bg-blue-50/70 p-4">
            <p className="text-xs font-medium text-slate-600">Tổng ca đăng ký</p>
            <p className="mt-1.5 text-2xl font-extrabold text-blue-700">{stats.total}</p>
          </div>
          <div className="rounded-2xl border border-green-200/80 bg-green-50/70 p-4">
            <p className="text-xs font-medium text-slate-600">Đã hoàn thành</p>
            <p className="mt-1.5 text-2xl font-extrabold text-green-700">{stats.completed}</p>
          </div>
          <div className="rounded-2xl border border-orange-200/80 bg-orange-50/70 p-4">
            <p className="text-xs font-medium text-slate-600">Đang trực</p>
            <p className="mt-1.5 text-2xl font-extrabold text-orange-600">{stats.checkedIn}</p>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-4">
            <p className="text-xs font-medium text-slate-600">Đã hủy</p>
            <p className="mt-1.5 text-2xl font-extrabold text-slate-600">{stats.cancelled}</p>
          </div>
        </div>

        <section className="space-y-2.5">
          <h2 className="text-sm font-bold text-slate-900">Chi tiết ca trực</h2>
          {loading ? (
            <div className="flex items-center justify-center py-10 text-sm text-slate-500">
              <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              Đang tải lịch ca...
            </div>
          ) : shifts.length === 0 ? (
            <div className="flex flex-col items-center rounded-2xl border border-dashed border-slate-300 bg-white px-4 py-10 text-center">
              <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-slate-100 text-slate-500">
                <CalendarDays className="h-5 w-5" />
              </span>
              <p className="mt-3 text-sm font-medium text-slate-600">
                Chưa có ca trực nào trong tháng này.
              </p>
            </div>
          ) : (
            <div className="space-y-2.5">
              {shifts.map((s) => {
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
                    className="flex items-center justify-between gap-3 rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)]"
                  >
                    <div className="min-w-0">
                      <p className="truncate text-sm font-semibold text-slate-900">
                        {formatDateVN(s.shiftDate)} · {s.slotName || s.slotCode}
                      </p>
                      {timeRange && <p className="mt-1 text-xs text-slate-500">{timeRange}</p>}
                    </div>
                    <span
                      className={`shrink-0 rounded-full border px-2.5 py-1 text-xs font-semibold ${st.cls}`}
                    >
                      {st.label}
                    </span>
                  </div>
                );
              })}
            </div>
          )}
        </section>
      </main>
    </div>
  );
}
