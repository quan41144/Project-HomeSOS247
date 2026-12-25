import { axiosClient } from '@/lib/axiosClient';
import type { ApiResponse } from './authApi';

export interface StaffShiftItem {
  id: string;
  shiftDate: string;
  slotCode: string;
  slotName?: string;
  startTime?: string;
  endTime?: string;
  crossesMidnight?: boolean;
  status: 'REGISTERED' | 'SCHEDULED' | 'CHECKED_IN' | 'COMPLETED' | 'CANCELLED' | string;
}

interface RawShiftResponse {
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

const SLOT_META: Record<
  string,
  { slotName: string; startTime: string; endTime: string; crossesMidnight: boolean }
> = {
  MORNING: { slotName: 'Ca sáng', startTime: '06:00', endTime: '11:00', crossesMidnight: false },
  NOON: { slotName: 'Ca trưa', startTime: '11:00', endTime: '14:00', crossesMidnight: false },
  AFTERNOON: { slotName: 'Ca chiều', startTime: '14:00', endTime: '18:00', crossesMidnight: false },
  EVENING: { slotName: 'Ca tối', startTime: '18:00', endTime: '22:00', crossesMidnight: false },
  NIGHT: { slotName: 'Ca đêm', startTime: '22:00', endTime: '06:00', crossesMidnight: true },
};

function mapShift(raw: RawShiftResponse): StaffShiftItem {
  const code = raw.slotCode || raw.shiftSlot || '';
  const meta = SLOT_META[code];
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

export const staffApi = {
  async listMyShifts(fromDate: string, toDate: string): Promise<StaffShiftItem[]> {
    const { data } = await axiosClient.get<ApiResponse<RawShiftResponse[]>>(
      '/api/v1/staff/me/shifts',
      { params: { fromDate, toDate } }
    );
    return (data.data || []).map(mapShift);
  },
};
