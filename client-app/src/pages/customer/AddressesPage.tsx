import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { Check, Loader2, MapPin, Search, X } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { addressApi } from '@/services/addressApi';
import type { CustomerAddress, WardItem } from '@/services/addressApi';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

function getOldDistrict(item: { oldDistrictName?: string | null; legacyDistrict?: string | null }) {
  return item.oldDistrictName || item.legacyDistrict || '';
}

export function AddressesPage() {
  const [addresses, setAddresses] = useState<CustomerAddress[]>([]);
  const [loading, setLoading] = useState(true);

  const [sheetOpen, setSheetOpen] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const [wardQuery, setWardQuery] = useState('');
  const [wardOptions, setWardOptions] = useState<WardItem[]>([]);
  const [searchingWards, setSearchingWards] = useState(false);
  const [selectedWard, setSelectedWard] = useState<WardItem | null>(null);

  const [streetDetail, setStreetDetail] = useState('');
  const [recipientName, setRecipientName] = useState('');
  const [recipientPhone, setRecipientPhone] = useState('');
  const [isDefault, setIsDefault] = useState(false);

  const loadAddresses = async () => {
    try {
      const list = await addressApi.listMine();
      setAddresses(list);
    } catch {
      toast.error('Không tải được sổ địa chỉ');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAddresses();
  }, []);

  useEffect(() => {
    if (!sheetOpen) return;
    const timer = setTimeout(async () => {
      setSearchingWards(true);
      try {
        const res = await addressApi.searchWards(wardQuery);
        setWardOptions(res);
      } catch {
        setWardOptions([]);
      } finally {
        setSearchingWards(false);
      }
    }, 300);
    return () => clearTimeout(timer);
  }, [wardQuery, sheetOpen]);

  const openCreateSheet = () => {
    setEditingId(null);
    setSelectedWard(null);
    setWardQuery('');
    setStreetDetail('');
    setRecipientName('');
    setRecipientPhone('');
    setIsDefault(addresses.length === 0);
    setSheetOpen(true);
  };

  const openEditSheet = (addr: CustomerAddress) => {
    setEditingId(addr.id);
    setSelectedWard({
      id: addr.wardId,
      code: '',
      name: addr.wardName,
      oldDistrictName: addr.oldDistrictName,
      serviceZoneId: addr.serviceZoneId,
      serviceZoneName: addr.serviceZoneName,
    });
    setWardQuery(addr.wardName);
    setStreetDetail(addr.streetDetail);
    setRecipientName(addr.recipientName);
    setRecipientPhone(addr.recipientPhone);
    setIsDefault(addr.isDefault);
    setSheetOpen(true);
  };

  const handleSave = async (e: FormEvent) => {
    e.preventDefault();
    if (!selectedWard) {
      toast.error('Vui lòng chọn Phường / Xã Hà Nội');
      return;
    }
    if (!streetDetail.trim() || !recipientName.trim() || !/^0\d{9}$/.test(recipientPhone.trim())) {
      toast.error('Vui lòng nhập đầy đủ số nhà, tên người nhận và SĐT 10 số');
      return;
    }

    const payload = {
      wardId: selectedWard.id,
      streetDetail: streetDetail.trim(),
      recipientName: recipientName.trim(),
      recipientPhone: recipientPhone.trim(),
      isDefault,
    };

    setSaving(true);
    try {
      if (editingId) {
        await addressApi.update(editingId, payload);
        toast.success('Đã cập nhật địa chỉ');
      } else {
        await addressApi.create(payload);
        toast.success('Đã thêm địa chỉ mới');
      }
      setSheetOpen(false);
      await loadAddresses();
    } catch (err) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || 'Không thể lưu địa chỉ'
        : 'Không thể lưu địa chỉ';
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const handleSetDefault = async (addr: CustomerAddress) => {
    try {
      await addressApi.update(addr.id, {
        wardId: addr.wardId,
        streetDetail: addr.streetDetail,
        recipientName: addr.recipientName,
        recipientPhone: addr.recipientPhone,
        isDefault: true,
      });
      toast.success('Đã đặt làm địa chỉ mặc định');
      await loadAddresses();
    } catch {
      toast.error('Không thể cập nhật địa chỉ mặc định');
    }
  };

  const handleDelete = async (id: string) => {
    if (!window.confirm('Bạn có chắc muốn xóa địa chỉ này?')) return;
    try {
      await addressApi.remove(id);
      toast.success('Đã xóa địa chỉ');
      await loadAddresses();
    } catch {
      toast.error('Không thể xóa địa chỉ');
    }
  };

  return (
    <div className="flex flex-1 flex-col">
      {/* Header giống màn 06 */}
      <header className="sticky top-0 z-20 flex h-14 items-center justify-between border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
        <h1 className="text-base font-bold text-slate-900">Sổ địa chỉ của tôi</h1>
        <button
          type="button"
          onClick={openCreateSheet}
          className="rounded-full bg-blue-600 px-3 py-1.5 text-[11px] font-semibold text-white hover:bg-blue-700"
        >
          + Thêm mới
        </button>
      </header>

      <main className="flex-1 space-y-3.5 px-4 pt-4 pb-6">
        <p className="text-xs font-semibold text-slate-500">
          {addresses.length} địa chỉ tại TP. Hà Nội
        </p>

        {loading ? (
          <div className="flex items-center justify-center py-12 text-sm text-slate-500">
            <Loader2 className="mr-2 h-4 w-4 animate-spin" />
            Đang tải sổ địa chỉ...
          </div>
        ) : addresses.length === 0 ? (
          <div className="flex flex-col items-center rounded-2xl border border-dashed border-slate-300 bg-white px-4 py-10 text-center">
            <MapPin className="mb-2 h-8 w-8 text-slate-300" />
            <p className="text-sm font-semibold text-slate-700">Chưa có địa chỉ nào</p>
            <p className="mt-1 text-xs text-slate-500">
              Bấm "+ Thêm mới" để lưu địa chỉ Phường/Xã Hà Nội của bạn.
            </p>
          </div>
        ) : (
          <div className="space-y-3.5">
            {addresses.map((addr) => {
              const oldDist = getOldDistrict(addr);
              const subPill = [oldDist ? `${oldDist} cũ` : '', addr.serviceZoneName]
                .filter(Boolean)
                .join(' · ');

              return (
                <div
                  key={addr.id}
                  className={`rounded-[14px] border bg-white p-4 ${
                    addr.isDefault ? 'border-blue-300' : 'border-slate-200'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <p className="truncate text-sm">
                      <span className="font-bold text-slate-900">{addr.recipientName}</span>
                      <span className="ml-1.5 text-xs font-medium text-slate-500">
                        · {addr.recipientPhone}
                      </span>
                    </p>
                    {addr.isDefault && (
                      <span className="shrink-0 rounded-full border border-green-200 bg-green-50 px-2.5 py-0.5 text-[10.5px] font-semibold text-green-600">
                        Mặc định
                      </span>
                    )}
                  </div>

                  <p className="mt-2 text-[13px] font-medium text-slate-700">{addr.streetDetail}</p>
                  <p className="mt-1 text-[12.5px] font-semibold text-slate-900">
                    {addr.wardName}, TP. Hà Nội
                  </p>

                  {subPill && (
                    <span className="mt-2 inline-block rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-[10.5px] font-semibold text-slate-500">
                      {subPill}
                    </span>
                  )}

                  <div className="mt-3.5 flex items-center gap-4 border-t border-slate-100 pt-3 text-[12.5px] font-semibold">
                    {!addr.isDefault && (
                      <button
                        type="button"
                        onClick={() => handleSetDefault(addr)}
                        className="text-green-600 hover:underline"
                      >
                        Đặt mặc định
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => openEditSheet(addr)}
                      className="text-blue-600 hover:underline"
                    >
                      Chỉnh sửa
                    </button>
                    <button
                      type="button"
                      onClick={() => handleDelete(addr.id)}
                      className="text-red-600 hover:underline"
                    >
                      Xóa địa chỉ
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </main>

      {/* Bottom Sheet giống màn 07 */}
      {sheetOpen && (
        <div className="fixed inset-0 z-50 flex items-end justify-center bg-slate-900/45">
          <div className="max-h-[90dvh] w-full max-w-[480px] overflow-y-auto rounded-t-[20px] bg-white pb-[env(safe-area-inset-bottom)]">
            <div className="flex justify-center pt-2.5">
              <div className="h-1 w-11 rounded-full bg-slate-300" />
            </div>

            <div className="flex items-center justify-between border-b border-slate-200 px-5 py-3">
              <h2 className="text-[17px] font-bold text-slate-900">
                {editingId ? 'Chỉnh sửa địa chỉ' : 'Thêm địa chỉ mới'}
              </h2>
              <button
                type="button"
                onClick={() => setSheetOpen(false)}
                className="rounded-lg p-1 text-slate-500 hover:bg-slate-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <form onSubmit={handleSave} className="space-y-3.5 px-5 py-4">
              {/* Tìm kiếm Phường / Xã Hà Nội */}
              <div className="space-y-1.5">
                <Label className="text-xs font-semibold text-slate-700">
                  Phường / Xã Hà Nội <span className="text-red-500">*</span>
                </Label>
                <div className="relative">
                  <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-blue-600" />
                  <Input
                    placeholder="Gõ tên phường hoặc quận cũ (vd: Hà Đông)..."
                    className="h-[42px] rounded-[10px] border-2 border-blue-600 pl-9 text-sm focus-visible:ring-0"
                    value={wardQuery}
                    onChange={(e) => setWardQuery(e.target.value)}
                  />
                </div>

                {/* Danh sách gợi ý giống màn 07 */}
                <div className="max-h-40 overflow-y-auto rounded-xl border border-slate-300 bg-white p-1.5">
                  {searchingWards ? (
                    <p className="py-3 text-center text-xs text-slate-400">Đang tìm Phường/Xã...</p>
                  ) : wardOptions.length === 0 ? (
                    <p className="py-3 text-center text-xs text-slate-400">
                      Không tìm thấy Phường/Xã phù hợp
                    </p>
                  ) : (
                    wardOptions.map((w) => {
                      const picked = selectedWard?.id === w.id;
                      const oldDist = getOldDistrict(w);
                      const sub = [oldDist ? `${oldDist} cũ` : '', w.serviceZoneName]
                        .filter(Boolean)
                        .join(' · ');

                      return (
                        <button
                          key={w.id}
                          type="button"
                          onClick={() => {
                            setSelectedWard(w);
                            setWardQuery(w.name);
                          }}
                          className={`flex w-full items-center justify-between rounded-lg px-3 py-2 text-left ${
                            picked ? 'bg-blue-50' : 'hover:bg-slate-50'
                          }`}
                        >
                          <div>
                            <p
                              className={`text-[13px] ${
                                picked ? 'font-bold text-blue-600' : 'font-semibold text-slate-900'
                              }`}
                            >
                              {w.name}
                            </p>
                            {sub && <p className="text-[11px] text-slate-500">{sub}</p>}
                          </div>
                          {picked && <Check className="h-4 w-4 shrink-0 text-blue-600" />}
                        </button>
                      );
                    })
                  )}
                </div>
              </div>

              <div className="space-y-1">
                <Label htmlFor="streetDetail" className="text-xs font-semibold text-slate-700">
                  Số nhà, ngõ, tòa nhà <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="streetDetail"
                  placeholder="Số 128 Quang Trung, CT2"
                  className="h-10 rounded-[10px] border-slate-300 text-sm"
                  value={streetDetail}
                  onChange={(e) => setStreetDetail(e.target.value)}
                />
              </div>

              <div className="space-y-1">
                <Label htmlFor="recipientName" className="text-xs font-semibold text-slate-700">
                  Tên người nhận <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="recipientName"
                  placeholder="Trần Minh Khôi"
                  className="h-10 rounded-[10px] border-slate-300 text-sm"
                  value={recipientName}
                  onChange={(e) => setRecipientName(e.target.value)}
                />
              </div>

              <div className="space-y-1">
                <Label htmlFor="recipientPhone" className="text-xs font-semibold text-slate-700">
                  Số điện thoại người nhận <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="recipientPhone"
                  type="tel"
                  inputMode="numeric"
                  placeholder="0912345678"
                  className="h-10 rounded-[10px] border-slate-300 text-sm"
                  value={recipientPhone}
                  onChange={(e) => setRecipientPhone(e.target.value)}
                />
              </div>

              {/* Nút gạt Switch giống màn 07 */}
              <div className="flex items-center justify-between py-1">
                <span className="text-[13.5px] font-semibold text-slate-900">
                  Đặt làm địa chỉ mặc định
                </span>
                <button
                  type="button"
                  role="switch"
                  aria-checked={isDefault}
                  onClick={() => setIsDefault((v) => !v)}
                  className={`relative inline-flex h-[26px] w-[46px] items-center rounded-full transition-colors ${
                    isDefault ? 'bg-blue-600' : 'bg-slate-300'
                  }`}
                >
                  <span
                    className={`inline-block h-5 w-5 transform rounded-full bg-white transition-transform ${
                      isDefault ? 'translate-x-[22px]' : 'translate-x-[3px]'
                    }`}
                  />
                </button>
              </div>

              <Button
                type="submit"
                disabled={saving}
                className="h-12 w-full rounded-[10px] bg-blue-600 text-sm font-semibold hover:bg-blue-700"
              >
                {saving && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Lưu địa chỉ
              </Button>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
