import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ChevronLeft, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import { consentApi } from '@/services/consentApi';
import type { ConsentRecord, ConsentType } from '@/services/consentApi';

const CONSENT_TITLES: Record<ConsentType, string> = {
  SELFIE: 'Xác minh điểm danh',
  CCCD: 'Xác minh hồ sơ CCCD (CCCD)',
  ONE_TIME_LOCATION: 'Chia sẻ toạ độ',
  FIELD_PHOTO: 'Chia sẻ ảnh trực tiếp',
};

function formatDateTime(iso?: string | null) {
  if (!iso) return '—';
  const d = new Date(iso);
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
    loadHistory();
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
      <header className="sticky top-0 z-20 flex h-14 items-center gap-3 border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
        <button
          type="button"
          onClick={() => navigate(-1)}
          className="flex h-8 w-8 items-center justify-center rounded-lg bg-slate-100 text-slate-900"
        >
          <ChevronLeft className="h-5 w-5" />
        </button>
        <h1 className="text-base font-bold text-slate-900">Lịch sử đồng ý chính sách</h1>
      </header>

      <main className="flex-1 space-y-3.5 px-4 pt-4 pb-6">
        <p className="text-xs text-slate-500">
          Chứng cứ đồng ý &amp; thu hồi theo Luật 91/2025/QH15
        </p>

        {loading ? (
          <div className="flex items-center justify-center py-12 text-sm text-slate-500">
            <Loader2 className="mr-2 h-4 w-4 animate-spin" />
            Đang tải...
          </div>
        ) : records.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-slate-300 bg-white py-10 text-center text-xs text-slate-500">
            Chưa có bản ghi đồng ý chính sách nào.
          </div>
        ) : (
          records.map((rec) => {
            const isActive = !rec.revokedAt;
            return (
              <div
                key={rec.id}
                className="space-y-2 rounded-2xl border border-slate-200 bg-white p-4"
              >
                <p className="text-sm font-bold text-slate-900">
                  {CONSENT_TITLES[rec.consentType] || rec.consentType}
                </p>

                <div>
                  {isActive ? (
                    <span className="inline-block rounded-full border border-green-200 bg-green-50 px-2.5 py-0.5 text-[10.5px] font-semibold text-green-600">
                      Đang hiệu lực
                    </span>
                  ) : (
                    <span className="inline-block rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-[10.5px] font-semibold text-slate-500">
                      Đã thu hồi
                    </span>
                  )}
                </div>

                <div className="space-y-0.5 text-xs text-slate-600">
                  <p>Xác nhận: {formatDateTime(rec.acceptedAt)}</p>
                  {rec.revokedAt && (
                    <p className="text-slate-500">Thu hồi: {formatDateTime(rec.revokedAt)}</p>
                  )}
                </div>

                {isActive && (
                  <div className="flex justify-end pt-1">
                    <button
                      type="button"
                      disabled={busyType === rec.consentType}
                      onClick={() => handleRevoke(rec.consentType)}
                      className="text-xs font-bold text-red-600 hover:underline disabled:opacity-50"
                    >
                      {busyType === rec.consentType ? 'Đang xử lý...' : 'Thu hồi quyền này'}
                    </button>
                  </div>
                )}
              </div>
            );
          })
        )}
      </main>
    </div>
  );
}
