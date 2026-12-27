import { axiosClient } from '@/lib/axiosClient';
import type { ApiResponse } from './authApi';

export interface WardItem {
  id: string;
  code: string;
  name: string;
  oldDistrictName?: string | null;
  legacyDistrict?: string | null;
  serviceZoneId?: string | null;
  serviceZoneName?: string | null;
}

export interface CustomerAddress {
  id: string;
  wardId: string;
  wardName: string;
  oldDistrictName?: string | null;
  legacyDistrict?: string | null;
  serviceZoneId?: string | null;
  serviceZoneName?: string | null;
  streetDetail: string;
  recipientName: string;
  recipientPhone: string;
  isDefault: boolean;
}

export interface SaveAddressPayload {
  wardId: string;
  streetDetail: string;
  recipientName: string;
  recipientPhone: string;
  isDefault: boolean;
}

interface RawWardResponse {
  id: number | string;
  code: string;
  name: string;
  oldDistrictLabel?: string | null;
  oldDistrictName?: string | null;
  legacyDistrict?: string | null;
  zoneId?: number | string | null;
  serviceZoneId?: string | null;
  zoneName?: string | null;
  serviceZoneName?: string | null;
}

interface RawAddressResponse {
  id: string;
  wardId: number | string;
  wardName: string;
  oldDistrictLabel?: string | null;
  oldDistrictName?: string | null;
  legacyDistrict?: string | null;
  zoneId?: number | string | null;
  serviceZoneId?: string | null;
  zoneName?: string | null;
  serviceZoneName?: string | null;
  streetDetail: string;
  recipientName: string;
  recipientPhone: string;
  isDefault: boolean;
}

function mapWard(raw: RawWardResponse): WardItem {
  return {
    id: String(raw.id),
    code: raw.code,
    name: raw.name,
    oldDistrictName: raw.oldDistrictName ?? raw.oldDistrictLabel ?? null,
    legacyDistrict: raw.legacyDistrict ?? null,
    serviceZoneId: raw.serviceZoneId ?? (raw.zoneId != null ? String(raw.zoneId) : null),
    serviceZoneName: raw.serviceZoneName ?? raw.zoneName ?? null,
  };
}

function mapAddress(raw: RawAddressResponse): CustomerAddress {
  return {
    id: raw.id,
    wardId: String(raw.wardId),
    wardName: raw.wardName,
    oldDistrictName: raw.oldDistrictName ?? raw.oldDistrictLabel ?? null,
    legacyDistrict: raw.legacyDistrict ?? null,
    serviceZoneId: raw.serviceZoneId ?? (raw.zoneId != null ? String(raw.zoneId) : null),
    serviceZoneName: raw.serviceZoneName ?? raw.zoneName ?? null,
    streetDetail: raw.streetDetail,
    recipientName: raw.recipientName,
    recipientPhone: raw.recipientPhone,
    isDefault: raw.isDefault,
  };
}

export const addressApi = {
  async searchWards(query: string): Promise<WardItem[]> {
    const { data } = await axiosClient.get<ApiResponse<RawWardResponse[]>>('/api/v1/wards', {
      params: { q: query.trim() || undefined },
    });
    return (data.data || []).map(mapWard);
  },

  async listMine(): Promise<CustomerAddress[]> {
    const { data } = await axiosClient.get<ApiResponse<RawAddressResponse[]>>('/api/v1/addresses');
    return (data.data || []).map(mapAddress);
  },

  async create(payload: SaveAddressPayload): Promise<CustomerAddress> {
    const { data } = await axiosClient.post<ApiResponse<RawAddressResponse>>('/api/v1/addresses', {
      ...payload,
      wardId: Number(payload.wardId),
    });
    return mapAddress(data.data);
  },

  async update(id: string, payload: SaveAddressPayload): Promise<CustomerAddress> {
    const { data } = await axiosClient.put<ApiResponse<RawAddressResponse>>(
      `/api/v1/addresses/${id}`,
      {
        ...payload,
        wardId: Number(payload.wardId),
      }
    );
    return mapAddress(data.data);
  },

  async remove(id: string): Promise<void> {
    await axiosClient.delete(`/api/v1/addresses/${id}`);
  },

  async listServiceZones(): Promise<ServiceZoneItem[]> {
    const { data } = await axiosClient.get<
      ApiResponse<{ id: number; code: string; name: string; active?: boolean }[]>
    >('/api/v1/service-zones');
    return (data.data || []).map((z) => ({ id: z.id, code: z.code, name: z.name }));
  },
};

export interface ServiceZoneItem {
  id: number;
  code: string;
  name: string;
}
