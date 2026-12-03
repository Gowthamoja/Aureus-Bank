"use client";

import { useCallback, useEffect, useState } from "react";
import type { ReactNode } from "react";
import { AmlCaseOversight } from "@/components/admin/aml-case-oversight";
import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  LoaderCircle,
  RefreshCw,
  RotateCcw,
  X,
} from "lucide-react";

type RiskTab = "fraud" | "aml" | "cases" | "delivery";
type Page<T> = {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
};

type FraudCase = {
  transactionId: string;
  transactionType: string;
  fromAccountNumber: string | null;
  toAccountNumber: string | null;
  amount: number;
  fraudScore: number | null;
  fraudStatus: string;
  transactionStatus: string;
  createdAt: string;
  fraudReasons: string[];
};

type ComplianceSummary = {
  totalAlerts: number;
  openAlerts: number;
  underInvestigationAlerts: number;
  escalatedAlerts: number;
  reportingAlerts: number;
  strSubmittedAlerts: number;
  closedAlerts: number;
  dismissedAlerts: number;
};

type AmlOutboxSummary = {
  pendingEvents: number;
  retryingEvents: number;
  failedEvents: number;
  processedEvents: number;
};

type AmlOutboxEvent = {
  id: string;
  transactionId: string;
  status: string;
  attemptCount: number;
  nextAttemptAt: string | null;
  lastError: string | null;
  createdAt: string;
  processedAt: string | null;
};

const PAGE_SIZE = 20;
const EMPTY_COMPLIANCE: ComplianceSummary = {
  totalAlerts: 0,
  openAlerts: 0,
  underInvestigationAlerts: 0,
  escalatedAlerts: 0,
  reportingAlerts: 0,
  strSubmittedAlerts: 0,
  closedAlerts: 0,
  dismissedAlerts: 0,
};
const EMPTY_OUTBOX: AmlOutboxSummary = {
  pendingEvents: 0,
  retryingEvents: 0,
  failedEvents: 0,
  processedEvents: 0,
};
const EMPTY_PAGE = <T,>(): Page<T> => ({ content: [], totalElements: 0, totalPages: 0, number: 0, size: PAGE_SIZE });

async function apiRequest<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, {
    ...init,
    cache: "no-store",
    headers: {
      ...(init?.headers || {}),
      ...(init?.body ? { "Content-Type": "application/json" } : {}),
    },
  });
  const body: unknown = await response.json().catch(() => null);
  if (!response.ok) {
    const message = body && typeof body === "object" && "message" in body && typeof body.message === "string"
      ? body.message
      : `Request failed (${response.status}).`;
    throw new Error(message);
  }
  return body as T;
}

function formatCount(value: number): string {
  return Number(value || 0).toLocaleString("en-IN");
}

function formatCurrency(value: number): string {
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(Number(value || 0));
}

function formatDate(value?: string | null): string {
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

function humanize(value: string): string {
  return value.replaceAll("_", " ").toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase());
}

function StatusBadge({ status }: { status: string }) {
  const value = status.toUpperCase();
  const positive = ["COMPLETED", "CLOSED", "SUBMITTED", "PROCESSED", "APPROVED"].includes(value);
  const warning = ["PENDING", "OPEN", "HOLD", "UNDER_INVESTIGATION", "ESCALATED", "REPORTING", "PREPARED", "RETRYING", "DRAFT"].includes(value);
  const styles = positive
    ? "border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-300"
    : warning
      ? "border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-900 dark:bg-amber-950/40 dark:text-amber-300"
      : "border-slate-200 bg-slate-100 text-slate-600 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300";
  return <span className={`inline-flex whitespace-nowrap rounded-full border px-2.5 py-1 text-[10px] font-semibold ${styles}`}>{humanize(value)}</span>;
}

function Panel({ title, subtitle, action, children }: { title: string; subtitle?: string; action?: ReactNode; children: ReactNode }) {
  return (
    <section className="rounded-2xl border border-default bg-surface p-5 shadow-[0_8px_28px_rgba(18,35,57,0.04)] sm:p-6">
      <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-[15px] font-semibold text-foreground">{title}</h2>
          {subtitle && <p className="mt-1 text-xs leading-5 text-muted">{subtitle}</p>}
        </div>
        {action}
      </div>
      {children}
    </section>
  );
}

