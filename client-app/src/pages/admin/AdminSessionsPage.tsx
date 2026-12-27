import { DeviceSessionsPanel } from '@/components/DeviceSessionsPanel';

export function AdminSessionsPage() {
  return (
    <div className="space-y-5">
      <div>
        <h2 className="text-xl font-extrabold text-slate-900">Thiết bị đăng nhập</h2>
        <p className="mt-0.5 text-xs text-slate-500">
          Theo dõi các thiết bị đã đăng nhập vào tài khoản quản trị và đăng xuất khỏi thiết bị không
          còn sử dụng. Mỗi tài khoản chỉ có 1 phiên hoạt động tại một thời điểm.
        </p>
      </div>
      <DeviceSessionsPanel className="max-w-3xl" />
    </div>
  );
}
