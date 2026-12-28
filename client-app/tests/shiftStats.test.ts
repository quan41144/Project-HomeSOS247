import { describe, expect, it } from 'vitest';
import {
  computeMonthlyShiftStats,
  filterShifts,
  formatMonthLabel,
  formatShiftDateVN,
  getMonthRange,
  mapShift,
} from '../src/lib/shiftStats';
import type { StaffShiftItem } from '../src/lib/shiftStats';

function shift(partial: Partial<StaffShiftItem>): StaffShiftItem {
  return {
    id: partial.id || Math.random().toString(36).slice(2),
    shiftDate: partial.shiftDate || '2026-12-25',
    slotCode: partial.slotCode || 'MORNING',
    slotName: partial.slotName || 'Ca sáng',
    startTime: partial.startTime || '06:00',
    endTime: partial.endTime || '11:00',
    crossesMidnight: partial.crossesMidnight ?? false,
    status: partial.status || 'SCHEDULED',
  };
}

describe('getMonthRange', () => {
  it('returns inclusive start and end dates for December 2026', () => {
    expect(getMonthRange(2026, 11)).toEqual({
      fromDate: '2026-12-01',
      toDate: '2026-12-31',
    });
  });

  it('handles February in non-leap and leap years', () => {
    expect(getMonthRange(2026, 1)).toEqual({
      fromDate: '2026-02-01',
      toDate: '2026-02-28',
    });
    expect(getMonthRange(2028, 1)).toEqual({
      fromDate: '2028-02-01',
      toDate: '2028-02-29',
    });
  });

  it('handles single-digit month padding and January', () => {
    expect(getMonthRange(2027, 0)).toEqual({
      fromDate: '2027-01-01',
      toDate: '2027-01-31',
    });
    expect(formatMonthLabel(2026, 0)).toBe('Tháng 01 / 2026');
    expect(formatMonthLabel(2026, 11)).toBe('Tháng 12 / 2026');
  });
});

describe('formatShiftDateVN', () => {
  it('formats ISO date to Vietnamese dd/mm/yyyy', () => {
    expect(formatShiftDateVN('2026-12-25')).toBe('25/12/2026');
    expect(formatShiftDateVN('invalid')).toBe('invalid');
  });
});

describe('mapShift', () => {
  it('maps NIGHT shift with midnight crossing metadata', () => {
    const mapped = mapShift({
      id: 'shift-1',
      shiftDate: '2026-12-25',
      shiftSlot: 'NIGHT',
      status: 'COMPLETED',
    });

    expect(mapped).toMatchObject({
      id: 'shift-1',
      shiftDate: '2026-12-25',
      slotCode: 'NIGHT',
      slotName: 'Ca đêm',
      startTime: '22:00',
      endTime: '06:00',
      crossesMidnight: true,
      status: 'COMPLETED',
    });
  });

  it('normalizes lowercase slot code and preserves explicit overrides', () => {
    const mapped = mapShift({
      id: 'shift-2',
      shiftDate: '2026-12-25',
      slotCode: 'morning',
      slotName: 'Ca sáng đặc biệt',
      startTime: '06:15',
      status: 'SCHEDULED',
    });

    expect(mapped.slotCode).toBe('MORNING');
    expect(mapped.slotName).toBe('Ca sáng đặc biệt');
    expect(mapped.startTime).toBe('06:15');
    expect(mapped.endTime).toBe('11:00');
  });
});

describe('computeMonthlyShiftStats', () => {
  it('returns zeroed stats and all 5 slots for empty list', () => {
    const stats = computeMonthlyShiftStats([]);
    expect(stats).toMatchObject({
      total: 0,
      worked: 0,
      completed: 0,
      checkedIn: 0,
      scheduled: 0,
      cancelled: 0,
    });
    expect(Object.keys(stats.bySlot)).toEqual([
      'MORNING',
      'NOON',
      'AFTERNOON',
      'EVENING',
      'NIGHT',
    ]);
    expect(stats.bySlot.NIGHT.worked).toBe(0);
  });

  it('aggregates worked count (completed + checkedIn), scheduled, cancelled and per-slot breakdown', () => {
    const shifts = [
      shift({ slotCode: 'MORNING', status: 'COMPLETED' }),
      shift({ slotCode: 'NIGHT', status: 'COMPLETED' }),
      shift({ slotCode: 'EVENING', status: 'CHECKED_IN' }),
      shift({ slotCode: 'MORNING', status: 'SCHEDULED' }),
      shift({ slotCode: 'NOON', status: 'CANCELLED' }),
    ];

    const stats = computeMonthlyShiftStats(shifts);

    expect(stats.total).toBe(5);
    expect(stats.worked).toBe(3);
    expect(stats.completed).toBe(2);
    expect(stats.checkedIn).toBe(1);
    expect(stats.scheduled).toBe(1);
    expect(stats.cancelled).toBe(1);
    expect(stats.bySlot.MORNING).toMatchObject({ worked: 1, total: 2 });
    expect(stats.bySlot.NOON).toMatchObject({ worked: 0, total: 1 });
    expect(stats.bySlot.AFTERNOON).toMatchObject({ worked: 0, total: 0 });
    expect(stats.bySlot.EVENING).toMatchObject({ worked: 1, total: 1 });
    expect(stats.bySlot.NIGHT).toMatchObject({ worked: 1, total: 1 });
  });
});

describe('filterShifts', () => {
  const shifts = [
    shift({ id: '1', status: 'COMPLETED' }),
    shift({ id: '2', status: 'CHECKED_IN' }),
    shift({ id: '3', status: 'SCHEDULED' }),
    shift({ id: '4', status: 'CANCELLED' }),
  ];

  it('filters by WORKED, SCHEDULED, CANCELLED and ALL', () => {
    expect(filterShifts(shifts, 'ALL')).toHaveLength(4);
    expect(filterShifts(shifts, 'WORKED').map((s) => s.id)).toEqual(['1', '2']);
    expect(filterShifts(shifts, 'SCHEDULED').map((s) => s.id)).toEqual(['3']);
    expect(filterShifts(shifts, 'CANCELLED').map((s) => s.id)).toEqual(['4']);
  });
});
