import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  FileText,
  Loader2,
  RefreshCw,
  ShieldCheck,
} from 'lucide-react';
import { toast } from 'sonner';
import { consentApi, CURRENT_POLICY_VERSION } from '@/services/consentApi';
import type { ConsentRecord, ConsentType } from '@/services/consentApi';
import {
  filterConsentHistory,
  formatConsentDateTime,
  getConsentTitle,
  isCurrentPolicyVersion,
  summarizeConsents,
} from '@/lib/consentHistory';
import type { ConsentHistoryFilter } from '@/lib/consentHistory';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';

export function ConsentHistoryPage() {
  const navigate = useNavigate();
  const [records, setRecords] = useState<ConsentRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reloadTick, setReloadTick] = useState(0);
  const [filter, setFilter] = useState<ConsentHistoryFilter>('ALL');
  const [confirmTarget, setConfirmTarget] = useState<ConsentRecord | null>(null);
  const [busyType, setBusyType] = useState<ConsentType | null>(null);

  useEffect(() => {
    let cancelled = false;
    consentApi
      .listMine(false)
      .then((data) => {
        if (!cancelled) setRecords(data);
      })
      .catch(() => {
        if (!cancelled) {
          setRecords([]);
          setError('Không tải được lịch sử đồng ý chính sách');
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [reloadTick]);

  const startReload = () => {
    setLoading(true);
    setError(null);
    setReloadTick((value) => value + 1);
  };

  const handleConfirmRevoke = async () => {
    if (!confirmTarget) return;
    const targetType = confirmTarget.consentType;
    setBusyType(targetType);
    try {
      await consentApi.revoke(targetType);
      toast.success('Đã thu hồi quyền này');
      setConfirmTarget(null);
      startReload();
    } catch {
      toast.error('Không thể thu hồi quyền');
    } finally {
      setBusyType(null);
    }
  };

  const summary = summarizeConsents(records);
  const filteredRecords = filterConsentHistory(records, filter);
  const filterOptions: { key: ConsentHistoryFilter; label: string; count: number }[] = [
    { key: 'ALL', label: 'Tất cả', count: summary.total },
    { key: 'ACTIVE', label: 'Đang hiệu lực', count: summary.active },
    { key: 'REVOKED', label: 'Đã thu hồi', count: summary.revoked },
  ];

  const confirmTitle = confirmTarget ? getConsentTitle(confirmTarget.consentType) : '';

  return (
    <div className="flex flex-1 flex-col">
      <MobileHeader title="Lịch sử đồng ý chính sách" onBack={() => navigate(-1)} />

      <main className="flex-1 space-y-3 px-4 pt-4 pb-6">
        <div className="flex items-start justify-between gap-3 rounded-2xl border border-slate-200/80 bg-white px-4 py-3 text-xs leading-relaxed text-slate-600">
          <p>
            Chứng cứ đồng ý &amp; thu hồi theo Luật 91/2025/QH15.{' '}
            <span className="font-medium text-slate-700">
              Phiên bản hiện hành: {CURRENT_POLICY_VERSION}
            </span>
          </p>
          <button
            type="button"
            onClick={startReload}
            disabled={loading}
            aria-label="Làm mới lịch sử đồng ý"
            title="Làm mới lịch sử đồng ý"
            className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg border border-slate-200 text-slate-500 transition-colors hover:bg-slate-50 disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
          </button>
        </div>

        {!loading && !error && records.length > 0 && (
          <div className="flex flex-wrap items-center gap-2" role="tablist" aria-label="Lọc lịch sử đồng ý">
            {filterOptions.map((option) => {
              const active = filter === option.key;
              return (
                <button
                  key={option.key}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => setFilter(option.key)}
                  className={`inline-flex min-h-9 items-center rounded-full border px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active
                      ? 'border-blue-600 bg-blue-600 text-white'
                      : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                  }`}
                >
                  {option.label} ({option.count})
                </button>
              );
            })}
          </div>
        )}

        {loading && records.length === 0 ? (
          <div className="flex items-center justify-center py-12 text-sm text-slate-500">
            <Loader2 className="mr-2 h-4 w-4 animate-spin" />
            Đang tải...
          </div>
        ) : error ? (
          <div className="flex flex-col items-center rounded-2xl border border-red-200 bg-red-50/60 px-4 py-8 text-center">
            <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-red-100 text-red-600">
              <AlertCircle className="h-5 w-5" />
            </span>
            <p className="mt-3 text-sm font-semibold text-red-800">{error}</p>
            <p className="mt-1 text-xs text-red-700/80">
              Kiểm tra kết nối mạng và thử lại để xem chứng cứ đồng ý chính sách.
            </p>
            <Button
              type="button"
              variant="outline"
              onClick={startReload}
              className="mt-4 h-10 rounded-xl border-red-200 bg-white text-xs font-semibold text-red-700 hover:bg-red-50"
            >
              <RefreshCw className="mr-1.5 h-3.5 w-3.5" />
              Thử lại
            </Button>
          </div>
        ) : records.length === 0 ? (
          <div className="flex flex-col items-center rounded-2xl border border-dashed border-slate-300 bg-white px-4 py-10 text-center">
            <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-slate-100 text-slate-500">
              <FileText className="h-5 w-5" />
            </span>
            <p className="mt-3 text-sm font-medium text-slate-600">
              Chưa có bản ghi đồng ý chính sách nào.
            </p>
            <p className="mt-1 max-w-[260px] text-xs leading-relaxed text-slate-500">
              Khi bạn đồng ý chia sẻ dữ liệu ở mục Quyền riêng tư, lịch sử từng phiên bản sẽ được lưu
              tại đây.
            </p>
          </div>
        ) : filteredRecords.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-slate-300 bg-white px-4 py-8 text-center text-sm text-slate-500">
            Không có bản ghi nào ở trạng thái này.
          </div>
        ) : (
          <div className="space-y-3">
            {filteredRecords.map((rec) => {
              const isActive = !rec.revokedAt;
              const currentVersion = isCurrentPolicyVersion(rec, CURRENT_POLICY_VERSION);
              return (
                <article
                  key={rec.id}
                  className={`space-y-2.5 rounded-2xl border bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] ${
                    isActive ? 'border-green-200' : 'border-slate-200/80'
                  }`}
                >
                  <div className="flex items-start justify-between gap-3">
                    <p className="text-sm font-semibold text-slate-900">
                      {getConsentTitle(rec.consentType)}
                    </p>
                    {isActive ? (
                      <span className="shrink-0 rounded-full border border-green-200 bg-green-50 px-2.5 py-0.5 text-[11px] font-semibold text-green-700">
                        Đang hiệu lực
                      </span>
                    ) : (
                      <span className="shrink-0 rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-[11px] font-semibold text-slate-600">
                        Đã thu hồi
                      </span>
                    )}
                  </div>

                  <div className="space-y-1 text-xs text-slate-600">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span>
                        Phiên bản:{' '}
                        <span className="font-medium text-slate-800">{rec.policyVersion}</span>
                      </span>
                      <span
                        className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-semibold ${
                          currentVersion
                            ? 'border-blue-200 bg-blue-50 text-blue-700'
                            : 'border-amber-200 bg-amber-50 text-amber-700'
                        }`}
                      >
                        {currentVersion && <ShieldCheck className="h-3 w-3" />}
                        {currentVersion ? 'Phiên bản hiện hành' : 'Phiên bản cũ'}
                      </span>
                    </div>
                    <p>Xác nhận: {formatConsentDateTime(rec.acceptedAt)}</p>
                    {rec.revokedAt && (
                      <p className="text-slate-500">Thu hồi: {formatConsentDateTime(rec.revokedAt)}</p>
                    )}
                  </div>

                  {isActive && (
                    <div className="flex justify-end border-t border-slate-100 pt-2.5">
                      <button
                        type="button"
                        onClick={() => setConfirmTarget(rec)}
                        className="rounded-lg px-2 py-1 text-xs font-semibold text-red-600 transition-colors hover:bg-red-50"
                      >
                        Thu hồi quyền này
                      </button>
                    </div>
                  )}
                </article>
              );
            })}
          </div>
        )}
      </main>

      <Dialog
        open={confirmTarget !== null}
        onOpenChange={(open) => {
          if (!open && busyType === null) setConfirmTarget(null);
        }}
      >
        <DialogContent className="max-w-[380px]">
          <DialogHeader>
            <DialogTitle>Thu hồi đồng ý chính sách?</DialogTitle>
            <DialogDescription>
              {confirmTarget
                ? `Bạn sắp thu hồi quyền "${confirmTitle}" (phiên bản ${confirmTarget.policyVersion}). Thao tác này sẽ ghi nhận thời điểm thu hồi vào chứng cứ pháp lý và có thể ảnh hưởng đến các tính năng cần quyền này.`
                : ''}
            </DialogDescription>
          </DialogHeader>
          <DialogFooter className="flex-col gap-2 sm:flex-col sm:justify-stretch">
            <Button
              type="button"
              variant="outline"
              disabled={busyType !== null}
              onClick={() => setConfirmTarget(null)}
              className="h-11 w-full rounded-xl border-slate-200 text-sm font-semibold text-slate-700"
            >
              Hủy
            </Button>
            <Button
              type="button"
              disabled={busyType !== null}
              onClick={() => void handleConfirmRevoke()}
              className="h-11 w-full rounded-xl bg-red-600 text-sm font-semibold text-white hover:bg-red-700"
            >
              {busyType !== null && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
              Xác nhận thu hồi
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
