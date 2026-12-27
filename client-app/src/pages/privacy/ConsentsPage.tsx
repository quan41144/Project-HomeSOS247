import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ChevronRight, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { useAuth } from '@/hooks/useAuth';
import { consentApi, CURRENT_POLICY_VERSION } from '@/services/consentApi';
import type { ConsentRecord, ConsentType } from '@/services/consentApi';
import { MobileHeader } from '@/components/layout/MobileHeader';
import { Button } from '@/components/ui/button';
import { Checkbox } from '@/components/ui/checkbox';

interface ConsentItemConfig {
  type: ConsentType;
  title: string;
  lines: string[];
}

const CUSTOMER_ITEMS: ConsentItemConfig[] = [
  {
    type: 'ONE_TIME_LOCATION',
    title: 'Chia sẻ tọa độ',
    lines: [
      'Chia sẻ toạ độ với người khác để biết bạn đang ở đâu trong thời điểm hiện tại.',
      'Không theo dõi GPS.',
      'Bạn có thể xoá bất cứ lúc nào, đây là quyền của bạn.',
    ],
  },
  {
    type: 'FIELD_PHOTO',
    title: 'Chia sẻ ảnh trực tiếp',
    lines: [
      'Lưu ảnh thiết bị trước và sau khi sửa chữa làm bằng chứng nghiệm thu và đối chiếu bảo hành.',
    ],
  },
];

const STAFF_ITEMS: ConsentItemConfig[] = [
  {
    type: 'CCCD',
    title: 'Xác minh hồ sơ CCCD (CCCD)',
    lines: [
      'Số CCCD được mã hóa AES-256-GCM; ảnh tạm tự động xóa ngay sau khi quản trị viên duyệt hoặc sau 7 ngày.',
    ],
  },
  {
    type: 'SELFIE',
    title: 'Xác minh điểm danh',
    lines: [
      'Ảnh Selfie điểm danh đầu ca phục vụ hậu kiểm. Tự động xóa sau 90 ngày.',
    ],
  },
];

