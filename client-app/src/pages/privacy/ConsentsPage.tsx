import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ChevronLeft, Loader2 } from 'lucide-react';
import { toast } from 'sonner';
import axios from 'axios';
import { useAuth } from '@/contexts/AuthContext';
import { consentApi, CURRENT_POLICY_VERSION } from '@/services/consentApi';
import type { ConsentRecord, ConsentType } from '@/services/consentApi';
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
    fetchConsents();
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
      <header className="sticky top-0 z-20 flex h-14 items-center gap-3 border-b border-slate-200 bg-white px-4 pt-[env(safe-area-inset-top)]">
        <button
          type="button"
          onClick={() => navigate(-1)}
          className="flex h-8 w-8 items-center justify-center rounded-lg bg-slate-100 text-slate-900"
        >
          <ChevronLeft className="h-5 w-5" />
        </button>
        <h1 className="text-base font-bold text-slate-900">Quyền riêng tư</h1>
      </header>

      <main className="flex-1 space-y-4 px-4 pt-5 pb-6">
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
                <div
                  key={item.type}
                  className="space-y-3.5 rounded-[14px] border border-slate-200 bg-white p-4"
                >
                  <div className="flex items-start gap-3">
                    <Checkbox
                      id={`consent-${item.type}`}
                      checked={isChecked}
                      disabled={!!active || isBusy}
                      onCheckedChange={(v) =>
                        setCheckedMap((prev) => ({ ...prev, [item.type]: v === true }))
                      }
                      className="mt-0.5 h-5 w-5 rounded-[5px] border-slate-300"
                    />
                    <div className="space-y-1">
                      <label
                        htmlFor={`consent-${item.type}`}
                        className="block cursor-pointer text-[13.5px] font-bold text-slate-900"
                      >
                        {item.title}
                      </label>
                      {active ? (
                        <span className="inline-block rounded-full border border-green-200 bg-green-50 px-2.5 py-0.5 text-[10px] font-semibold text-green-600">
                          Đang hiệu lực
                        </span>
                      ) : (
                        <span className="inline-block rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-[10px] font-semibold text-slate-500">
                          Chưa đồng ý
                        </span>
                      )}
                    </div>
                  </div>

                  <div className="space-y-0.5 text-xs leading-relaxed text-slate-500">
                    {item.lines.map((line, i) => (
                      <p key={i}>{line}</p>
                    ))}
                  </div>

                  {active ? (
                    <Button
                      type="button"
                      variant="outline"
                      disabled={isBusy}
                      onClick={() => handleRevoke(item.type)}
                      className="h-[42px] w-full rounded-[10px] border-red-200 bg-red-50 text-[13px] font-semibold text-red-600 hover:bg-red-100 hover:text-red-700"
                    >
                      {isBusy && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                      Thu hồi quyền này
                    </Button>
                  ) : (
                    <Button
                      type="button"
                      variant="outline"
                      disabled={isBusy}
                      onClick={() => handleAccept(item.type)}
                      className="h-[42px] w-full rounded-[10px] border-blue-200 bg-blue-50 text-[13px] font-semibold text-blue-600 hover:bg-blue-100 hover:text-blue-700"
                    >
                      {isBusy && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                      Xác nhận đồng ý mục này
                    </Button>
                  )}
                </div>
              );
            })}

            <div className="pt-1 text-center">
              <Link
                to={historyPath}
                className="text-xs font-semibold text-blue-600 hover:underline"
              >
                Xem lịch sử các phiên bản chính sách đã đồng ý →
              </Link>
            </div>
          </>
        )}
      </main>
    </div>
  );
}