function EmptyState({ title, description }: { title: string; description: string }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-default px-5 py-10 text-center">
      <CheckCircle2 size={24} className="text-emerald-600" />
      <p className="mt-3 text-sm font-semibold text-foreground">{title}</p>
      <p className="mt-1 max-w-sm text-xs leading-5 text-muted">{description}</p>
    </div>
  );
}

function Pager({ page, onChange, disabled }: { page: Page<unknown>; onChange: (next: number) => void; disabled: boolean }) {
  const totalPages = Math.max(1, Number(page.totalPages) || 0);
  const currentPage = page.totalPages > 0 ? page.number + 1 : 1;
  const firstRecord = page.totalElements > 0 ? page.number * page.size + 1 : 0;
  const lastRecord = page.totalElements > 0
    ? Math.min((page.number + 1) * page.size, page.totalElements)
    : 0;

  return (
    <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-default pt-4">
      <p className="text-[11px] text-muted">
        Showing {formatCount(firstRecord)}–{formatCount(lastRecord)} of {formatCount(page.totalElements)} records
      </p>
      <div className="flex items-center gap-2">
        <button
          type="button"
          disabled={disabled || page.number <= 0 || page.totalPages <= 1}
          onClick={() => onChange(Math.max(0, page.number - 1))}
          className="inline-flex h-9 items-center gap-1 rounded-lg border border-default px-3 text-xs font-medium disabled:cursor-not-allowed disabled:opacity-40"
        >
          <ArrowLeft size={13} /> Previous
        </button>
        <span className="min-w-20 text-center text-[11px] text-muted">
          Page {currentPage} / {totalPages}
        </span>
        <button
          type="button"
          disabled={disabled || page.totalPages <= 1 || page.number >= page.totalPages - 1}
          onClick={() => onChange(Math.min(page.totalPages - 1, page.number + 1))}
          className="inline-flex h-9 items-center gap-1 rounded-lg border border-default px-3 text-xs font-medium disabled:cursor-not-allowed disabled:opacity-40"
        >
          Next <ArrowRight size={13} />
        </button>
      </div>
    </div>
  );
}

function Metric({ label, value, note, tone = "gold" }: { label: string; value: string; note: string; tone?: "gold" | "blue" | "green" | "rose" }) {
  const tones = {
    gold: "bg-[#f5eddc] text-[#98753a] dark:bg-[#49391e] dark:text-[#e8d2a1]",
    blue: "bg-[#e8eff8] text-[#557ca8] dark:bg-[#20364f] dark:text-[#91b6df]",
    green: "bg-[#e6f2ec] text-[#43836b] dark:bg-[#1d3b32] dark:text-[#80c4a4]",
    rose: "bg-[#f8e9e9] text-[#ad6262] dark:bg-[#432b32] dark:text-[#e7a1a1]",
  };
  return (
    <article className="rounded-2xl border border-default bg-surface p-4">
      <p className="text-[11px] font-medium text-muted">{label}</p>
      <p className="mt-2 text-2xl font-semibold tracking-tight text-foreground">{value}</p>
      <p className="mt-1 text-[10px] leading-4 text-muted">{note}</p>
      <span className={`mt-3 inline-flex h-1.5 w-10 rounded-full ${tones[tone]}`} />
    </article>
  );
}

