"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import type { FormEvent, ReactNode } from "react";
import {
  Activity,
  CalendarDays,
  Check,
  ChevronLeft,
  ChevronRight,
  Copy,
  FileSearch,
  Fingerprint,
  FilterX,
  ListFilter,
  RefreshCw,
  Search,
  ShieldCheck,
  X,
} from "lucide-react";

type AuditEntry = {
  id: string;
  actorUserId: string | null;
  actorEmail: string | null;
  actorRole: string | null;
  action: string;
  entityType: string;
  entityId: string | null;
  description: string | null;
  ipAddress: string | null;
  createdAt: string;
};

type AuditPage = {
  content: AuditEntry[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
};

type Filters = {
  action: string;
  entityType: string;
  actorUserId: string;
  entityId: string;
  startDate: string;
  endDate: string;
};

const PAGE_SIZE = 20;
const EMPTY_FILTERS: Filters = {
  action: "",
  entityType: "all",
  actorUserId: "",
  entityId: "",
  startDate: "",
  endDate: "",
};

const ENTITY_TYPES = [
  { value: "ACCOUNT", label: "Accounts" },
  { value: "TRANSACTION", label: "Transactions" },
  { value: "CUSTOMER", label: "Customers" },
  { value: "EMPLOYEE", label: "Employees" },
  { value: "KYC_SUBMISSION", label: "KYC submissions" },
  { value: "LOAN", label: "Loans" },
  { value: "AML_OUTBOX_EVENT", label: "AML outbox events" },
];

function isUuid(value: string): boolean {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value.trim());
}

function dateTime(value?: string | null): string {
  if (!value) return "—";
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return "—";
  return parsed.toLocaleString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  });
}

function dateBoundary(value: string, endOfDay: boolean): string | undefined {
  if (!value) return undefined;
  const parsed = new Date(`${value}T${endOfDay ? "23:59:59.999" : "00:00:00"}`);
  return Number.isNaN(parsed.getTime()) ? undefined : parsed.toISOString();
}

function readable(value: string): string {
  return value.replaceAll("_", " ").toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase());
}

function shortId(value: string | null): string {
  if (!value) return "Not linked";
  return `${value.slice(0, 8)}…${value.slice(-4)}`;
}

async function copyValue(value: string): Promise<void> {
  await navigator.clipboard.writeText(value);
}

async function requestAuditPage(filters: Filters, page: number): Promise<AuditPage> {
  const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
  const action = filters.action.trim();
  const actorId = filters.actorUserId.trim();
  const entityId = filters.entityId.trim();

  if (action) params.set("action", action.toUpperCase());
  if (filters.entityType !== "all") params.set("entityType", filters.entityType);
  if (actorId) params.set("actorUserId", actorId);
  if (entityId) params.set("entityId", entityId);
  const startDate = dateBoundary(filters.startDate, false);
  const endDate = dateBoundary(filters.endDate, true);
  if (startDate) params.set("startDate", startDate);
  if (endDate) params.set("endDate", endDate);

  const response = await fetch(`/api/admin/audit-logs?${params.toString()}`, {
    cache: "no-store",
  });
  const body = await response.json().catch(() => null);
  if (!response.ok) {
    throw new Error(typeof body?.message === "string" ? body.message : `Unable to load audit records (${response.status}).`);
  }
  return body as AuditPage;
}

function FieldLabel({ children }: { children: ReactNode }) {
  return <span className="mb-1.5 block text-[10px] font-semibold uppercase tracking-[0.12em] text-muted">{children}</span>;
}

