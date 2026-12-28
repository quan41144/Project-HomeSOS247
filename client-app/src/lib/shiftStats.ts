export type ShiftSlotCode = 'MORNING' | 'NOON' | 'AFTERNOON' | 'EVENING' | 'NIGHT';

export interface ShiftSlotMeta {
  code: ShiftSlotCode;
  slotName: string;
  startTime: string;
  endTime: string;
  crossesMidnight: boolean;
}

export const SHIFT_SLOT_META: Record<ShiftSlotCode, ShiftSlotMeta> = {
  MORNING: {
    code: 'MORNING',
    slotName: 'Ca sáng',
    startTime: '06:00',
    endTime: '11:00',
    crossesMidnight: false,
  },
  NOON: {
    code: 'NOON',
    slotName: 'Ca trưa',
    startTime: '11:00',
    endTime: '14:00',
    crossesMidnight: false,
  },
  AFTERNOON: {
    code: 'AFTERNOON',
    slotName: 'Ca chiều',
    startTime: '14:00',
    endTime: '18:00',
    crossesMidnight: false,
  },
  EVENING: {
    code: 'EVENING',
    slotName: 'Ca tối',
    startTime: '18:00',
    endTime: '22:00',
    crossesMidnight: false,
  },
  NIGHT: {
    code: 'NIGHT',
    slotName: 'Ca đêm',
    startTime: '22:00',
    endTime: '06:00',
    crossesMidnight: true,
  },
};

export const SHIFT_SLOT_ORDER: ShiftSlotCode[] = [
  'MORNING',
  'NOON',
  'AFTERNOON',
  'EVENING',
  'NIGHT',
];

export interface StaffShiftItem {
  id: string;
  shiftDate: string;
  slotCode: string;
  slotName?: string;
  startTime?: string;
  endTime?: string;
  crossesMidnight?: boolean;
  status: 'SCHEDULED' | 'CHECKED_IN' | 'COMPLETED' | 'CANCELLED' | string;
}

export interface RawShiftResponse {
  id: string;
  shiftDate: string;
  shiftSlot?: string;
  slotCode?: string;
  slotName?: string;
  startTime?: string;
  endTime?: string;
  crossesMidnight?: boolean;
  status: string;
}

export type ShiftHistoryFilter = 'ALL' | 'WORKED' | 'SCHEDULED' | 'CANCELLED';

export interface SlotMonthlyStat {
  code: ShiftSlotCode;
  slotName: string;
  worked: number;
  total: number;
}

export interface MonthlyShiftStats {
  total: number;
  worked: number;
  completed: number;
  checkedIn: number;
  scheduled: number;
  cancelled: number;
  bySlot: Record<ShiftSlotCode, SlotMonthlyStat>;
}

export const SHIFT_STATUS_META: Record<string, { label: string; cls: string }> = {
  COMPLETED: { label: 'Hoàn thành', cls: 'border-green-200 bg-green-50 text-green-700' },
  CHECKED_IN: { label: 'Đang trực', cls: 'border-orange-200 bg-orange-50 text-orange-700' },
  SCHEDULED: { label: 'Đã đăng ký', cls: 'border-blue-200 bg-blue-50 text-blue-700' },
  CANCELLED: { label: 'Đã hủy', cls: 'border-slate-200 bg-slate-100 text-slate-600' },
};

function formatIsoDate(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** Khoảng ngày inclusive [fromDate, toDate] cho tháng (monthIndex 0–11). */
export function getMonthRange(
  year: number,
  monthIndex: number
): { fromDate: string; toDate: string } {
  const first = new Date(year, monthIndex, 1);
  const last = new Date(year, monthIndex + 1, 0);
  return { fromDate: formatIsoDate(first), toDate: formatIsoDate(last) };
}

export function formatMonthLabel(year: number, monthIndex: number): string {
  return `Tháng ${String(monthIndex + 1).padStart(2, '0')} / ${year}`;
}

export function formatShiftDateVN(isoDate: string): string {
  const parts = isoDate.split('-');
  return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : isoDate;
}

/** Chuẩn hoá response thô từ backend về model giao diện với thông tin 5 khung ca cố định. */
export function mapShift(raw: RawShiftResponse): StaffShiftItem {
  const code = (raw.slotCode || raw.shiftSlot || '').trim().toUpperCase();
  const meta = SHIFT_SLOT_META[code as ShiftSlotCode];
  return {
    id: raw.id,
    shiftDate: raw.shiftDate,
    slotCode: code,
    slotName: raw.slotName ?? meta?.slotName,
    startTime: raw.startTime ?? meta?.startTime,
    endTime: raw.endTime ?? meta?.endTime,
    crossesMidnight: raw.crossesMidnight ?? meta?.crossesMidnight,
    status: raw.status,
  };
}

function resolveSlotCode(slotCode: string): ShiftSlotCode | null {
  const normalized = slotCode.trim().toUpperCase();
  return normalized in SHIFT_SLOT_META ? (normalized as ShiftSlotCode) : null;
}

function isWorkedStatus(status: string): boolean {
  return status === 'COMPLETED' || status === 'CHECKED_IN';
}

export function computeMonthlyShiftStats(shifts: StaffShiftItem[]): MonthlyShiftStats {
  const bySlot = {} as Record<ShiftSlotCode, SlotMonthlyStat>;
  for (const code of SHIFT_SLOT_ORDER) {
    bySlot[code] = {
      code,
      slotName: SHIFT_SLOT_META[code].slotName,
      worked: 0,
      total: 0,
    };
  }

  const stats: MonthlyShiftStats = {
    total: shifts.length,
    worked: 0,
    completed: 0,
    checkedIn: 0,
    scheduled: 0,
    cancelled: 0,
    bySlot,
  };

  for (const shift of shifts) {
    const slotCode = resolveSlotCode(shift.slotCode);
    if (slotCode) {
      bySlot[slotCode].total += 1;
    }
    if (shift.status === 'COMPLETED') {
      stats.completed += 1;
    } else if (shift.status === 'CHECKED_IN') {
      stats.checkedIn += 1;
    } else if (shift.status === 'SCHEDULED') {
      stats.scheduled += 1;
    } else if (shift.status === 'CANCELLED') {
      stats.cancelled += 1;
    }
    if (isWorkedStatus(shift.status)) {
      stats.worked += 1;
      if (slotCode) {
        bySlot[slotCode].worked += 1;
      }
    }
  }

  return stats;
}

export function filterShifts(shifts: StaffShiftItem[], filter: ShiftHistoryFilter): StaffShiftItem[] {
  if (filter === 'ALL') return shifts;
  if (filter === 'WORKED') return shifts.filter((s) => isWorkedStatus(s.status));
  if (filter === 'SCHEDULED') return shifts.filter((s) => s.status === 'SCHEDULED');
  return shifts.filter((s) => s.status === 'CANCELLED');
}
