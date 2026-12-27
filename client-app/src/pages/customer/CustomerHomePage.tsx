import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AirVent,
  Bell,
  ChevronDown,
  ChevronRight,
  DoorClosed,
  MapPin,
  Refrigerator,
  ShieldCheck,
  Tv,
  WashingMachine,
} from 'lucide-react';
import { toast } from 'sonner';
import { addressApi } from '@/services/addressApi';
import type { CustomerAddress } from '@/services/addressApi';
import { consentApi } from '@/services/consentApi';
import { formatOldDistrict, getOldDistrictName } from '@/lib/addressFormat';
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
    let cancelled = false;
    addressApi
      .listMine()
      .then((list) => {
        if (!cancelled) setAddresses(list);
      })
      .catch(() => {});
    consentApi
      .listMine(true)
      .then((list) => {
        if (!cancelled) setHasConsent(list.length > 0);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  const defaultAddr = addresses.find((a) => a.isDefault) || addresses[0] || null;
  const oldDistrict = defaultAddr ? formatOldDistrict(getOldDistrictName(defaultAddr)) : '';
  const headerAddressText = defaultAddr
    ? [defaultAddr.wardName, oldDistrict].filter(Boolean).join(' · ')
    : 'Chọn địa chỉ tại Hà Nội';

  return (
    <div className="flex flex-1 flex-col">
      <header className="sticky top-0 z-20 border-b border-slate-200/80 bg-white/95 pt-[env(safe-area-inset-top)] backdrop-blur">
        <div className="flex min-h-14 items-center justify-between gap-3 px-4 py-2">
          <div className="min-w-0">
            <p className="text-base leading-tight font-extrabold text-blue-600">HomeSOS 247</p>
            <Link
              to="/customer/addresses"
              className="mt-0.5 flex items-center gap-1 text-xs font-medium text-slate-600 hover:text-blue-600"
            >
              <MapPin className="h-3.5 w-3.5 shrink-0 text-orange-500" />
              <span className="truncate">{headerAddressText}</span>
              <ChevronDown className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            </Link>
          </div>

          <button
            type="button"
            onClick={() => toast.info('Chưa có thông báo mới')}
            className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-slate-100 text-slate-600 transition-colors hover:bg-slate-200"
            aria-label="Thông báo"
          >
            <Bell className="h-[18px] w-[18px]" />
          </button>
        </div>
      </header>

      <main className="flex-1 space-y-6 px-4 pt-4 pb-6">
        {/* Hero */}
        <section className="relative overflow-hidden rounded-2xl bg-gradient-to-br from-blue-600 to-blue-700 p-5 text-white shadow-sm">
          <div
            aria-hidden="true"
            className="pointer-events-none absolute -top-12 -right-10 h-40 w-40 rounded-full bg-white/10 blur-2xl"
          />
          <span className="inline-flex rounded-full bg-white/15 px-2.5 py-1 text-[11px] font-semibold tracking-wide">
            PHỤC VỤ 24/7 · 6 CỤM HÀ NỘI
          </span>
          <h2 className="mt-3 text-lg leading-snug font-extrabold">
            Sửa chữa điện lạnh &amp; gia dụng
          </h2>
          <p className="mt-1 text-sm text-blue-100">Tận nhà nhanh chóng, minh bạch giá</p>
          <Button
            type="button"
            onClick={() => toast.info('Tính năng đặt lịch thợ sẽ mở ở Sprint 3')}
            className="mt-4 h-10 rounded-xl bg-orange-500 px-5 text-sm font-semibold text-white hover:bg-orange-600"
          >
            Đặt lịch thợ ngay
          </Button>
        </section>

        {/* 5 nhóm thiết bị */}
        <section>
          <h3 className="mb-3 text-sm font-bold text-slate-900">
            Chúng tôi có thể giúp được gì cho bạn?
          </h3>
          <div className="grid grid-cols-5 gap-2">
            {CATEGORIES.map(({ name, icon: Icon }) => (
              <button
                key={name}
                type="button"
                onClick={() => toast.info(`Đã chọn nhóm ${name}`)}
                className="flex flex-col items-center gap-1.5 rounded-xl border border-slate-200/80 bg-white px-1 py-3 text-center shadow-[0_1px_2px_rgba(15,23,42,0.03)] transition-colors hover:border-blue-300 hover:bg-blue-50/40"
              >
                <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-blue-50 text-blue-600">
                  <Icon className="h-[19px] w-[19px]" />
                </span>
                <span className="text-[11px] leading-tight font-semibold text-slate-800 sm:text-xs">
                  {name}
                </span>
              </button>
            ))}
          </div>
        </section>

        {/* Tiện ích hồ sơ */}
        <section className="space-y-3">
          <h3 className="text-sm font-bold text-slate-900">Tiện ích của bạn</h3>

          <Link
            to="/customer/addresses"
            className="flex items-center gap-3 rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] transition-colors hover:border-blue-200 hover:bg-blue-50/30"
          >
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-blue-50 text-blue-600">
              <MapPin className="h-5 w-5" />
            </span>
            <div className="min-w-0 flex-1">
              <p className="text-sm font-semibold text-slate-900">Sổ địa chỉ</p>
              <p className="mt-0.5 text-xs text-slate-500">
                {addresses.length > 0 ? `Đã lưu ${addresses.length} địa chỉ` : 'Thêm địa chỉ nhận thợ'}
              </p>
            </div>
            <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" />
          </Link>

          <Link
            to="/customer/consents"
            className="flex items-center gap-3 rounded-2xl border border-slate-200/80 bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] transition-colors hover:border-blue-200 hover:bg-blue-50/30"
          >
            <span
              className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${
                hasConsent ? 'bg-green-50 text-green-600' : 'bg-amber-50 text-amber-600'
              }`}
            >
              <ShieldCheck className="h-5 w-5" />
            </span>
            <div className="min-w-0 flex-1">
              <p className="text-sm font-semibold text-slate-900">Dữ liệu cá nhân</p>
              <p className={`mt-0.5 text-xs ${hasConsent ? 'text-green-600' : 'text-amber-600'}`}>
                {hasConsent ? 'Đã thiết lập quyền riêng tư' : 'Chưa thiết lập quyền riêng tư'}
              </p>
            </div>
            <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" />
          </Link>
        </section>
      </main>
    </div>
  );
}
