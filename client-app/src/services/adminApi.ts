import { axiosClient } from '@/lib/axiosClient';
import type { ApiResponse } from './authApi';

export interface StaffRow {
  id: string;
  staffCode: string;
  fullName: string;
  phoneNumber: string;
  email?: string | null;
  level: string;
  cccdStatus: 'PENDING' | 'APPROVED' | 'REJECTED' | string;
  accountStatus: 'ACTIVE' | 'LOCKED' | 'TERMINATED' | string;
  maskedCccd?: string | null;
}

export interface CreateStaffPayload {
  fullName: string;
  phoneNumber: string;
  email?: string;
  level: string;
  cccdNumber: string;
}

export interface CreateStaffResponse {
  id: string;
  staffCode: string;
  initialPassword?: string;
}

interface RawStaffProfileResponse {
  id?: string;
  userId?: string;
  staffCode: string;
  fullName: string;
  phoneNumber: string;
  email?: string | null;
  level: string;
  cccdStatus: string;
  accountStatus?: string;
  employmentStatus?: string;
  active?: boolean;
  maskedCccd?: string | null;
  cccdMasked?: string | null;
}

function mapStaffRow(raw: RawStaffProfileResponse): StaffRow {
  let accountStatus = raw.accountStatus;
  if (!accountStatus) {
    if (raw.employmentStatus === 'TERMINATED') {
      accountStatus = 'TERMINATED';
    } else if (raw.active === false || raw.employmentStatus === 'INACTIVE') {
      accountStatus = 'LOCKED';
    } else {
      accountStatus = 'ACTIVE';
    }
  }

  return {
    id: raw.id || raw.userId || '',
    staffCode: raw.staffCode,
    fullName: raw.fullName,
    phoneNumber: raw.phoneNumber,
    email: raw.email ?? null,
    level: raw.level,
    cccdStatus: raw.cccdStatus,
    accountStatus,
    maskedCccd: raw.maskedCccd ?? raw.cccdMasked ?? null,
  };
}

export const adminApi = {
  async listStaff(): Promise<StaffRow[]> {
    const { data } = await axiosClient.get<
      ApiResponse<RawStaffProfileResponse[] | { content: RawStaffProfileResponse[] }>
    >('/api/v1/admin/staff');
    const payload = data?.data;
    if (Array.isArray(payload)) return payload.map(mapStaffRow);
    if (payload && 'content' in payload && Array.isArray(payload.content)) {
      return payload.content.map(mapStaffRow);
    }
    return [];
  },

  async createStaff(payload: CreateStaffPayload): Promise<CreateStaffResponse> {
    const { data } = await axiosClient.post<ApiResponse<CreateStaffResponse & { userId?: string }>>(
      '/api/v1/admin/staff',
      payload
    );
    return {
      ...data.data,
      id: data.data.id || data.data.userId || '',
    };
  },

  async reviewCccd(
    staffId: string,
    decision: 'APPROVED' | 'REJECTED',
    reason?: string
  ): Promise<void> {
    await axiosClient.post(`/api/v1/admin/staff/${staffId}/cccd/review`, {
      decision,
      note: reason?.trim() || undefined,
    });
  },

  async lockStaff(staffId: string, reason: string, terminate = false): Promise<void> {
    await axiosClient.post(`/api/v1/admin/staff/${staffId}/lock`, {
      reason,
      terminate,
    });
  },

  async unlockStaff(staffId: string): Promise<void> {
    await axiosClient.post(`/api/v1/admin/staff/${staffId}/unlock`);
  },
};