function CopyButton({ value, label = "Copy" }: { value: string; label?: string }) {
  const [copied, setCopied] = useState(false);
  const handleCopy = async () => {
    try {
      await copyValue(value);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  };
  return (
    <button type="button" onClick={() => void handleCopy()} title={`${label} to clipboard`} aria-label={`${label} to clipboard`} className="inline-flex items-center gap-1 rounded-md border border-default px-2 py-1 text-[10px] font-medium text-muted transition hover:border-[#c5a15a] hover:text-foreground">
      {copied ? <Check size={12} className="text-emerald-600" /> : <Copy size={12} />}
      {copied ? "Copied" : label}
    </button>
  );
}

export function AuditTrail() {
  const [draft, setDraft] = useState<Filters>(EMPTY_FILTERS);
  const [applied, setApplied] = useState<Filters>(EMPTY_FILTERS);
  const [page, setPage] = useState(0);
  const [entries, setEntries] = useState<AuditEntry[]>([]);
  const [total, setTotal] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [advancedOpen, setAdvancedOpen] = useState(false);
  const [selected, setSelected] = useState<AuditEntry | null>(null);

  const filterError = useMemo(() => {
    if (draft.actorUserId.trim() && !isUuid(draft.actorUserId)) return "Actor reference must be a valid UUID.";
    if (draft.entityId.trim() && !isUuid(draft.entityId)) return "Entity reference must be a valid UUID.";
    if (draft.startDate && draft.endDate && draft.startDate > draft.endDate) return "Start date must be on or before the end date.";
    return "";
  }, [draft]);

  const load = useCallback(async (activeFilters: Filters, activePage: number) => {
    setLoading(true);
    setError("");
    try {
      const result = await requestAuditPage(activeFilters, activePage);
      setEntries(Array.isArray(result.content) ? result.content : []);
      setTotal(Number(result.totalElements || 0));
      setTotalPages(Number(result.totalPages || 0));
    } catch (cause) {
      setEntries([]);
      setTotal(0);
      setTotalPages(0);
      setError(cause instanceof Error ? cause.message : "Unable to load audit records.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    const run = async () => {
      if (!active) return;
      await load(applied, page);
    };
    void run();
    return () => { active = false; };
  }, [applied, page, load]);

  const applyFilters = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (filterError) return;
    setPage(0);
    setApplied({ ...draft });
  };

  const clearFilters = () => {
    setDraft(EMPTY_FILTERS);
    setApplied(EMPTY_FILTERS);
    setPage(0);
  };

  const filterByEntity = (entry: AuditEntry) => {
    if (!entry.entityId) return;
    const next = { ...EMPTY_FILTERS, entityType: entry.entityType, entityId: entry.entityId };
    setDraft(next);
    setApplied(next);
    setPage(0);
    setSelected(null);
    setAdvancedOpen(true);
  };

  const filterByActor = (entry: AuditEntry) => {
    if (!entry.actorUserId) return;
    const next = { ...EMPTY_FILTERS, actorUserId: entry.actorUserId };
    setDraft(next);
    setApplied(next);
    setPage(0);
    setSelected(null);
    setAdvancedOpen(true);
  };

  const hasFilters = Object.entries(applied).some(([key, value]) => key === "entityType" ? value !== "all" : Boolean(value));
  const firstRecord = total === 0 ? 0 : page * PAGE_SIZE + 1;
  const lastRecord = Math.min((page + 1) * PAGE_SIZE, total);

  return (
    <div className="space-y-6">
      <section className="portal-hero-card relative overflow-hidden rounded-[26px] px-6 py-7 sm:px-8">
        <div className="pointer-events-none absolute -right-12 -top-16 h-56 w-56 rounded-full border border-[#d4b878]/15" />
        <div className="pointer-events-none absolute -right-2 -top-6 h-36 w-36 rounded-full border border-[#d4b878]/20" />
        <div className="relative flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
          <div>
            <p className="portal-hero-eyebrow text-[10px] font-bold tracking-[0.22em] text-[#dfc78f]">GOVERNANCE & ACCOUNTABILITY</p>
            <h2 className="mt-3 font-serif text-3xl tracking-tight">A clear record of every important action.</h2>
            <p className="portal-hero-muted mt-2 max-w-2xl text-sm leading-6 text-slate-300">Investigate who did what, which banking record was affected, and when the event occurred.</p>
          </div>
          <div className="flex shrink-0 items-center gap-3 rounded-2xl border border-white/10 bg-white/[0.07] px-4 py-3">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#d4b878]/15 text-[#e8d2a1]"><ShieldCheck size={20} /></span>
            <div><p className="portal-hero-muted text-[10px] font-semibold uppercase tracking-[0.14em] text-slate-300">Matching records</p><p className="mt-0.5 text-xl font-semibold tabular-nums text-white">{total.toLocaleString("en-IN")}</p></div>
          </div>
        </div>
      </section>

      <section className="grid gap-3 sm:grid-cols-3">
        <div className="rounded-2xl border border-default bg-surface p-4"><div className="flex items-center gap-2 text-muted"><Activity size={15} /><span className="text-[10px] font-semibold uppercase tracking-[0.12em]">Current view</span></div><p className="mt-2 text-sm font-semibold text-foreground">{hasFilters ? "Filtered activity" : "All recorded activity"}</p><p className="mt-1 text-[11px] text-muted">{total.toLocaleString("en-IN")} matching events</p></div>
        <div className="rounded-2xl border border-default bg-surface p-4"><div className="flex items-center gap-2 text-muted"><FileSearch size={15} /><span className="text-[10px] font-semibold uppercase tracking-[0.12em]">Page range</span></div><p className="mt-2 text-sm font-semibold text-foreground tabular-nums">{firstRecord.toLocaleString("en-IN")}–{lastRecord.toLocaleString("en-IN")}</p><p className="mt-1 text-[11px] text-muted">Up to {PAGE_SIZE} events per page</p></div>
        <div className="rounded-2xl border border-default bg-surface p-4"><div className="flex items-center gap-2 text-muted"><Fingerprint size={15} /><span className="text-[10px] font-semibold uppercase tracking-[0.12em]">Investigation tip</span></div><p className="mt-2 text-sm font-semibold text-foreground">Start with the person or action</p><p className="mt-1 text-[11px] text-muted">Open any event to follow related activity.</p></div>
      </section>

      <section className="rounded-2xl border border-default bg-surface p-5 shadow-[0_8px_28px_rgba(18,35,57,0.04)] sm:p-6">
        <div className="mb-5 flex flex-wrap items-start justify-between gap-3"><div><h3 className="text-[15px] font-semibold tracking-tight text-foreground">Find an audit event</h3><p className="mt-1 text-xs leading-5 text-muted">Use the filters to narrow events. UUID references are optional; you do not need an account ID to browse the audit trail.</p></div><button type="button" onClick={() => setAdvancedOpen((value) => !value)} className="inline-flex h-9 items-center gap-2 rounded-lg border border-default px-3 text-[11px] font-semibold text-foreground hover:border-[#c5a15a]"><ListFilter size={14} />{advancedOpen ? "Hide advanced filters" : "Advanced filters"}</button></div>
        <form onSubmit={applyFilters} className="space-y-4">
          <div className="grid gap-3 md:grid-cols-[minmax(0,1.2fr)_minmax(190px,0.8fr)_minmax(190px,0.8fr)]">
            <label><FieldLabel>Exact action key</FieldLabel><div className="relative"><Search size={15} className="absolute left-3 top-1/2 -translate-y-1/2 text-muted" /><input value={draft.action} onChange={(event) => setDraft((current) => ({ ...current, action: event.target.value }))} placeholder="e.g. ACCOUNT_CREATED" className="h-10 w-full rounded-xl border border-default bg-background pl-9 pr-3 text-xs outline-none focus:border-[#c5a15a]" /></div><span className="mt-1 block text-[10px] text-muted">Matches the exact event key, ignoring letter case.</span></label>
            <label><FieldLabel>Record category</FieldLabel><select value={draft.entityType} onChange={(event) => setDraft((current) => ({ ...current, entityType: event.target.value }))} className="h-10 w-full rounded-xl border border-default bg-background px-3 text-xs text-foreground outline-none focus:border-[#c5a15a]"><option value="all">All categories</option>{ENTITY_TYPES.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}</select></label>
            <div className="grid grid-cols-2 gap-2"><label><FieldLabel>From date</FieldLabel><div className="relative"><CalendarDays size={13} className="absolute left-2.5 top-1/2 -translate-y-1/2 text-muted" /><input type="date" value={draft.startDate} onChange={(event) => setDraft((current) => ({ ...current, startDate: event.target.value }))} className="h-10 w-full min-w-0 rounded-xl border border-default bg-background pl-8 pr-1 text-[11px] text-foreground outline-none focus:border-[#c5a15a]" /></div></label><label><FieldLabel>To date</FieldLabel><div className="relative"><CalendarDays size={13} className="absolute left-2.5 top-1/2 -translate-y-1/2 text-muted" /><input type="date" value={draft.endDate} onChange={(event) => setDraft((current) => ({ ...current, endDate: event.target.value }))} className="h-10 w-full min-w-0 rounded-xl border border-default bg-background pl-8 pr-1 text-[11px] text-foreground outline-none focus:border-[#c5a15a]" /></div></label></div>
          </div>
          {advancedOpen && <div className="grid gap-3 rounded-xl border border-dashed border-default bg-surface-secondary/40 p-4 md:grid-cols-2"><label><FieldLabel>Actor reference (optional)</FieldLabel><input value={draft.actorUserId} onChange={(event) => setDraft((current) => ({ ...current, actorUserId: event.target.value }))} placeholder="Actor UUID" className="h-10 w-full rounded-lg border border-default bg-background px-3 text-xs outline-none focus:border-[#c5a15a]" /><span className="mt-1 block text-[10px] text-muted">Usually use “Show this actor’s activity” from an event instead of entering this manually.</span></label><label><FieldLabel>Entity reference (optional)</FieldLabel><input value={draft.entityId} onChange={(event) => setDraft((current) => ({ ...current, entityId: event.target.value }))} placeholder="Entity UUID" className="h-10 w-full rounded-lg border border-default bg-background px-3 text-xs outline-none focus:border-[#c5a15a]" /><span className="mt-1 block text-[10px] text-muted">Use “Show related events” on an event to populate this automatically.</span></label></div>}
          {filterError && <p role="alert" className="text-xs text-rose-600">{filterError}</p>}
          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-default pt-4"><p className="text-[10px] text-muted">Date filters use your browser’s local time zone.</p><div className="flex gap-2"><button type="button" onClick={clearFilters} className="inline-flex h-9 items-center gap-2 rounded-lg border border-default px-3 text-[11px] font-semibold text-muted hover:text-foreground"><FilterX size={14} />Clear</button><button type="submit" disabled={Boolean(filterError)} className="inline-flex h-9 items-center gap-2 rounded-lg bg-[#142b4a] px-4 text-[11px] font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-not-allowed disabled:opacity-50 dark:bg-[#d4b878] dark:text-[#142b4a]"><Search size={14} />Apply filters</button></div></div>
        </form>
      </section>

      <section className="overflow-hidden rounded-2xl border border-default bg-surface shadow-[0_8px_28px_rgba(18,35,57,0.04)]">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-default px-5 py-4 sm:px-6"><div><h3 className="text-[15px] font-semibold text-foreground">Activity register</h3><p className="mt-1 text-[11px] text-muted">Newest events appear first. Select an event to inspect its full recorded context.</p></div><button type="button" onClick={() => void load(applied, page)} disabled={loading} className="inline-flex h-9 items-center gap-2 rounded-lg border border-default px-3 text-[11px] font-semibold text-muted hover:text-foreground disabled:opacity-50"><RefreshCw size={13} className={loading ? "animate-spin" : ""} />Refresh</button></div>
        {error && <div role="alert" className="m-5 rounded-xl border border-rose-200 bg-rose-50 p-4 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-200">{error}<button type="button" onClick={() => void load(applied, page)} className="ml-2 font-semibold underline">Try again</button></div>}
        {loading ? <div className="space-y-3 p-5">{[0,1,2,3,4].map((item) => <div key={item} className="h-16 animate-pulse rounded-xl bg-surface-secondary" />)}</div> : entries.length === 0 ? <div className="flex flex-col items-center px-5 py-14 text-center"><span className="flex h-12 w-12 items-center justify-center rounded-2xl bg-surface-secondary text-muted"><FileSearch size={22} /></span><h4 className="mt-4 text-sm font-semibold text-foreground">No matching events</h4><p className="mt-1 max-w-md text-xs leading-5 text-muted">Try a wider date range, remove one of the filters, or clear all filters to return to the full activity register.</p><button type="button" onClick={clearFilters} className="mt-4 text-xs font-semibold text-[#a88443] hover:underline">Clear all filters</button></div> : <>
          <div className="overflow-x-auto"><table className="w-full min-w-[900px] text-left"><thead><tr className="border-b border-default bg-surface-secondary/50 text-[9px] font-semibold uppercase tracking-[0.14em] text-muted"><th className="px-5 py-3">Event</th><th className="px-4 py-3">Performed by</th><th className="px-4 py-3">Affected record</th><th className="px-4 py-3">When</th><th className="px-5 py-3 text-right">Details</th></tr></thead><tbody>{entries.map((entry) => <tr key={entry.id} className="border-b border-default last:border-0 align-top transition hover:bg-surface-secondary/40"><td className="max-w-[330px] px-5 py-4"><div className="flex items-start gap-2"><span className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-[#d4b878]/15 text-[#9a783c]"><Activity size={14} /></span><div><p className="text-xs font-semibold text-foreground">{readable(entry.action)}</p><p className="mt-1 line-clamp-2 text-[10px] leading-5 text-muted">{entry.description || "No description was recorded."}</p></div></div></td><td className="px-4 py-4"><p className="max-w-[190px] break-all text-xs font-medium text-foreground">{entry.actorEmail || (entry.actorRole === "SYSTEM" ? "System generated" : "Unknown actor")}</p><p className="mt-1 text-[10px] text-muted">{entry.actorRole || "Role not recorded"}</p></td><td className="px-4 py-4"><p className="text-xs font-medium text-foreground">{readable(entry.entityType)}</p><p className="mt-1 font-mono text-[10px] text-muted">{shortId(entry.entityId)}</p></td><td className="whitespace-nowrap px-4 py-4 text-[11px] text-muted">{dateTime(entry.createdAt)}</td><td className="px-5 py-4 text-right"><button type="button" onClick={() => setSelected(entry)} className="inline-flex h-8 items-center gap-1.5 rounded-lg border border-default px-2.5 text-[10px] font-semibold text-foreground hover:border-[#c5a15a] hover:text-[#9a783c]"><FileSearch size={13} />Inspect</button></td></tr>)}</tbody></table></div>
          <div className="flex flex-col gap-3 border-t border-default px-5 py-4 sm:flex-row sm:items-center sm:justify-between"><p className="text-[11px] text-muted">Showing <span className="font-semibold text-foreground">{firstRecord.toLocaleString("en-IN")}–{lastRecord.toLocaleString("en-IN")}</span> of <span className="font-semibold text-foreground">{total.toLocaleString("en-IN")}</span> events</p><div className="flex items-center gap-2"><button type="button" disabled={loading || page <= 0} onClick={() => setPage((current) => Math.max(0, current - 1))} className="inline-flex h-9 items-center gap-1 rounded-lg border border-default px-3 text-[11px] font-semibold disabled:cursor-not-allowed disabled:opacity-40"><ChevronLeft size={14} />Previous</button><span className="min-w-20 text-center text-[11px] text-muted">Page {totalPages > 0 ? page + 1 : 1} of {Math.max(totalPages, 1)}</span><button type="button" disabled={loading || totalPages <= 1 || page + 1 >= totalPages} onClick={() => setPage((current) => Math.min(totalPages - 1, current + 1))} className="inline-flex h-9 items-center gap-1 rounded-lg border border-default px-3 text-[11px] font-semibold disabled:cursor-not-allowed disabled:opacity-40">Next<ChevronRight size={14} /></button></div></div>
        </>}
      </section>

      <p className="text-[10px] leading-5 text-muted">Audit entries are displayed as recorded by the banking backend. The entity reference is an internal record identifier, not a customer-facing account number. This screen does not modify audit records.</p>

      {selected && <div className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/55 p-0 backdrop-blur-sm sm:items-center sm:p-5" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelected(null); }}><section role="dialog" aria-modal="true" aria-labelledby="audit-detail-title" className="max-h-[92vh] w-full max-w-2xl overflow-y-auto rounded-t-2xl border border-default bg-surface p-5 shadow-2xl sm:rounded-2xl sm:p-6"><div className="flex items-start justify-between gap-4 border-b border-default pb-4"><div><p className="text-[9px] font-bold uppercase tracking-[0.18em] text-[#a88443]">Audit event detail</p><h3 id="audit-detail-title" className="mt-1 text-lg font-semibold text-foreground">{readable(selected.action)}</h3><p className="mt-1 text-xs text-muted">{dateTime(selected.createdAt)}</p></div><button type="button" onClick={() => setSelected(null)} aria-label="Close event details" className="rounded-lg border border-default p-2 text-muted hover:text-foreground"><X size={16} /></button></div><div className="mt-5 grid gap-4 sm:grid-cols-2"><div className="rounded-xl bg-surface-secondary/60 p-3"><p className="text-[9px] font-semibold uppercase tracking-[0.13em] text-muted">Performed by</p><p className="mt-2 break-all text-sm font-semibold text-foreground">{selected.actorEmail || (selected.actorRole === "SYSTEM" ? "System generated" : "Unknown actor")}</p><p className="mt-1 text-xs text-muted">{selected.actorRole || "Role not recorded"}</p></div><div className="rounded-xl bg-surface-secondary/60 p-3"><p className="text-[9px] font-semibold uppercase tracking-[0.13em] text-muted">Affected record</p><p className="mt-2 text-sm font-semibold text-foreground">{readable(selected.entityType)}</p><p className="mt-1 break-all font-mono text-[10px] text-muted">{selected.entityId || "No entity reference"}</p></div></div><div className="mt-4 space-y-4"><div><p className="text-[10px] font-semibold uppercase tracking-[0.13em] text-muted">Recorded description</p><p className="mt-2 whitespace-pre-wrap break-words rounded-xl border border-default bg-background p-3 text-xs leading-6 text-foreground">{selected.description || "No description was recorded for this event."}</p></div><div className="grid gap-3 sm:grid-cols-2"><div><p className="text-[10px] font-semibold uppercase tracking-[0.13em] text-muted">Source IP address</p><p className="mt-2 break-all text-xs text-foreground">{selected.ipAddress || "Not recorded"}</p></div><div><p className="text-[10px] font-semibold uppercase tracking-[0.13em] text-muted">Audit record ID</p><p className="mt-2 break-all font-mono text-[10px] text-foreground">{selected.id}</p></div></div><div className="flex flex-wrap gap-2"><CopyButton value={selected.id} label="Copy audit ID" />{selected.entityId && <CopyButton value={selected.entityId} label="Copy entity reference" />}{selected.actorUserId && <CopyButton value={selected.actorUserId} label="Copy actor reference" />}{selected.ipAddress && <CopyButton value={selected.ipAddress} label="Copy IP" />}</div><div className="flex flex-wrap gap-2 border-t border-default pt-4"><button type="button" disabled={!selected.entityId} onClick={() => filterByEntity(selected)} className="inline-flex h-9 items-center gap-2 rounded-lg bg-[#142b4a] px-3 text-[11px] font-semibold text-white hover:bg-[#1d3d65] disabled:opacity-40 dark:bg-[#d4b878] dark:text-[#142b4a]"><Search size={13} />Show related events</button><button type="button" disabled={!selected.actorUserId} onClick={() => filterByActor(selected)} className="inline-flex h-9 items-center gap-2 rounded-lg border border-default px-3 text-[11px] font-semibold text-foreground hover:border-[#c5a15a] disabled:opacity-40"><Fingerprint size={13} />Show this actor’s activity</button></div></div></section></div>}
    </div>
  );
}
