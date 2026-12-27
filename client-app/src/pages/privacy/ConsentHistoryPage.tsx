import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { FileText, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import { consentApi } from '@/services/consentApi';
import type { ConsentRecord, ConsentType } from '@/services/consentApi';
import { MobileHeader } from '@/components/layout/MobileHeader';

const CONSENT_TITLES: Record<ConsentType, string> = {
  SELFIE: 'Xác minh điểm danh',
  CCCD: 'Xác minh hồ sơ CCCD (CCCD)',
  ONE_TIME_LOCATION: 'Chia sẻ toạ độ',
  FIELD_PHOTO: 'Chia sẻ ảnh trực tiếp',
};

function formatDateTime(iso?: string | null) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  const dd = String(d.getDate()).padStart(2, '0');
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const yyyy = d.getFullYear();
  const hh = String(d.getHours()).padStart(2, '0');
  const min = String(d.getMinutes()).padStart(2, '0');
  return `${dd}/${mm}/${yyyy} lúc ${hh}:${min}`;
}

export function ConsentHistoryPage() {
  const navigate = useNavigate();
  const [records, setRecords] = useState<ConsentRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyType, setBusyType] = useState<ConsentType | null>(null);

  const loadHistory = async () => {
    try {
      const data = await consentApi.listMine(false);
      setRecords(data);
    } catch {
      toast.error('Không tải được lịch sử đồng ý chính sách');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    consentApi
      .listMine(false)
      .then((data) => {
        if (!cancelled) setRecords(data);
      })
      .catch(() => {
        if (!cancelled) toast.error('Không tải được lịch sử đồng ý chính sách');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const handleRevoke = async (type: ConsentType) => {
    setBusyType(type);
    try {
      await consentApi.revoke(type);
      toast.success('Đã thu hồi quyền này');
      await loadHistory();
    } catch {
      toast.error('Không thể thu hồi quyền');
    } finally {
      setBusyType(null);
    }
  };

  return (
    <div className="flex flex-1 flex-col">
      <MobileHeader title="Lịch sử đồng ý chính sách" onBack={() => navigate(-1)} />

      <main className="flex-1 space-y-3 px-4 pt-4 pb-6">
        <p className="text-xs text-slate-500">
          Chứng cứ đồng ý &amp; thu hồi theo Luật 91/2025/QH15
        </p>

        {loading ? (
          <div className="flex items-center justify-center py-12 text-sm text-slate-500">
            <Loader2 className="mr-2 h-4 w-4 animate-spin" />
            Đang tải...
          </div>
        ) : records.length === 0 ? (
          <div className="flex flex-col items-center rounded-2xl border border-dashed border-slate-300 bg-white px-4 py-10 text-center">
            <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-slate-100 text-slate-500">
              <FileText className="h-5 w-5" />
            </span>
            <p className="mt-3 text-sm font-medium text-slate-600">
              Chưa có bản ghi đồng ý chính sách nào.
            </p>
          </div>
        ) : (
          <div className="space-y-3">
            {records.map((rec) => {
              const isActive = !rec.revokedAt;
              return (
                <article
                  key={rec.id}
                  className={`space-y-2.5 rounded-2xl border bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] ${
                    isActive ? 'border-green-200' : 'border-slate-200/80'
                  }`}
                >
                  <div className="flex items-start justify-between gap-3">
                    <p className="text-sm font-semibold text-slate-900">
                      {CONSENT_TITLES[rec.consentType] || rec.consentType}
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
                    <p>
                      Phiên bản: <span className="font-medium text-slate-800">{rec.policyVersion}</span>
                    </p>
                    <p>Xác nhận: {formatDateTime(rec.acceptedAt)}</p>
                    {rec.revokedAt && (
                      <p className="text-slate-500">Thu hồi: {formatDateTime(rec.revokedAt)}</p>
                    )}
                  </div>

                  {isActive && (
                    <div className="flex justify-end border-t border-slate-100 pt-2.5">
                      <button
                        type="button"
                        disabled={busyType === rec.consentType}
                        onClick={() => void handleRevoke(rec.consentType)}
                        className="rounded-lg px-2 py-1 text-xs font-semibold text-red-600 transition-colors hover:bg-red-50 disabled:opacity-50"
                      >
                        {busyType === rec.consentType ? 'Đang xử lý...' : 'Thu hồi quyền này'}
                      </button>
                    </div>
                  )}
                </article>
              );
            })}
          </div>
        )}
      </main>
    </div>
  );
}
