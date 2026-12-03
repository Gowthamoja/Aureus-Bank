"use client";

import type { ReactNode } from "react";
import type { LucideIcon } from "lucide-react";
import { AlertCircle, CheckCircle2, LoaderCircle } from "lucide-react";

export function CustomerPageHeading({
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
    <div className="mb-6 flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
      <div className="min-w-0">
        <p className="text-[10px] font-bold uppercase tracking-[0.2em] text-[#a88443]">{eyebrow}</p>
        <h1 className="mt-2 text-2xl font-semibold tracking-tight text-foreground sm:text-[30px]">{title}</h1>
        <p className="mt-2 max-w-2xl text-sm leading-6 text-muted">{description}</p>
      </div>
      {action}
    </div>
  );
}

export function CustomerPanel({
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
    <section className={`min-w-0 rounded-2xl border border-default bg-surface p-5 shadow-[0_5px_22px_rgba(18,35,57,0.035)] sm:p-6 ${className}`}>
      {(title || description || action) && (
        <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            {title && <h2 className="text-sm font-semibold tracking-tight text-foreground">{title}</h2>}
            {description && <p className="mt-1 text-xs leading-5 text-muted">{description}</p>}
          </div>
          {action}
        </div>
      )}
      {children}
    </section>
  );
}

export function CustomerMetricCard({
  label,
  value,
  detail,
  icon: Icon,
  tone = "blue",
}: {
  label: string;
  value: ReactNode;
  detail: string;
  icon: LucideIcon;
  tone?: "blue" | "gold" | "green" | "violet";
}) {
  const tones = {
    blue: "bg-[#edf3fa] text-[#557ba7] dark:bg-[#20364f] dark:text-[#a7c5e7]",
    gold: "bg-[#f6f0e4] text-[#9b742d] dark:bg-[#40351f] dark:text-[#e5c477]",
    green: "bg-[#eaf3ee] text-[#43836b] dark:bg-[#1d3b32] dark:text-[#80c4a4]",
    violet: "bg-[#f0eef8] text-[#7766a5] dark:bg-[#302b46] dark:text-[#b8a9e5]",
  };

  return (
    <article className="rounded-2xl border border-default bg-surface p-5 shadow-[0_5px_22px_rgba(18,35,57,0.035)]">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-xs font-medium text-muted">{label}</p>
          <div className="mt-3 min-w-0 text-[25px] font-semibold tracking-tight text-foreground">{value}</div>
        </div>
        <span className={`grid h-10 w-10 shrink-0 place-items-center rounded-xl ${tones[tone]}`}><Icon size={19} strokeWidth={1.8} /></span>
      </div>
      <p className="mt-3 text-[11px] leading-5 text-muted">{detail}</p>
    </article>
  );
}

export function CustomerStatusPill({ value }: { value: string }) {
  const normalized = value.toUpperCase();
  const tone =
    ["VERIFIED", "ACTIVE", "COMPLETED", "PAID", "APPROVED", "CONFIGURED"].includes(normalized)
      ? "border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-300"
      : ["REJECTED", "FAILED", "BLOCKED", "DEFAULTED", "LOCKED"].includes(normalized)
        ? "border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-300"
        : ["PENDING", "PENDING_APPROVAL", "UNDER_REVIEW", "APPLIED", "APPROVED_PENDING_DISBURSEMENT", "REQUIRES_CORRECTION", "OVERDUE", "SETUP_REQUIRED", "FROZEN"].includes(normalized)
          ? "border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-900 dark:bg-amber-950/40 dark:text-amber-300"
          : "border-default bg-surface-secondary text-muted";

  return <span className={`inline-flex max-w-full items-center rounded-full border px-2.5 py-1 text-[10px] font-bold tracking-wide ${tone}`}>{value.replaceAll("_", " ")}</span>;
}

export function CustomerLoading({ label = "Loading your banking information…" }: { label?: string }) {
  return <div className="flex min-h-40 items-center justify-center gap-3 text-sm text-muted"><LoaderCircle size={18} className="animate-spin" />{label}</div>;
}

export function CustomerError({
  message,
  onRetry,
}: {
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div role="alert" className="flex flex-col items-start gap-3 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800 dark:border-rose-900/60 dark:bg-rose-950/30 dark:text-rose-200">
      <div className="flex items-start gap-2"><AlertCircle size={17} className="mt-0.5 shrink-0" /><span>{message}</span></div>
      {onRetry && <button type="button" onClick={onRetry} className="rounded-lg border border-rose-300 px-3 py-1.5 text-xs font-semibold hover:bg-rose-100 dark:border-rose-800 dark:hover:bg-rose-900/40">Try again</button>}
    </div>
  );
}

export function CustomerSuccessNotice({ children }: { children: ReactNode }) {
  return <div role="status" className="flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-xs leading-5 text-emerald-800 dark:border-emerald-900/60 dark:bg-emerald-950/30 dark:text-emerald-200"><CheckCircle2 size={16} className="mt-0.5 shrink-0" />{children}</div>;
}

export function formatCustomerMoney(value: number | string | null | undefined) {
  const amount = Number(value ?? 0);
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 2,
  }).format(Number.isFinite(amount) ? amount : 0);
}

export function formatCustomerDate(value: string | null | undefined) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return date.toLocaleString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}
