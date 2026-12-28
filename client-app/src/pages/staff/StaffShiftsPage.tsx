import { useEffect, useState } from 'react';
import {
  AlertCircle,
  CalendarDays,
  ChevronLeft,
  ChevronRight,
  Loader2,
  RefreshCw,
} from 'lucide-react';
import { staffApi } from '@/services/staffApi';
import type { StaffShiftItem } from '@/services/staffApi';
import {
  SHIFT_SLOT_META,
  SHIFT_SLOT_ORDER,
  SHIFT_STATUS_META,
  computeMonthlyShiftStats,
  filterShifts,
  formatMonthLabel,
  formatShiftDateVN,
  getMonthRange,
} from '@/lib/shiftStats';
import type { ShiftHistoryFilter } from '@/lib/shiftStats';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { Button } from '@/components/ui/button';

const FILTER_LABELS: Record<ShiftHistoryFilter, string> = {
  ALL: 'Tất cả',
  WORKED: 'Đã trực',
  SCHEDULED: 'Sắp trực',
  CANCELLED: 'Đã hủy',
};

export function StaffShiftsPage() {
  const [today] = useState(() => new Date());
  const [year, setYear] = useState(today.getFullYear());
  const [month, setMonth] = useState(today.getMonth());
  const [shifts, setShifts] = useState<StaffShiftItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reloadTick, setReloadTick] = useState(0);
  const [filter, setFilter] = useState<ShiftHistoryFilter>('ALL');

  useEffect(() => {
    let cancelled = false;
    const { fromDate, toDate } = getMonthRange(year, month);
    staffApi
      .listMyShifts(fromDate, toDate)
      .then((list) => {
        if (!cancelled) setShifts(list);
      })
      .catch(() => {
        if (!cancelled) {
          setShifts([]);
          setError('Không tải được danh sách ca trực');
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [year, month, reloadTick]);

  const isCurrentMonth = year === today.getFullYear() && month === today.getMonth();

  const startReload = () => {
    setLoading(true);
    setError(null);
    setReloadTick((value) => value + 1);
  };

  const changeMonth = (delta: number) => {
    setFilter('ALL');
    setLoading(true);
    setError(null);
    setShifts([]);
    const next = new Date(year, month + delta, 1);
    setYear(next.getFullYear());
    setMonth(next.getMonth());
  };

  const goToCurrentMonth = () => {
    setFilter('ALL');
    setLoading(true);
    setError(null);
    setShifts([]);
    setYear(today.getFullYear());
    setMonth(today.getMonth());
  };

  const stats = computeMonthlyShiftStats(shifts);
  const filteredShifts = filterShifts(shifts, filter);
  const hasData = !loading && !error;

  const filterOptions: { key: ShiftHistoryFilter; count: number }[] = [
    { key: 'ALL', count: stats.total },
    { key: 'WORKED', count: stats.worked },
    { key: 'SCHEDULED', count: stats.scheduled },
    { key: 'CANCELLED', count: stats.cancelled },
  ];

  const displayValue = (value: number) => (hasData ? value : '—');

  return (
    <div className="flex flex-1 flex-col">
      <MobileHeader title="Lịch ca trực" />

      <main className="flex-1 space-y-4 px-4 pt-4 pb-6">
        <div className="space-y-2">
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
              {formatMonthLabel(year, month)}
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

          <div className="flex items-center justify-between gap-2">
            <p className="text-xs text-slate-500">Thống kê ca trực theo tháng</p>
            <div className="flex items-center gap-1.5">
              {!isCurrentMonth && (
                <button
                  type="button"
                  onClick={goToCurrentMonth}
                  className="h-8 rounded-lg border border-slate-200 bg-white px-2.5 text-xs font-semibold text-blue-700 transition-colors hover:bg-blue-50"
                >
                  Tháng này
                </button>
              )}
              <button
                type="button"
                onClick={startReload}
                disabled={loading}
                aria-label="Làm mới lịch ca"
                title="Làm mới lịch ca"
                className="flex h-8 w-8 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-500 transition-colors hover:bg-slate-50 disabled:opacity-50"
              >
                <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              </button>
            </div>
          </div>
        </div>

        <section className="rounded-2xl border border-blue-200/80 bg-gradient-to-br from-blue-600 to-blue-700 p-4 text-white shadow-sm">
          <p className="text-xs font-medium text-blue-100">Số ca đã trực trong tháng</p>
          <p className="mt-1 text-3xl font-extrabold">{displayValue(stats.worked)}</p>
          <p className="mt-1 text-xs leading-relaxed text-blue-100">
            {loading
              ? 'Đang tải số liệu...'
              : error
                ? 'Chưa có số liệu do lỗi tải dữ liệu'
                : `Tổng ca đăng ký: ${stats.total} · Hoàn thành ${stats.completed} + Đang trực ${stats.checkedIn}`}
          </p>
        </section>

        <div className="grid grid-cols-2 gap-3">
          <div className="rounded-2xl border border-indigo-200/80 bg-indigo-50/70 p-4">
            <p className="text-xs font-medium text-slate-600">Sắp trực (đã đăng ký)</p>
            <p className="mt-1.5 text-2xl font-extrabold text-indigo-700">
              {displayValue(stats.scheduled)}
            </p>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-4">
            <p className="text-xs font-medium text-slate-600">Tổng ca đăng ký</p>
            <p className="mt-1.5 text-2xl font-extrabold text-slate-800">
              {displayValue(stats.total)}
            </p>
          </div>
          <div className="rounded-2xl border border-green-200/80 bg-green-50/70 p-4">
            <p className="text-xs font-medium text-slate-600">Đã hoàn thành</p>
            <p className="mt-1.5 text-2xl font-extrabold text-green-700">
              {displayValue(stats.completed)}
            </p>
          </div>
          <div className="rounded-2xl border border-orange-200/80 bg-orange-50/70 p-4">
            <p className="text-xs font-medium text-slate-600">Đang trực</p>
            <p className="mt-1.5 text-2xl font-extrabold text-orange-600">
              {displayValue(stats.checkedIn)}
            </p>
          </div>
          <div className="rounded-2xl border border-slate-200/80 bg-white p-4">
            <p className="text-xs font-medium text-slate-600">Đã hủy</p>
            <p className="mt-1.5 text-2xl font-extrabold text-slate-600">
              {displayValue(stats.cancelled)}
            </p>
          </div>
        </div>

        <section
          className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)]"
          aria-label="Phân bổ theo khung ca"
        >
          <h2 className="text-sm font-bold text-slate-900">Ca đã trực theo khung ca</h2>
          <div className="mt-3 space-y-2">
            {SHIFT_SLOT_ORDER.map((code) => {
              const meta = SHIFT_SLOT_META[code];
              const slotStat = stats.bySlot[code];
              return (
                <div key={code} className="flex items-center justify-between gap-3 text-xs">
                  <div className="min-w-0">
                    <span className="font-semibold text-slate-800">{meta.slotName}</span>
                    <span className="ml-1.5 text-slate-500">
                      {meta.startTime}–{meta.endTime}
                      {meta.crossesMidnight ? ' (qua 00:00)' : ''}
                    </span>
                  </div>
                  <span className="shrink-0 rounded-full bg-slate-100 px-2.5 py-0.5 font-semibold text-slate-700">
                    {displayValue(slotStat.worked)} ca
                  </span>
                </div>
              );
            })}
          </div>
        </section>

        <section className="space-y-2.5">
          <div className="flex items-center justify-between gap-2">
            <h2 className="text-sm font-bold text-slate-900">Chi tiết ca trực</h2>
            {hasData && shifts.length > 0 && (
              <span className="text-xs text-slate-500">{filteredShifts.length} ca</span>
            )}
          </div>

          {hasData && shifts.length > 0 && (
            <div
              className="flex flex-wrap items-center gap-2"
              role="tablist"
              aria-label="Lọc trạng thái ca trực"
            >
              {filterOptions.map((option) => {
                const active = filter === option.key;
                return (
                  <button
                    key={option.key}
                    type="button"
                    role="tab"
                    aria-selected={active}
                    onClick={() => setFilter(option.key)}
                    className={`inline-flex min-h-9 items-center rounded-full border px-3 py-1.5 text-xs font-semibold transition-colors ${
                      active
                        ? 'border-blue-600 bg-blue-600 text-white'
                        : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    {FILTER_LABELS[option.key]} ({option.count})
                  </button>
                );
              })}
            </div>
          )}

          {loading ? (
            <div className="flex items-center justify-center py-10 text-sm text-slate-500">
              <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              Đang tải lịch ca...
            </div>
          ) : error ? (
            <div className="flex flex-col items-center rounded-2xl border border-red-200 bg-red-50/60 px-4 py-8 text-center">
              <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-red-100 text-red-600">
                <AlertCircle className="h-5 w-5" />
              </span>
              <p className="mt-3 text-sm font-semibold text-red-800">{error}</p>
              <p className="mt-1 text-xs text-red-700/80">
                Dữ liệu tháng cũ đã được xoá để tránh hiển thị nhầm số liệu.
              </p>
              <Button
                type="button"
                variant="outline"
                onClick={startReload}
                className="mt-4 h-10 rounded-xl border-red-200 bg-white text-xs font-semibold text-red-700 hover:bg-red-50"
              >
                <RefreshCw className="mr-1.5 h-3.5 w-3.5" />
                Thử lại
              </Button>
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
          ) : filteredShifts.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-slate-300 bg-white px-4 py-8 text-center text-sm text-slate-500">
              Không có ca nào ở trạng thái này trong tháng.
            </div>
          ) : (
            <div className="space-y-2.5">
              {filteredShifts.map((s) => {
                const st = SHIFT_STATUS_META[s.status] || {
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
                        {formatShiftDateVN(s.shiftDate)} · {s.slotName || s.slotCode}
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
