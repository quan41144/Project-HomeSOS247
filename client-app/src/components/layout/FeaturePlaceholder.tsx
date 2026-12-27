import { Hourglass } from 'lucide-react';
import { MobileHeader } from './MobileHeader';

export function FeaturePlaceholder({
  title,
  description,
}: {
  title: string;
  description: string;
}) {
  return (
    <div className="flex flex-1 flex-col">
      <MobileHeader title={title} />
      <main className="px-4 pt-5 pb-6">
        <div className="flex flex-col items-center rounded-2xl border border-dashed border-slate-300 bg-white px-5 py-12 text-center">
          <span className="flex h-12 w-12 items-center justify-center rounded-2xl bg-blue-50 text-blue-600">
            <Hourglass className="h-5 w-5" />
          </span>
          <p className="mt-3 text-sm font-semibold text-slate-900">Sẽ hoàn thiện ở sprint tiếp theo</p>
          <p className="mt-1 max-w-[280px] text-xs leading-relaxed text-slate-500">{description}</p>
        </div>
      </main>
    </div>
  );
}
