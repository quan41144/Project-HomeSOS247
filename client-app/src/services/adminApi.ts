import { axiosClient } from '@/lib/axiosClient';
import type { ApiResponse } from './authApi';

export interface StaffRow {
  id: string;
  staffCode: string;
  fullName: string | null;
  phoneNumber: string;
  email?: string | null;
  level: string;
  cccdStatus: 'PENDING' | 'APPROVED' | 'REJECTED' | string;
  accountStatus: 'ACTIVE' | 'LOCKED' | 'TERMINATED' | string;
  maskedCccd?: string | null;
  profileCompleted: boolean;
  cccdSubmitted: boolean;
}

export interface CreateStaffPayload {
  phoneNumber: string;
}

export interface CreateStaffResponse {
  id: string;
  staffCode: string;
  phoneNumber: string;
  initialPassword: string;
}

interface RawStaffProfileResponse {
  id?: string;
  userId?: string;
  staffCode: string;
  fullName?: string | null;
  phoneNumber: string;
  email?: string | null;
  level?: string | null;
  cccdStatus: string;
  accountStatus?: string;
  employmentStatus?: string;
  active?: boolean;
  maskedCccd?: string | null;
  cccdMasked?: string | null;
  profileCompleted?: boolean;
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
  const maskedCccd = raw.maskedCccd ?? raw.cccdMasked ?? null;

  return {
    id: raw.id || raw.userId || '',
    staffCode: raw.staffCode,
    fullName: raw.fullName ?? null,
    phoneNumber: raw.phoneNumber,
    email: raw.email ?? null,
    level: raw.level ?? 'LEVEL_1',
    cccdStatus: raw.cccdStatus,
    accountStatus,
    maskedCccd,
    profileCompleted: raw.profileCompleted ?? Boolean(raw.fullName && maskedCccd),
    cccdSubmitted: Boolean(maskedCccd),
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
    const { data } = await axiosClient.post<
      ApiResponse<CreateStaffResponse & { userId?: string }>
    >('/api/v1/admin/staff', payload);
    return {
      ...data.data,
      id: data.data.id || data.data.userId || '',
      initialPassword: data.data.initialPassword,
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
