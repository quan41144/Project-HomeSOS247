import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import {
  Check,
  Loader2,
  MapPin,
  Pencil,
  Plus,
  Search,
  Star,
  Trash2,
  X,
} from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { addressApi } from '@/services/addressApi';
import type { CustomerAddress, WardItem } from '@/services/addressApi';
import { formatWardSubtitle } from '@/lib/addressFormat';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';

const FIELD_LABEL_CLASS = 'text-xs font-semibold text-slate-700';
const FIELD_INPUT_CLASS = 'h-11 rounded-xl border-slate-300 text-base';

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

  const [deleteTarget, setDeleteTarget] = useState<CustomerAddress | null>(null);
  const [deleting, setDeleting] = useState(false);

  const trimmedQuery = wardQuery.trim();
  const selectedMatchesQuery = !!selectedWard && selectedWard.name === trimmedQuery;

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
    let cancelled = false;
    addressApi
      .listMine()
      .then((list) => {
        if (!cancelled) setAddresses(list);
      })
      .catch(() => {
        if (!cancelled) toast.error('Không tải được sổ địa chỉ');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    if (!sheetOpen || selectedMatchesQuery) return;

    let cancelled = false;
    const timer = setTimeout(async () => {
      setSearchingWards(true);
      try {
        const res = await addressApi.searchWards(trimmedQuery);
        if (!cancelled) setWardOptions(res);
      } catch {
        if (!cancelled) setWardOptions([]);
      } finally {
        if (!cancelled) setSearchingWards(false);
      }
    }, 300);

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [trimmedQuery, sheetOpen, selectedMatchesQuery]);

  const openCreateSheet = () => {
    setEditingId(null);
    setSelectedWard(null);
    setWardQuery('');
    setWardOptions([]);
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
      legacyDistrict: addr.legacyDistrict,
      serviceZoneId: addr.serviceZoneId,
      serviceZoneName: addr.serviceZoneName,
    });
    setWardQuery(addr.wardName);
    setWardOptions([]);
    setStreetDetail(addr.streetDetail);
    setRecipientName(addr.recipientName);
    setRecipientPhone(addr.recipientPhone);
    setIsDefault(addr.isDefault);
    setSheetOpen(true);
  };

  const handleWardQueryChange = (value: string) => {
    setWardQuery(value);
    if (selectedWard && value.trim() !== selectedWard.name) {
      setSelectedWard(null);
    }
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

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await addressApi.remove(deleteTarget.id);
      toast.success('Đã xóa địa chỉ');
      setDeleteTarget(null);
      await loadAddresses();
    } catch {
      toast.error('Không thể xóa địa chỉ');
    } finally {
      setDeleting(false);
    }
  };

  const selectedWardSubtitle = selectedWard ? formatWardSubtitle(selectedWard) : '';

  return (
    <div className="flex flex-1 flex-col">
      <MobileHeader
        title="Sổ địa chỉ của tôi"
        right={
          <Button
            type="button"
            onClick={openCreateSheet}
            className="h-9 rounded-xl bg-blue-600 px-3 text-xs font-semibold text-white hover:bg-blue-700"
          >
            <Plus className="h-4 w-4" />
            Thêm mới
          </Button>
        }
      />

      <main className="flex-1 space-y-3 px-4 pt-4 pb-6">
        <p className="text-xs font-medium text-slate-500">
          {addresses.length} địa chỉ tại TP. Hà Nội
        </p>

        {loading ? (
          <div className="flex items-center justify-center py-12 text-sm text-slate-500">
            <Loader2 className="mr-2 h-4 w-4 animate-spin" />
            Đang tải sổ địa chỉ...
          </div>
        ) : addresses.length === 0 ? (
          <div className="flex flex-col items-center rounded-2xl border border-dashed border-slate-300 bg-white px-4 py-10 text-center">
            <span className="flex h-12 w-12 items-center justify-center rounded-2xl bg-blue-50 text-blue-600">
              <MapPin className="h-5 w-5" />
            </span>
            <p className="mt-3 text-sm font-semibold text-slate-900">Chưa có địa chỉ nào</p>
            <p className="mt-1 max-w-[260px] text-xs leading-relaxed text-slate-500">
              Bấm "Thêm mới" để lưu địa chỉ Phường/Xã Hà Nội của bạn.
            </p>
          </div>
        ) : (
          <div className="space-y-3">
            {addresses.map((addr) => {
              const subtitle = formatWardSubtitle(addr);
              return (
                <article
                  key={addr.id}
                  className={`rounded-2xl border bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] ${
                    addr.isDefault ? 'border-blue-300' : 'border-slate-200/80'
                  }`}
                >
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-semibold text-slate-900">
                        {addr.recipientName}
                      </p>
                      <p className="mt-0.5 text-xs text-slate-500">{addr.recipientPhone}</p>
                    </div>
                    {addr.isDefault && (
                      <span className="inline-flex shrink-0 items-center gap-1 rounded-full border border-green-200 bg-green-50 px-2.5 py-0.5 text-[11px] font-semibold text-green-700">
                        <Star className="h-3 w-3 fill-current" />
                        Mặc định
                      </span>
                    )}
                  </div>

                  <div className="mt-3 space-y-0.5">
                    <p className="text-sm text-slate-700">{addr.streetDetail}</p>
                    <p className="text-sm font-semibold text-slate-900">
                      {addr.wardName}, TP. Hà Nội
                    </p>
                  </div>

                  {subtitle && (
                    <p className="mt-2 inline-flex rounded-lg bg-slate-100 px-2 py-1 text-xs font-medium text-slate-600">
                      {subtitle}
                    </p>
                  )}

                  <div className="mt-3 flex flex-wrap items-center gap-1 border-t border-slate-100 pt-3">
                    {!addr.isDefault && (
                      <button
                        type="button"
                        onClick={() => void handleSetDefault(addr)}
                        className="inline-flex h-8 items-center gap-1.5 rounded-lg px-2.5 text-xs font-semibold text-green-700 transition-colors hover:bg-green-50"
                      >
                        <Star className="h-3.5 w-3.5" />
                        Đặt mặc định
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => openEditSheet(addr)}
                      className="inline-flex h-8 items-center gap-1.5 rounded-lg px-2.5 text-xs font-semibold text-blue-700 transition-colors hover:bg-blue-50"
                    >
                      <Pencil className="h-3.5 w-3.5" />
                      Chỉnh sửa
                    </button>
                    <button
                      type="button"
                      onClick={() => setDeleteTarget(addr)}
                      className="inline-flex h-8 items-center gap-1.5 rounded-lg px-2.5 text-xs font-semibold text-red-600 transition-colors hover:bg-red-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      Xóa
                    </button>
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </main>

      {/* Bottom sheet thêm / sửa địa chỉ */}
      <Dialog open={sheetOpen} onOpenChange={setSheetOpen}>
        <DialogContent variant="sheet" showCloseButton={false}>
          <form onSubmit={handleSave} className="flex min-h-0 flex-1 flex-col">
            <div className="shrink-0 border-b border-slate-200/80">
              <div className="flex justify-center pt-2.5">
                <div className="h-1 w-10 rounded-full bg-slate-300" />
              </div>
              <div className="flex items-center justify-between px-5 pt-2 pb-3">
                <DialogHeader>
                  <DialogTitle>{editingId ? 'Chỉnh sửa địa chỉ' : 'Thêm địa chỉ mới'}</DialogTitle>
                </DialogHeader>
                <button
                  type="button"
                  onClick={() => setSheetOpen(false)}
                  aria-label="Đóng biểu mẫu địa chỉ"
                  className="flex h-9 w-9 items-center justify-center rounded-xl bg-slate-100 text-slate-600 hover:bg-slate-200"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>
            </div>

            <div className="min-h-0 flex-1 space-y-4 overflow-y-auto px-5 py-4">
              <div className="space-y-1.5">
                <Label htmlFor="ward-search" className={FIELD_LABEL_CLASS}>
                  Phường / Xã Hà Nội <span className="text-red-500">*</span>
                </Label>
                <div className="relative">
                  <Search className="pointer-events-none absolute top-1/2 left-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <Input
                    id="ward-search"
                    placeholder="Gõ tên phường hoặc quận cũ (vd: Hà Đông)"
                    className="h-11 rounded-xl border-slate-300 pl-9 text-base"
                    value={wardQuery}
                    onChange={(e) => handleWardQueryChange(e.target.value)}
                    autoComplete="off"
                  />
                </div>

                {selectedWard && selectedMatchesQuery ? (
                  <div className="mt-2 flex items-start justify-between gap-3 rounded-xl border border-blue-200 bg-blue-50/70 px-3.5 py-3">
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-slate-900">{selectedWard.name}</p>
                      {selectedWardSubtitle && (
                        <p className="mt-0.5 text-xs text-slate-600">{selectedWardSubtitle}</p>
                      )}
                    </div>
                    <button
                      type="button"
                      onClick={() => {
                        setSelectedWard(null);
                        setWardQuery('');
                      }}
                      className="shrink-0 rounded-lg px-2 py-1 text-xs font-semibold text-blue-700 transition-colors hover:bg-blue-100"
                    >
                      Đổi
                    </button>
                  </div>
                ) : (
                  <div className="mt-2 max-h-56 overflow-y-auto rounded-xl border border-slate-200 bg-white p-1.5">
                    {searchingWards ? (
                      <p className="flex items-center justify-center gap-2 py-4 text-xs text-slate-500">
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                        Đang tìm Phường/Xã...
                      </p>
                    ) : wardOptions.length === 0 ? (
                      <p className="py-4 text-center text-xs text-slate-500">
                        Không tìm thấy Phường/Xã phù hợp
                      </p>
                    ) : (
                      wardOptions.map((w) => {
                        const picked = selectedWard?.id === w.id;
                        const sub = formatWardSubtitle(w);
                        return (
                          <button
                            key={w.id}
                            type="button"
                            onClick={() => {
                              setSelectedWard(w);
                              setWardQuery(w.name);
                            }}
                            className={`flex min-h-12 w-full items-center justify-between gap-3 rounded-lg px-3 py-2 text-left transition-colors ${
                              picked ? 'bg-blue-50' : 'hover:bg-slate-50'
                            }`}
                          >
                            <div className="min-w-0">
                              <p
                                className={`truncate text-sm ${
                                  picked
                                    ? 'font-semibold text-blue-700'
                                    : 'font-medium text-slate-900'
                                }`}
                              >
                                {w.name}
                              </p>
                              {sub && <p className="mt-0.5 truncate text-xs text-slate-500">{sub}</p>}
                            </div>
                            {picked && <Check className="h-4 w-4 shrink-0 text-blue-600" />}
                          </button>
                        );
                      })
                    )}
                  </div>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="streetDetail" className={FIELD_LABEL_CLASS}>
                  Số nhà, ngõ, tòa nhà <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="streetDetail"
                  placeholder="Số 128 Quang Trung, CT2"
                  className={FIELD_INPUT_CLASS}
                  value={streetDetail}
                  onChange={(e) => setStreetDetail(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="recipientName" className={FIELD_LABEL_CLASS}>
                  Tên người nhận <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="recipientName"
                  placeholder="Trần Minh Khôi"
                  className={FIELD_INPUT_CLASS}
                  value={recipientName}
                  onChange={(e) => setRecipientName(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="recipientPhone" className={FIELD_LABEL_CLASS}>
                  Số điện thoại người nhận <span className="text-red-500">*</span>
                </Label>
                <Input
                  id="recipientPhone"
                  type="tel"
                  inputMode="numeric"
                  placeholder="0912345678"
                  className={FIELD_INPUT_CLASS}
                  value={recipientPhone}
                  onChange={(e) => setRecipientPhone(e.target.value)}
                />
              </div>

              <div className="flex items-center justify-between gap-3 rounded-xl border border-slate-200/80 bg-slate-50 px-3.5 py-3">
                <span id="default-address-label" className="text-sm font-medium text-slate-800">
                  Đặt làm địa chỉ mặc định
                </span>
                <button
                  type="button"
                  role="switch"
                  aria-checked={isDefault}
                  aria-labelledby="default-address-label"
                  onClick={() => setIsDefault((v) => !v)}
                  className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors ${
                    isDefault ? 'bg-blue-600' : 'bg-slate-300'
                  }`}
                >
                  <span
                    className={`inline-block h-5 w-5 transform rounded-full bg-white shadow-sm transition-transform ${
                      isDefault ? 'translate-x-[22px]' : 'translate-x-0.5'
                    }`}
                  />
                </button>
              </div>
            </div>

            <div className="flex shrink-0 gap-2 border-t border-slate-100 bg-white px-5 pt-3 pb-[calc(12px+env(safe-area-inset-bottom))]">
              <Button
                type="button"
                variant="outline"
                onClick={() => setSheetOpen(false)}
                className="h-11 flex-1 rounded-xl border-slate-300 text-sm font-semibold text-slate-700"
              >
                Hủy
              </Button>
              <Button
                type="submit"
                disabled={saving}
                className="h-11 flex-[1.4] rounded-xl bg-blue-600 text-sm font-semibold text-white hover:bg-blue-700"
              >
                {saving && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Lưu địa chỉ
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>

      {/* Hộp thoại xác nhận xóa */}
      <Dialog open={!!deleteTarget} onOpenChange={(open) => !open && setDeleteTarget(null)}>
        <DialogContent className="max-w-[380px]">
          <DialogHeader>
            <DialogTitle>Xóa địa chỉ?</DialogTitle>
            <DialogDescription>
              {deleteTarget
                ? `Địa chỉ "${deleteTarget.streetDetail}, ${deleteTarget.wardName}" sẽ bị xóa khỏi sổ địa chỉ.`
                : ''}
            </DialogDescription>
          </DialogHeader>
          <DialogFooter className="sm:justify-end">
            <Button
              type="button"
              variant="outline"
              disabled={deleting}
              onClick={() => setDeleteTarget(null)}
              className="h-10 rounded-xl border-slate-300 text-sm font-semibold text-slate-700"
            >
              Hủy
            </Button>
            <Button
              type="button"
              disabled={deleting}
              onClick={() => void handleConfirmDelete()}
              className="h-10 rounded-xl bg-red-600 text-sm font-semibold text-white hover:bg-red-700"
            >
              {deleting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Xóa địa chỉ
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
