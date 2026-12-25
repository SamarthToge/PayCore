import { AlertCircle, CheckCircle2, X } from 'lucide-react';

export function StatusBanner({ error, success, onDismiss }) {
  if (!error && !success) return null;

  const isError = Boolean(error);
  return (
    <div
      className={`flex items-start justify-between gap-3 px-4 py-3 rounded-xl border text-sm ${
        isError
          ? 'bg-error-container/30 border-error/30 text-error'
          : 'bg-primary-container/15 border-primary/30 text-primary'
      }`}
      role={isError ? 'alert' : 'status'}
    >
      <div className="flex items-start gap-2.5">
        {isError ? (
          <AlertCircle className="w-4 h-4 mt-0.5 shrink-0" />
        ) : (
          <CheckCircle2 className="w-4 h-4 mt-0.5 shrink-0" />
        )}
        <span>{error || success}</span>
      </div>
      {onDismiss && (
        <button
          type="button"
          onClick={onDismiss}
          className="p-0.5 rounded hover:bg-white/10 transition-colors shrink-0"
          aria-label="Dismiss notification"
        >
          <X className="w-4 h-4" />
        </button>
      )}
    </div>
  );
}
