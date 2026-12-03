"use client";

import { useEffect, useId, type ReactNode } from "react";
import { AlertCircle, CheckCircle2, LoaderCircle, type LucideIcon } from "lucide-react";

export function EmployeePanel({
  title,
  description,
  action,
  children,
  className = "",
}: {
  title?: string;
  description?: string;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
}) {
  return (
    <section className={`rounded-2xl border border-default bg-surface p-5 shadow-sm sm:p-6 ${className}`}>
      {(title || description || action) && (
        <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
          <div>
            {title && <h2 className="text-base font-semibold tracking-tight">{title}</h2>}
            {description && <p className="mt-1 text-sm text-muted">{description}</p>}
          </div>
          {action}
        </div>
      )}
      {children}
    </section>
  );
}

export function EmployeeMetric({
  label,
  value,
  hint,
  icon: Icon,
}: {
  label: string;
  value: string | number;
  hint?: string;
  icon: LucideIcon;
}) {
  return (
    <div className="rounded-2xl border border-default bg-surface p-5 shadow-sm">
      <div className="flex items-center justify-between gap-3">
        <p className="text-xs font-semibold uppercase tracking-[0.13em] text-muted">{label}</p>
        <span className="grid h-9 w-9 place-items-center rounded-xl bg-accent-soft text-accent"><Icon size={17} /></span>
      </div>
      <p className="mt-4 text-2xl font-semibold tracking-tight">{value}</p>
      {hint && <p className="mt-1 text-xs text-muted">{hint}</p>}
    </div>
  );
}

export function StatusPill({ value }: { value: string }) {
  const normalized = value.toUpperCase();
  const tone =
    ["VERIFIED", "CLOSED", "DISMISSED", "APPROVED", "SUBMITTED", "STR_SUBMITTED", "ACTIVE", "COMPLETED"].includes(normalized)
      ? "border-emerald-200 bg-emerald-50 text-emerald-700"
      : ["REJECTED", "DEFAULTED", "FAILED", "BLOCKED"].includes(normalized)
        ? "border-rose-200 bg-rose-50 text-rose-700"
        : ["ESCALATED", "REPORTING", "UNDER_INVESTIGATION", "UNDER_REVIEW", "PENDING", "OPEN", "DRAFT"].includes(normalized)
          ? "border-amber-200 bg-amber-50 text-amber-800"
          : "border-default bg-surface-secondary text-muted";

  return (
    <span className={`inline-flex whitespace-nowrap rounded-full border px-2.5 py-1 text-[10px] font-bold tracking-wide ${tone}`}>
      {value.replaceAll("_", " ")}
    </span>
  );
}

export function EmployeeLoading({ label = "Loading workspace…" }: { label?: string }) {
  return <div className="flex min-h-48 items-center justify-center gap-3 text-sm text-muted"><LoaderCircle className="animate-spin" size={18} />{label}</div>;
}

export function EmployeeError({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="flex flex-col items-start gap-3 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
      <div className="flex items-center gap-2"><AlertCircle size={17} /><span>{message}</span></div>
      {onRetry && <button onClick={onRetry} className="rounded-lg border border-rose-300 px-3 py-1.5 text-xs font-semibold hover:bg-rose-100">Try again</button>}
    </div>
  );
}

export function EmployeeNotice({ children }: { children: ReactNode }) {
  return <div className="flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs leading-5 text-emerald-800"><CheckCircle2 size={16} className="mt-0.5 shrink-0" />{children}</div>;
}


type EmployeeConfirmDialogTone = "primary" | "warning" | "danger";

export function EmployeeConfirmDialog({
  open,
  title,
  description,
  confirmLabel,
  cancelLabel = "Cancel",
  tone = "primary",
  busy = false,
  confirmDisabled = false,
  onConfirm,
  onCancel,
  children,
}: {
  open: boolean;
  title: string;
  description: string;
  confirmLabel: string;
  cancelLabel?: string;
  tone?: EmployeeConfirmDialogTone;
  busy?: boolean;
  confirmDisabled?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
  children?: ReactNode;
}) {
  const titleId = useId();
  const descriptionId = useId();

  useEffect(() => {
    if (!open) return;

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape" && !busy) onCancel();
    }

    document.addEventListener("keydown", handleKeyDown);
    return () => document.removeEventListener("keydown", handleKeyDown);
  }, [open, busy, onCancel]);

  if (!open) return null;

  const confirmStyles: Record<EmployeeConfirmDialogTone, string> = {
    primary: "bg-[#142b4a] text-white hover:bg-[#1d3c60] focus-visible:ring-[#c6a15b]",
    warning: "bg-amber-600 text-white hover:bg-amber-700 focus-visible:ring-amber-400",
    danger: "bg-rose-600 text-white hover:bg-rose-700 focus-visible:ring-rose-400",
  };

  return (
    <div
      className="fixed inset-0 z-[100] flex items-center justify-center overflow-y-auto bg-slate-950/65 p-4 backdrop-blur-[3px]"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !busy) onCancel();
      }}
    >
      <section
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descriptionId}
        className="my-auto w-full max-w-lg overflow-hidden rounded-2xl border border-[#dce2e9] bg-white shadow-[0_24px_80px_rgba(4,15,30,0.32)] dark:border-[#34445a] dark:bg-[#101d2d]"
      >
        <div className="border-b border-default px-5 py-5 sm:px-6">
          <div className="flex items-start gap-3">
            <span className={`mt-0.5 grid h-9 w-9 shrink-0 place-items-center rounded-xl ${
              tone === "danger"
                ? "bg-rose-50 text-rose-700 dark:bg-rose-950/40 dark:text-rose-300"
                : tone === "warning"
                  ? "bg-amber-50 text-amber-700 dark:bg-amber-950/40 dark:text-amber-300"
                  : "bg-[#f6f0e4] text-[#9b742d] dark:bg-[#40351f] dark:text-[#e5c477]"
            }`}>
              <AlertCircle size={17} />
            </span>
            <div className="min-w-0">
              <h2 id={titleId} className="text-base font-semibold tracking-tight text-foreground">{title}</h2>
              <p id={descriptionId} className="mt-1.5 text-xs leading-5 text-muted">{description}</p>
            </div>
          </div>
        </div>

        {children ? <div className="space-y-3 px-5 py-5 sm:px-6">{children}</div> : null}

        <div className="flex flex-col-reverse gap-2 border-t border-default bg-surface-secondary/50 px-5 py-4 sm:flex-row sm:justify-end sm:px-6">
          <button
            type="button"
            autoFocus
            disabled={busy}
            onClick={onCancel}
            className="inline-flex min-h-10 items-center justify-center rounded-xl border border-default bg-surface px-4 text-xs font-semibold text-foreground transition hover:border-accent disabled:cursor-not-allowed disabled:opacity-50"
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            disabled={busy || confirmDisabled}
            onClick={onConfirm}
            className={`inline-flex min-h-10 items-center justify-center rounded-xl px-4 text-xs font-bold transition focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50 ${confirmStyles[tone]}`}
          >
            {busy ? "Processing…" : confirmLabel}
          </button>
        </div>
      </section>
    </div>
  );
}

export function EmptyState({ title, description }: { title: string; description: string }) {
  return <div className="rounded-xl border border-dashed border-default px-5 py-12 text-center"><p className="text-sm font-semibold">{title}</p><p className="mt-2 text-xs text-muted">{description}</p></div>;
}
