import { axiosClient } from '@/lib/axiosClient';
import type { ApiResponse } from './authApi';

export type ConsentType = 'ONE_TIME_LOCATION' | 'FIELD_PHOTO' | 'CCCD' | 'SELFIE';

export const CURRENT_POLICY_VERSION = 'v2026.01';

export interface ConsentRecord {
  id: string;
  consentType: ConsentType;
  policyVersion: string;
  acceptedAt: string;
  revokedAt?: string | null;
  active?: boolean;
}

export const consentApi = {
  async listMine(activeOnly = false): Promise<ConsentRecord[]> {
    const { data } = await axiosClient.get<ApiResponse<ConsentRecord[]>>('/api/v1/consents', {
      params: { activeOnly },
    });
    return data.data || [];
  },

  async accept(consentType: ConsentType, policyVersion = CURRENT_POLICY_VERSION) {
    const { data } = await axiosClient.post<ApiResponse<ConsentRecord>>('/api/v1/consents', {
      consentType,
      policyVersion,
    });
    return data.data;
  },

  async revoke(consentType: ConsentType) {
    await axiosClient.post(`/api/v1/consents/${consentType}/revoke`);
  },
};
