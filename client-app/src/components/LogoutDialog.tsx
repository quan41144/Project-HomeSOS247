import { Loader2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';

export type LogoutIntent = 'single' | 'all' | 'choose';

interface LogoutDialogProps {
  open: boolean;
  intent?: LogoutIntent;
  busyAction: 'device' | 'all' | null;
  onOpenChange: (open: boolean) => void;
  onLogout: (allDevices: boolean) => void;
}

export function LogoutDialog({
  open,
  intent = 'choose',
  busyAction,
  onOpenChange,
  onLogout,
}: LogoutDialogProps) {
  const busy = busyAction !== null;
  const title =
    intent === 'all'
      ? 'Đăng xuất khỏi mọi thiết bị?'
      : intent === 'single'
        ? 'Đăng xuất thiết bị này?'
        : 'Đăng xuất tài khoản';

  const description =
    intent === 'all'
      ? 'Toàn bộ phiên đăng nhập trên mọi thiết bị của tài khoản sẽ bị thu hồi ngay lập tức. Bạn sẽ cần đăng nhập lại để tiếp tục sử dụng.'
      : intent === 'single'
        ? 'Phiên đăng nhập hiện tại trên thiết bị này sẽ kết thúc. Các phiên khác (nếu có) không bị ảnh hưởng.'
        : 'Bạn muốn đăng xuất riêng trên thiết bị này hay thu hồi toàn bộ phiên trên mọi thiết bị?';

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!busy) onOpenChange(nextOpen);
      }}
    >
      <DialogContent className="max-w-[380px]">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>{description}</DialogDescription>
        </DialogHeader>
        <DialogFooter className="flex-col gap-2 sm:flex-col sm:justify-stretch">
          {intent === 'choose' && (
            <>
              <Button
                type="button"
                disabled={busy}
                onClick={() => onLogout(false)}
                className="h-11 w-full rounded-xl bg-slate-900 text-sm font-semibold text-white hover:bg-slate-800"
              >
                {busyAction === 'device' && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Đăng xuất thiết bị này
              </Button>
              <Button
                type="button"
                variant="outline"
                disabled={busy}
                onClick={() => onLogout(true)}
                className="h-11 w-full rounded-xl border-red-200 bg-red-50 text-sm font-semibold text-red-600 hover:bg-red-100 hover:text-red-700"
              >
                {busyAction === 'all' && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Đăng xuất khỏi mọi thiết bị
              </Button>
              <Button
                type="button"
                variant="ghost"
                disabled={busy}
                onClick={() => onOpenChange(false)}
                className="h-10 w-full rounded-xl text-sm font-medium text-slate-600 hover:bg-slate-100"
              >
                Hủy
              </Button>
            </>
          )}

          {intent === 'single' && (
            <>
              <Button
                type="button"
                variant="outline"
                disabled={busy}
                onClick={() => onOpenChange(false)}
                className="h-11 w-full rounded-xl border-slate-200 text-sm font-semibold text-slate-700"
              >
                Hủy
              </Button>
              <Button
                type="button"
                disabled={busy}
                onClick={() => onLogout(false)}
                className="h-11 w-full rounded-xl bg-slate-900 text-sm font-semibold text-white hover:bg-slate-800"
              >
                {busyAction === 'device' && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Đăng xuất thiết bị này
              </Button>
            </>
          )}

          {intent === 'all' && (
            <>
              <Button
                type="button"
                variant="outline"
                disabled={busy}
                onClick={() => onOpenChange(false)}
                className="h-11 w-full rounded-xl border-slate-200 text-sm font-semibold text-slate-700"
              >
                Hủy
              </Button>
              <Button
                type="button"
                disabled={busy}
                onClick={() => onLogout(true)}
                className="h-11 w-full rounded-xl bg-red-600 text-sm font-semibold text-white hover:bg-red-700"
              >
                {busyAction === 'all' && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Xác nhận đăng xuất mọi thiết bị
              </Button>
            </>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