export function RiskComplianceManagement() {
  const [tab, setTab] = useState<RiskTab>("fraud");
  const [fraudPageNumber, setFraudPageNumber] = useState(0);
  const [fraudPage, setFraudPage] = useState<Page<FraudCase>>(EMPTY_PAGE<FraudCase>());
  const [fraudLoading, setFraudLoading] = useState(true);
  const [fraudError, setFraudError] = useState("");
  const [compliance, setCompliance] = useState<ComplianceSummary>(EMPTY_COMPLIANCE);
  const [outboxSummary, setOutboxSummary] = useState<AmlOutboxSummary>(EMPTY_OUTBOX);
  const [summaryLoading, setSummaryLoading] = useState(true);
  const [summaryError, setSummaryError] = useState("");
  const [outboxPageNumber, setOutboxPageNumber] = useState(0);
  const [outboxPage, setOutboxPage] = useState<Page<AmlOutboxEvent>>(EMPTY_PAGE<AmlOutboxEvent>());
  const [outboxLoading, setOutboxLoading] = useState(false);
  const [outboxError, setOutboxError] = useState("");
  const [actionError, setActionError] = useState("");
  const [notice, setNotice] = useState("");
  const [retryIntent, setRetryIntent] = useState<AmlOutboxEvent | null>(null);
  const [actionLoading, setActionLoading] = useState(false);

  const loadSummary = useCallback(async () => {
    setSummaryLoading(true);
    setSummaryError("");
    try {
      const [complianceResult, outboxResult] = await Promise.all([
        apiRequest<ComplianceSummary>("/api/admin/compliance/alerts/dashboard"),
        apiRequest<AmlOutboxSummary>("/api/admin/compliance/aml-outbox/summary"),
      ]);
      setCompliance({ ...EMPTY_COMPLIANCE, ...complianceResult });
      setOutboxSummary({ ...EMPTY_OUTBOX, ...outboxResult });
    } catch (error) {
      setSummaryError(error instanceof Error ? error.message : "Unable to load risk summaries.");
    } finally {
      setSummaryLoading(false);
    }
  }, []);

  const loadFraud = useCallback(async () => {
    setFraudLoading(true);
    setFraudError("");
    try {
      const result = await apiRequest<Page<FraudCase>>(`/api/admin/fraud/review-queue?page=${fraudPageNumber}&size=${PAGE_SIZE}`);
      setFraudPage({ ...EMPTY_PAGE<FraudCase>(), ...result, content: Array.isArray(result.content) ? result.content : [] });
    } catch (error) {
      setFraudError(error instanceof Error ? error.message : "Unable to load held transactions.");
    } finally {
      setFraudLoading(false);
    }
  }, [fraudPageNumber]);

  const loadOutbox = useCallback(async () => {
    setOutboxLoading(true);
    setOutboxError("");
    try {
      const result = await apiRequest<Page<AmlOutboxEvent>>(`/api/admin/compliance/aml-outbox/failed?page=${outboxPageNumber}&size=${PAGE_SIZE}`);
      setOutboxPage({ ...EMPTY_PAGE<AmlOutboxEvent>(), ...result, content: Array.isArray(result.content) ? result.content : [] });
    } catch (error) {
      setOutboxError(error instanceof Error ? error.message : "Unable to load failed AML events.");
    } finally {
      setOutboxLoading(false);
    }
  }, [outboxPageNumber]);

  useEffect(() => { void Promise.resolve().then(loadSummary); }, [loadSummary]);
  useEffect(() => { void Promise.resolve().then(loadFraud); }, [loadFraud]);
  useEffect(() => { void Promise.resolve().then(loadOutbox); }, [loadOutbox]);

  async function submitRetry() {
    if (!retryIntent) return;
    setActionLoading(true);
    setActionError("");
    setNotice("");
    try {
      await apiRequest(`/api/admin/compliance/aml-outbox/${encodeURIComponent(retryIntent.id)}/retry`, { method: "POST" });
      setNotice("AML event retry has been requested.");
      setRetryIntent(null);
      await Promise.all([loadOutbox(), loadSummary()]);
    } catch (error) {
      setActionError(error instanceof Error ? error.message : "Unable to retry the AML event.");
    } finally {
      setActionLoading(false);
    }
  }

  const tabs: { id: RiskTab; label: string; description: string }[] = [
    { id: "fraud", label: "Fraud monitoring", description: "Held transactions" },
    { id: "aml", label: "AML oversight", description: "Monitoring indicators" },
    { id: "cases", label: "Investigation cases", description: "Read-only case dossiers" },
    { id: "delivery", label: "Event delivery", description: "AML outbox health" },
  ];

  return (
    <div className="space-y-6">
      <section className="portal-hero-card relative overflow-hidden rounded-[26px] px-6 py-7 sm:px-8">
        <div className="pointer-events-none absolute -right-10 -top-24 h-64 w-64 rounded-full border border-[#d4b878]/20" />
        <div className="relative flex flex-col justify-between gap-5 lg:flex-row lg:items-end">
          <div>
            <p className="portal-hero-eyebrow text-[10px] font-bold tracking-[0.22em] text-[#dfc78f]">RISK, FRAUD & COMPLIANCE</p>
            <h2 className="mt-3 max-w-2xl font-serif text-3xl tracking-tight sm:text-[34px]">Operational risk, clearly separated.</h2>
            <p className="portal-hero-muted mt-2 max-w-2xl text-sm leading-6 text-slate-300">Monitor transactions held by fraud detection, compliance exposure and AML event delivery. Compliance and Principal Officer decisions remain with their designated roles.</p>
          </div>
          <button type="button" onClick={() => { void loadSummary(); void loadFraud(); void loadOutbox(); }} className="inline-flex h-10 shrink-0 items-center justify-center gap-2 rounded-xl border border-white/20 bg-white/[0.07] px-4 text-xs font-semibold text-white hover:bg-white/[0.13]">
            <RefreshCw size={14} /> Refresh risk data
          </button>
        </div>
      </section>

      {notice && <div role="status" className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-200"><CheckCircle2 size={16} />{notice}<button type="button" className="ml-auto" aria-label="Dismiss notification" onClick={() => setNotice("")}><X size={15} /></button></div>}
      {actionError && <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-200">{actionError}</div>}

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <Metric label="Held transactions" value={fraudLoading || Boolean(fraudError) ? "—" : formatCount(fraudPage.totalElements)} note="Transactions currently held by fraud detection" tone="rose" />
        <Metric label="Open AML alerts" value={summaryLoading || Boolean(summaryError) ? "—" : formatCount(compliance.openAlerts)} note={`${formatCount(compliance.totalAlerts)} total compliance alerts`} tone="gold" />
        <Metric label="Escalated alerts" value={summaryLoading || Boolean(summaryError) ? "—" : formatCount(compliance.escalatedAlerts)} note="Current monitoring count; case activity is in Investigation cases" tone="blue" />
        <Metric label="Failed AML events" value={summaryLoading || Boolean(summaryError) ? "—" : formatCount(outboxSummary.failedEvents)} note="Technical events requiring delivery attention" tone="rose" />
      </div>
      {summaryError && <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-200">{summaryError}<button type="button" onClick={() => void loadSummary()} className="ml-3 font-semibold underline">Retry</button></div>}

      <div className="flex flex-wrap gap-2 rounded-2xl border border-default bg-surface p-2">
        {tabs.map((item) => (
          <button key={item.id} type="button" onClick={() => setTab(item.id)} aria-pressed={tab === item.id} className={`min-w-[145px] flex-1 rounded-xl px-4 py-3 text-left transition ${tab === item.id ? "bg-[#142b4a] text-white shadow-sm dark:bg-[#d4b878] dark:text-[#142b4a]" : "text-foreground hover:bg-surface-secondary"}`}>
            <span className="block text-xs font-semibold">{item.label}</span>
            <span className={`mt-1 block text-[10px] ${tab === item.id ? "text-white/70 dark:text-[#142b4a]/70" : "text-muted"}`}>{item.description}</span>
          </button>
        ))}
      </div>

      {tab === "fraud" && (
        <Panel title="Held transactions" subtitle="Read-only monitoring of pending transactions placed on hold by fraud detection.">
          {fraudError && <div role="alert" className="mb-4 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-200">{fraudError}<button type="button" onClick={() => void loadFraud()} className="ml-2 font-semibold underline">Retry</button></div>}
          {fraudLoading ? <div className="space-y-3">{[1, 2, 3, 4].map((item) => <div key={item} className="h-16 animate-pulse rounded-xl bg-surface-secondary" />)}</div> : fraudPage.content.length === 0 ? <EmptyState title="No held transactions" description="No transactions are currently held by fraud detection." /> : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[800px] text-left">
                <thead><tr className="border-b border-default text-[10px] font-semibold uppercase tracking-wider text-muted"><th className="px-3 py-3">Transaction</th><th className="px-3 py-3">Account movement</th><th className="px-3 py-3">Amount</th><th className="px-3 py-3">Risk score</th><th className="px-3 py-3">Transaction status</th></tr></thead>
                <tbody>{fraudPage.content.map((item) => (
                  <tr key={item.transactionId} className="border-b border-default last:border-0 align-top">
                    <td className="px-3 py-4"><p className="text-xs font-semibold text-foreground">{humanize(item.transactionType)}</p><p className="mt-1 text-[10px] text-muted">{item.transactionId.slice(0, 12)} · {formatDate(item.createdAt)}</p><div className="mt-2 flex flex-wrap gap-1.5">{(item.fraudReasons ?? []).slice(0, 3).map((reason) => <span key={reason} className="rounded-md bg-surface-secondary px-2 py-1 text-[9px] text-muted">{humanize(reason)}</span>)}</div></td>
                    <td className="px-3 py-4 text-[11px] text-muted"><p>From: {item.transactionType === "DEPOSIT" ? "Bank Cash Account · pending posting" : item.fromAccountNumber || "—"}</p><p className="mt-1">To: {item.toAccountNumber || "—"}</p></td>
                    <td className="px-3 py-4 text-xs font-semibold text-foreground">{formatCurrency(item.amount)}</td>
                    <td className="px-3 py-4"><p className="text-sm font-semibold text-foreground">{item.fraudScore ?? "—"}</p><StatusBadge status={item.fraudStatus} /></td>
                    <td className="px-3 py-4"><StatusBadge status={item.transactionStatus} /></td>
                  </tr>
                ))}</tbody>
              </table>
            </div>
          )}
          <Pager page={fraudPage as Page<unknown>} onChange={setFraudPageNumber} disabled={fraudLoading} />
        </Panel>
      )}

      {tab === "aml" && (
        <div className="space-y-5">
          <Panel title="Compliance alert distribution" subtitle="Status totals returned by the compliance dashboard endpoint. These are monitoring figures, not administrator investigation permissions.">
            <div className="grid gap-3 grid-cols-2 sm:grid-cols-4 xl:grid-cols-7">
              {[
                ["Open", compliance.openAlerts], ["Investigating", compliance.underInvestigationAlerts], ["Escalated", compliance.escalatedAlerts], ["Reporting", compliance.reportingAlerts], ["STR submitted", compliance.strSubmittedAlerts], ["Closed", compliance.closedAlerts], ["Dismissed", compliance.dismissedAlerts],
              ].map(([label, value]) => <div key={String(label)} className="rounded-xl bg-surface-secondary p-3"><p className="text-[10px] text-muted">{label}</p><p className="mt-1 text-xl font-semibold text-foreground">{summaryLoading ? "—" : formatCount(Number(value))}</p></div>)}
            </div>
          </Panel>

          <Panel title="Consolidated investigation oversight" subtitle="Review the authoritative case dossier, linked alerts, investigator activity, Principal Officer decisions and case-linked report updates in the Investigation cases workspace.">
            <div className="flex flex-col gap-3 rounded-xl border border-default bg-surface-secondary p-4 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <p className="text-sm font-semibold text-foreground">Investigation cases</p>
                <p className="mt-1 text-xs leading-5 text-muted">The case workspace is the single administrative view for investigation history and final review activity.</p>
              </div>
              <button type="button" onClick={() => setTab("cases")} className="inline-flex shrink-0 items-center justify-center gap-2 rounded-lg border border-default px-3 py-2 text-xs font-semibold text-accent hover:bg-surface">
                Open case oversight <ArrowRight size={14} />
              </button>
            </div>
          </Panel>
          <div className="rounded-xl border border-[#e8d8b5] bg-[#fbf7ed] px-4 py-3 text-xs leading-5 text-[#755d32] dark:border-[#5c4b2b] dark:bg-[#292315] dark:text-[#e5d3a6]">Administrator visibility is read-only for AML investigations and case-level reporting activity. Investigation and Principal Officer decision actions remain restricted to their designated roles.</div>
        </div>
      )}

      {tab === "cases" && (
        <AmlCaseOversight />
      )}

      {tab === "delivery" && (
        <Panel title="AML event delivery" subtitle="Monitor the transactional outbox and request retries for events currently reported as failed.">
          <div className="mb-5 grid grid-cols-2 gap-3 sm:grid-cols-4">
            <Metric label="Pending" value={summaryLoading ? "—" : formatCount(outboxSummary.pendingEvents)} note="Waiting for processing" tone="blue" />
            <Metric label="Retrying" value={summaryLoading ? "—" : formatCount(outboxSummary.retryingEvents)} note="Scheduled for another attempt" tone="gold" />
            <Metric label="Failed" value={summaryLoading || Boolean(summaryError) ? "—" : formatCount(outboxSummary.failedEvents)} note="Currently in failed state" tone="rose" />
            <Metric label="Processed" value={summaryLoading ? "—" : formatCount(outboxSummary.processedEvents)} note="Successfully processed" tone="green" />
          </div>
          {outboxError && <div role="alert" className="mb-3 rounded-lg bg-rose-50 p-3 text-xs text-rose-800 dark:bg-rose-950/40 dark:text-rose-200">{outboxError}<button type="button" onClick={() => void loadOutbox()} className="ml-2 underline">Retry</button></div>}
          {outboxLoading ? <div className="space-y-3">{[1, 2, 3].map((item) => <div key={item} className="h-16 animate-pulse rounded-xl bg-surface-secondary" />)}</div> : outboxPage.content.length === 0 ? <EmptyState title="No failed AML events" description="The failed-event queue is currently empty." /> : <div className="space-y-3">{outboxPage.content.map((event) => <div key={event.id} className="flex flex-col gap-3 rounded-xl border border-default p-4 sm:flex-row sm:items-start"><div className="min-w-0 flex-1"><div className="flex flex-wrap items-center gap-2"><p className="text-xs font-semibold">Event {event.id.slice(0, 12)}</p><StatusBadge status={event.status} /></div><p className="mt-1 text-[10px] text-muted">Transaction {event.transactionId} · {event.attemptCount} attempts</p><p className="mt-1 text-[10px] text-muted">Created {formatDate(event.createdAt)} · Next attempt {formatDate(event.nextAttemptAt)}</p>{event.lastError && <details className="mt-3 rounded-lg bg-rose-50 p-3 text-[10px] text-rose-800 dark:bg-rose-950/30 dark:text-rose-200"><summary className="cursor-pointer font-semibold">View last processing error</summary><p className="mt-2 whitespace-pre-wrap break-words">{event.lastError}</p></details>}</div><button type="button" onClick={() => { setActionError(""); setRetryIntent(event); }} className="inline-flex h-9 shrink-0 items-center justify-center gap-2 rounded-lg border border-[#c5a15a]/50 px-3 text-[10px] font-semibold text-[#98753a] hover:bg-[#f8f1e4] dark:hover:bg-[#3b301d]"><RotateCcw size={13} /> Retry event</button></div>)}</div>}
          <Pager page={outboxPage as Page<unknown>} onChange={setOutboxPageNumber} disabled={outboxLoading} />
        </Panel>
      )}

      {retryIntent && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget && !actionLoading) { setRetryIntent(null); setActionError(""); } }}>
          <section role="dialog" aria-modal="true" aria-labelledby="risk-confirm-title" className="w-full max-w-lg rounded-2xl border border-default bg-surface p-5 shadow-2xl sm:p-6">
            <div className="flex items-start justify-between gap-3"><div><p className="text-[10px] font-bold tracking-[0.18em] text-[#a88443]">CONFIRM ADMINISTRATIVE ACTION</p><h2 id="risk-confirm-title" className="mt-2 text-lg font-semibold text-foreground">Retry failed AML event?</h2></div><button type="button" disabled={actionLoading} onClick={() => { setRetryIntent(null); setActionError(""); }} aria-label="Close confirmation" className="rounded-lg p-2 text-muted hover:bg-surface-secondary"><X size={17} /></button></div>
            <p className="mt-3 text-sm leading-6 text-muted">This requests another processing attempt for the selected failed AML outbox event.</p>
            {actionError && <p role="alert" className="mt-3 rounded-lg bg-rose-50 p-3 text-xs text-rose-800 dark:bg-rose-950/40 dark:text-rose-200">{actionError}</p>}
            <div className="mt-5 flex justify-end gap-2"><button type="button" disabled={actionLoading} onClick={() => { setRetryIntent(null); setActionError(""); }} className="h-10 rounded-xl border border-default px-4 text-xs font-semibold text-foreground">Cancel</button><button type="button" disabled={actionLoading} onClick={() => void submitRetry()} className="inline-flex h-10 items-center gap-2 rounded-xl bg-[#142b4a] px-4 text-xs font-semibold text-white disabled:opacity-50 dark:bg-[#d4b878] dark:text-[#142b4a]">{actionLoading && <LoaderCircle size={14} className="animate-spin" />}Request retry</button></div>
          </section>
        </div>
      )}

    </div>
  );
}
