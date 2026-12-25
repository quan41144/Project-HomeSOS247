import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AirVent,
  Bell,
  DoorClosed,
  MapPin,
  Refrigerator,
  Tv,
  WashingMachine,
} from 'lucide-react';
import { toast } from 'sonner';
import { addressApi } from '@/services/addressApi';
import type { CustomerAddress } from '@/services/addressApi';
import { consentApi } from '@/services/consentApi';
import { Button } from '@/components/ui/button';

const CATEGORIES = [
  { name: 'Điều hòa', icon: AirVent },
  { name: 'Máy giặt', icon: WashingMachine },
  { name: 'Tủ lạnh', icon: Refrigerator },
  { name: 'Tivi', icon: Tv },
  { name: 'Cửa cuốn', icon: DoorClosed },
];

export function CustomerHomePage() {
  const [addresses, setAddresses] = useState<CustomerAddress[]>([]);
  const [hasConsent, setHasConsent] = useState(false);

  useEffect(() => {
    addressApi.listMine().then(setAddresses).catch(() => {});
    consentApi
      .listMine(true)
      .then((list) => setHasConsent(list.length > 0))
      .catch(() => {});
  }, []);

  const defaultAddr = addresses.find((a) => a.isDefault) || addresses[0] || null;
  const headerAddressText = defaultAddr
    ? `${defaultAddr.wardName}${defaultAddr.oldDistrictName ? ` · ${defaultAddr.oldDistrictName} cũ` : ''}`
    : 'Chọn địa chỉ tại Hà Nội';

  return (
    <div className="flex flex-1 flex-col">
      {/* Header giống màn 05 */}
      <header className="sticky top-0 z-20 flex h-[62px] items-center justify-between border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
        <div className="min-w-0">
          <p className="text-base font-extrabold text-blue-600 leading-tight">HomeSOS 247</p>
          <Link
            to="/customer/addresses"
            className="mt-0.5 flex items-center gap-1 text-xs font-semibold text-slate-700"
          >
            <MapPin className="h-3.5 w-3.5 shrink-0 text-orange-500" />
            <span className="truncate">{headerAddressText} ▾</span>
          </Link>
        </div>

        <button
          type="button"
          onClick={() => toast.info('Chưa có thông báo mới')}
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-100 text-slate-700"
          aria-label="Thông báo"
        >
          <Bell className="h-[18px] w-[18px]" />
        </button>
      </header>

      <main className="flex-1 space-y-5 px-4 pt-4 pb-6">
        {/* Hero Banner */}
        <div className="rounded-2xl bg-blue-600 p-4 text-white">
          <span className="inline-block rounded-full bg-blue-700 px-3 py-1 text-[10px] font-semibold">
            PHỤC VỤ 24/7 · 6 CỤM HÀ NỘI
          </span>
          <h2 className="mt-3 text-[17px] font-extrabold leading-snug">
            Sửa chữa điện lạnh &amp; gia dụng
          </h2>
          <p className="mt-0.5 text-[13.5px] font-medium text-blue-100">
            tận nhà nhanh chóng, minh bạch
          </p>
          <Button
            type="button"
            onClick={() => toast.info('Tính năng đặt lịch thợ sẽ mở ở Sprint 3')}
            className="mt-3.5 h-[38px] rounded-[10px] bg-orange-500 px-5 text-[13px] font-semibold text-white hover:bg-orange-600"
          >
            Đặt lịch thợ ngay
          </Button>
        </div>

        {/* 5 nhóm thiết bị */}
        <section>
          <h3 className="mb-3 text-sm font-bold text-slate-900">
            Chúng tôi có thể giúp được gì cho bạn?
          </h3>
          <div className="grid grid-cols-3 gap-2.5">
            {CATEGORIES.map(({ name, icon: Icon }) => (
              <button
                key={name}
                type="button"
                onClick={() => toast.info(`Đã chọn nhóm ${name}`)}
                className="flex flex-col items-center gap-2 rounded-xl border border-slate-200 bg-white px-2 py-3 text-center transition-colors hover:border-blue-300"
              >
                <span className="flex h-9 w-9 items-center justify-center rounded-[10px] bg-blue-50 text-blue-600">
                  <Icon className="h-[18px] w-[18px]" />
                </span>
                <span className="text-xs font-semibold text-slate-900">{name}</span>
              </button>
            ))}
          </div>
        </section>

        {/* Hoàn tất hồ sơ nhanh */}
        <section className="space-y-3">
          <h3 className="text-sm font-bold text-slate-900">Hoàn tất hồ sơ nhanh</h3>

          <Link
            to="/customer/addresses"
            className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-3.5 py-4"
          >
            <div>
              <p className="text-[13.5px] font-bold text-slate-900">Sổ địa chỉ</p>
              <p className="mt-0.5 text-xs text-slate-500">
                Bạn đã lưu {addresses.length} địa chỉ
              </p>
            </div>
            <span className="text-xs font-bold text-blue-600">Quản lý ngay ›</span>
          </Link>

          <Link
            to="/customer/consents"
            className={`flex items-center justify-between rounded-xl border bg-white px-3.5 py-4 ${
              hasConsent ? 'border-green-200' : 'border-amber-200'
            }`}
          >
            <div>
              <p className="text-[13.5px] font-bold text-slate-900">Dữ liệu cá nhân</p>
              <p className={`mt-0.5 text-xs ${hasConsent ? 'text-green-600' : 'text-amber-600'}`}>
                {hasConsent ? 'Đã thiết lập quyền riêng tư' : 'Chưa được thiết lập'}
              </p>
            </div>
            <span className="text-xs font-bold text-blue-600">Thiết lập ngay ›</span>
          </Link>
        </section>
      </main>
    </div>
  );
}