export function ConsentsPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const items = user?.role === 'STAFF' ? STAFF_ITEMS : CUSTOMER_ITEMS;

  const [records, setRecords] = useState<ConsentRecord[]>([]);
  // BẮT BUỘC khởi tạo chưa tick sẵn theo Luật 91/2025/QH15
  const [checkedMap, setCheckedMap] = useState<Record<string, boolean>>({});
  const [loading, setLoading] = useState(true);
  const [busyType, setBusyType] = useState<ConsentType | null>(null);

  const fetchConsents = async () => {
    try {
      const data = await consentApi.listMine(false);
      setRecords(data);
    } catch {
      toast.error('Không tải được trạng thái quyền riêng tư');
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
        if (!cancelled) toast.error('Không tải được trạng thái quyền riêng tư');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const getActiveRecord = (type: ConsentType) =>
    records.find((r) => r.consentType === type && !r.revokedAt);

  const handleAccept = async (type: ConsentType) => {
    if (!checkedMap[type]) {
      toast.error('Vui lòng tích vào ô xác nhận trước khi bấm đồng ý');
      return;
    }
    setBusyType(type);
    try {
      await consentApi.accept(type, CURRENT_POLICY_VERSION);
      toast.success('Đã xác nhận đồng ý');
      await fetchConsents();
    } catch (err) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || 'Không thể lưu đồng ý'
        : 'Không thể lưu đồng ý';
      toast.error(msg);
    } finally {
      setBusyType(null);
    }
  };

  const handleRevoke = async (type: ConsentType) => {
    setBusyType(type);
    try {
      await consentApi.revoke(type);
      setCheckedMap((prev) => ({ ...prev, [type]: false }));
      toast.success('Đã thu hồi quyền này');
      await fetchConsents();
    } catch {
      toast.error('Không thể thu hồi quyền');
    } finally {
      setBusyType(null);
    }
  };

  const historyPath =
    user?.role === 'STAFF' ? '/staff/consents/history' : '/customer/consents/history';

  return (
    <div className="flex flex-1 flex-col">
      <MobileHeader title="Quyền riêng tư" onBack={() => navigate(-1)} />

      <main className="flex-1 space-y-4 px-4 pt-4 pb-6">
        <div className="rounded-2xl border border-slate-200/80 bg-white px-4 py-3 text-xs leading-relaxed text-slate-600">
          Màn hình <span className="font-semibold text-slate-800">không chọn sẵn</span> ô đồng ý theo
          Luật 91/2025/QH15. Bạn chủ động tích xác nhận trước khi đồng ý và có thể thu hồi bất cứ lúc
          nào.{' '}
          <span className="font-medium text-slate-500">Phiên bản chính sách: {CURRENT_POLICY_VERSION}</span>
        </div>

        {loading ? (
          <div className="flex items-center justify-center py-12 text-sm text-slate-500">
            <Loader2 className="mr-2 h-4 w-4 animate-spin" />
            Đang tải...
          </div>
        ) : (
          <>
            {items.map((item) => {
              const active = getActiveRecord(item.type);
              const isChecked = active ? true : !!checkedMap[item.type];
              const isBusy = busyType === item.type;

              return (
                <section
                  key={item.type}
                  className={`space-y-3 rounded-2xl border bg-white p-4 shadow-[0_1px_2px_rgba(15,23,42,0.03)] ${
                    active ? 'border-green-200' : 'border-slate-200/80'
                  }`}
                >
                  <div className="flex items-start gap-3">
                    <Checkbox
                      id={`consent-${item.type}`}
                      checked={isChecked}
                      disabled={!!active || isBusy}
                      onCheckedChange={(v) =>
                        setCheckedMap((prev) => ({ ...prev, [item.type]: v === true }))
                      }
                      className="mt-0.5 h-5 w-5 rounded-md border-slate-300 data-checked:border-blue-600 data-checked:bg-blue-600"
                    />
                    <div className="min-w-0 flex-1 space-y-1.5">
                      <label
                        htmlFor={`consent-${item.type}`}
                        className="block text-sm font-semibold text-slate-900"
                      >
                        {item.title}
                      </label>
                      {active ? (
                        <span className="inline-flex rounded-full border border-green-200 bg-green-50 px-2.5 py-0.5 text-[11px] font-semibold text-green-700">
                          Đang hiệu lực
                        </span>
                      ) : (
                        <span className="inline-flex rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-[11px] font-semibold text-slate-600">
                          Chưa đồng ý
                        </span>
                      )}
                    </div>
                  </div>

                  <div className="space-y-1 pl-8 text-xs leading-relaxed text-slate-500">
                    {item.lines.map((line, i) => (
                      <p key={i}>{line}</p>
                    ))}
                  </div>

                  {active ? (
                    <Button
                      type="button"
                      variant="outline"
                      disabled={isBusy}
                      onClick={() => void handleRevoke(item.type)}
                      className="h-11 w-full rounded-xl border-red-200 bg-red-50 text-sm font-semibold text-red-600 hover:bg-red-100 hover:text-red-700"
                    >
                      {isBusy && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                      Thu hồi quyền này
                    </Button>
                  ) : (
                    <Button
                      type="button"
                      variant="outline"
                      disabled={isBusy}
                      onClick={() => void handleAccept(item.type)}
                      className="h-11 w-full rounded-xl border-blue-200 bg-blue-50 text-sm font-semibold text-blue-700 hover:bg-blue-100 hover:text-blue-800"
                    >
                      {isBusy && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                      Xác nhận đồng ý mục này
                    </Button>
                  )}
                </section>
              );
            })}

            <Link
              to={historyPath}
              className="flex items-center justify-between rounded-2xl border border-slate-200/80 bg-white px-4 py-3.5 text-sm font-medium text-blue-700 transition-colors hover:bg-blue-50/40"
            >
              <span>Xem lịch sử đồng ý chính sách</span>
              <ChevronRight className="h-4 w-4 text-slate-400" />
            </Link>
          </>
        )}
      </main>
    </div>
  );
}
