import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { ChevronLeft } from 'lucide-react';

interface MobileHeaderProps {
  title: ReactNode;
  subtitle?: ReactNode;
  backTo?: string;
  onBack?: () => void;
  backLabel?: string;
  right?: ReactNode;
}

const BACK_BUTTON_CLASS =
  'flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-slate-100 text-slate-700 transition-colors hover:bg-slate-200';

export function MobileHeader({
  title,
  subtitle,
  backTo,
  onBack,
  backLabel = 'Quay lại',
  right,
}: MobileHeaderProps) {
  return (
    <header className="sticky top-0 z-20 border-b border-slate-200/80 bg-white/95 pt-[env(safe-area-inset-top)] backdrop-blur">
      <div className="flex min-h-14 items-center gap-2.5 px-4 py-2">
        {backTo ? (
          <Link to={backTo} aria-label={backLabel} className={BACK_BUTTON_CLASS}>
            <ChevronLeft className="h-5 w-5" />
          </Link>
        ) : onBack ? (
          <button type="button" onClick={onBack} aria-label={backLabel} className={BACK_BUTTON_CLASS}>
            <ChevronLeft className="h-5 w-5" />
          </button>
        ) : null}

        <div className="min-w-0 flex-1">
          <h1 className="truncate text-base font-bold text-slate-900">{title}</h1>
          {subtitle && <div className="mt-0.5 truncate text-xs text-slate-500">{subtitle}</div>}
        </div>

        {right && <div className="flex shrink-0 items-center gap-2">{right}</div>}
      </div>
    </header>
  );
}
