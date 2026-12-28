import { axiosClient } from '@/lib/axiosClient';
import { mapShift } from '@/lib/shiftStats';
import type { RawShiftResponse, StaffShiftItem } from '@/lib/shiftStats';
import type { ApiResponse } from './authApi';

export type { RawShiftResponse, StaffShiftItem } from '@/lib/shiftStats';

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
