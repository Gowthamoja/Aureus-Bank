import type { ReactNode } from "react";
import { AlertCircle, CheckCircle2, ChevronLeft, ChevronRight, Info, LoaderCircle, RefreshCw } from "lucide-react";


export function StaffPanel({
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
    <section className={`min-w-0 rounded-2xl border border-[#e2e7ed] bg-white p-5 shadow-[0_5px_22px_rgba(18,35,57,0.035)] dark:border-[#29384c] dark:bg-[#101d2d] sm:p-6 ${className}`}>
      {(title || description || action) && (
        <div className="mb-5 flex flex-wrap items-start justify-between gap-3 border-b border-[#edf0f3] pb-4 dark:border-[#29384c]">
          <div className="min-w-0">
            {title && <h2 className="text-sm font-semibold tracking-tight text-[#17283d] dark:text-[#edf1f7]">{title}</h2>}
            {description && <p className="mt-1 text-[11px] leading-5 text-slate-500 dark:text-slate-400">{description}</p>}
          </div>
          {action}
        </div>
      )}
      {children}
    </section>
  );
}

export function WorkspaceHeading({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow: string;
  title: string;
  description: string;
  action?: ReactNode;
}) {
  return (
    <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
      <div className="min-w-0">
        <p className="text-[9px] font-bold uppercase tracking-[0.2em] text-accent">{eyebrow}</p>
        <h1 className="mt-1 font-serif text-3xl tracking-tight text-foreground sm:text-[34px]">{title}</h1>
        <p className="mt-2 max-w-2xl text-sm leading-6 text-muted">{description}</p>
      </div>
      {action ? <div className="shrink-0">{action}</div> : null}
    </div>
  );
}

export function WorkspaceNotice({
  kind,
  children,
}: {
  kind: "success" | "error" | "info";
  children: ReactNode;
}) {
  const styles = {
    success: "border-emerald-200 bg-emerald-50 text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/35 dark:text-emerald-200",
    error: "border-rose-200 bg-rose-50 text-rose-800 dark:border-rose-900 dark:bg-rose-950/35 dark:text-rose-200",
    info: "border-sky-200 bg-sky-50 text-sky-800 dark:border-sky-900 dark:bg-sky-950/35 dark:text-sky-200",
  }[kind];
  const Icon = kind === "success" ? CheckCircle2 : kind === "error" ? AlertCircle : Info;
  return (
    <div role={kind === "error" ? "alert" : "status"} className={`flex items-start gap-2 rounded-xl border px-4 py-3 text-xs leading-5 ${styles}`}>
      <Icon size={15} className="mt-0.5 shrink-0" />
      <div>{children}</div>
    </div>
  );
}

export function WorkspacePagination({
  page,
  onPageChange,
  disabled = false,
}: {
  page: { number: number; totalPages: number; totalElements: number; size: number };
  onPageChange: (nextPage: number) => void;
  disabled?: boolean;
}) {
  const totalPages = Math.max(page.totalPages || 0, 1);
  const start = page.totalElements === 0 ? 0 : page.number * page.size + 1;
  const end = Math.min((page.number + 1) * page.size, page.totalElements);
  return (
    <div className="flex flex-col gap-3 border-t border-default pt-4 sm:flex-row sm:items-center sm:justify-between">
      <p className="text-[10px] text-muted">Showing <span className="font-semibold text-foreground">{start}–{end}</span> of <span className="font-semibold text-foreground">{page.totalElements}</span> records</p>
      <div className="flex items-center gap-2">
        <button type="button" disabled={disabled || page.number <= 0} onClick={() => onPageChange(page.number - 1)} className="inline-flex items-center gap-1 rounded-lg border border-default bg-surface px-3 py-2 text-[10px] font-semibold text-muted transition hover:border-accent hover:text-foreground disabled:cursor-not-allowed disabled:opacity-40"><ChevronLeft size={13} /> Previous</button>
        <span className="min-w-[76px] text-center text-[10px] font-medium tabular-nums text-muted">Page {Math.min(page.number + 1, totalPages)} / {totalPages}</span>
        <button type="button" disabled={disabled || page.number + 1 >= totalPages} onClick={() => onPageChange(page.number + 1)} className="inline-flex items-center gap-1 rounded-lg border border-default bg-surface px-3 py-2 text-[10px] font-semibold text-muted transition hover:border-accent hover:text-foreground disabled:cursor-not-allowed disabled:opacity-40">Next <ChevronRight size={13} /></button>
      </div>
    </div>
  );
}

export function RefreshButton({ onClick, loading = false }: { onClick: () => void; loading?: boolean }) {
  return <button type="button" onClick={onClick} disabled={loading} className="inline-flex items-center gap-2 rounded-lg border border-default bg-surface px-3 py-2 text-[10px] font-semibold text-muted transition hover:border-accent hover:text-foreground disabled:opacity-50"><RefreshCw size={13} className={loading ? "animate-spin" : ""} /> Refresh</button>;
}

export function WorkspaceLoading({ label }: { label: string }) {
  return <div className="flex min-h-[240px] flex-col items-center justify-center rounded-2xl border border-default bg-surface px-5 text-center"><span className="grid h-11 w-11 place-items-center rounded-2xl bg-accent-soft text-accent"><LoaderCircle size={20} className="animate-spin" /></span><p className="mt-4 text-sm font-semibold text-foreground">{label}</p><p className="mt-1 text-xs text-muted">Please wait while the banking service responds.</p></div>;
}
