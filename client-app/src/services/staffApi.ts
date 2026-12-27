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

export type StaffCccdStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface StaffProfileData {
  userId: string;
  staffCode: string;
  phoneNumber: string;
  email?: string | null;
  emailVerified: boolean;
  fullName?: string | null;
  level: string;
  avatarUrl?: string | null;
  cccdMasked?: string | null;
  cccdStatus: StaffCccdStatus;
  hasTempFrontPhoto: boolean;
  hasTempBackPhoto: boolean;
  specialties: string[];
  serviceZones: { id: number; code: string; name: string }[];
  profileCompleted: boolean;
}

export interface UpdateStaffSelfProfilePayload {
  fullName: string;
  email: string;
  level: string;
  specialties: string[];
  zoneIds: number[];
}

export const staffApi = {
  async listMyShifts(fromDate: string, toDate: string): Promise<StaffShiftItem[]> {
    const { data } = await axiosClient.get<ApiResponse<RawShiftResponse[]>>(
      '/api/v1/staff/me/shifts',
      { params: { fromDate, toDate } }
    );
    return (data.data || []).map(mapShift);
  },

  async getMyProfile(): Promise<StaffProfileData> {
    const { data } = await axiosClient.get<ApiResponse<StaffProfileData>>('/api/v1/staff/me');
    return data.data;
  },

  async updateMyProfile(payload: UpdateStaffSelfProfilePayload): Promise<StaffProfileData> {
    const { data } = await axiosClient.put<ApiResponse<StaffProfileData>>(
      '/api/v1/staff/me/profile',
      payload
    );
    return data.data;
  },

  async submitMyCccd(cccdNumber: string): Promise<StaffProfileData> {
    const { data } = await axiosClient.post<ApiResponse<StaffProfileData>>(
      '/api/v1/staff/me/cccd',
      { cccdNumber }
    );
    return data.data;
  },

  async uploadMyCccdPhoto(side: 'FRONT' | 'BACK', file: File): Promise<void> {
    const formData = new FormData();
    formData.append('file', file);
    await axiosClient.post(`/api/v1/staff/me/cccd/photos/${side}`, formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
  },
};
