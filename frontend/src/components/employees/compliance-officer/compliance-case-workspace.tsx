"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent, type ReactNode } from "react";
import {
  ArrowLeft, ArrowRight, ChevronDown, Clock3, FileSearch, RefreshCw, Search,
  ShieldCheck, Wallet, NotebookPen,
} from "lucide-react";
import {
  employeeRequest, getErrorMessage, type ApiPage,
} from "@/lib/employee-api";
import {
  EmployeeError, EmployeeLoading, EmployeeMetric, EmployeeNotice,
  EmployeePanel, EmptyState,
} from "@/components/employees/shared/employee-ui";
import {
  AML_CASE_STATUSES, formatAmlDate, formatAmlMoney, getAmlTransactionEndpoints, humanizeAml,
  type AmlCaseSummary, type AmlInvestigationCase, type AmlCaseStatus,
} from "@/lib/aml-case-types";

const PAGE_SIZE = 15;

function CaseStatus({ value }: { value: string }) {
  const tone = value === "CLOSED" || value === "STR_SUBMITTED"
    ? "border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-300"
    : value === "ESCALATED" || value === "REPORTING"
      ? "border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-900 dark:bg-amber-950/30 dark:text-amber-300"
      : "border-default bg-surface-secondary text-muted";
  return <span className={`inline-flex rounded-full border px-2.5 py-1 text-[10px] font-semibold ${tone}`}>{humanizeAml(value)}</span>;
}

function SectionLabel({ children }: { children: ReactNode }) {
  return <p className="text-[9px] font-bold uppercase tracking-[0.16em] text-muted">{children}</p>;
}

export function ComplianceCaseWorkspace() {
  const [page, setPage] = useState<ApiPage<AmlCaseSummary> | null>(null);
  const [pageNumber, setPageNumber] = useState(0);
  const [status, setStatus] = useState<AmlCaseStatus | "ALL">("ALL");
  const [viewMode, setViewMode] = useState<"all" | "mine">("all");
  const [search, setSearch] = useState("");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [detail, setDetail] = useState<AmlInvestigationCase | null>(null);
  const [note, setNote] = useState("");
  const [escalationSummary, setEscalationSummary] = useState("");
  const [escalationRecommendation, setEscalationRecommendation] = useState("");
  const [loading, setLoading] = useState(true);
  const [detailLoading, setDetailLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [detailError, setDetailError] = useState("");
  const [notice, setNotice] = useState("");

  const loadCases = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const params = new URLSearchParams({
        page: String(pageNumber),
        size: String(PAGE_SIZE),
        sort: "updatedAt,desc",
      });
      if (status !== "ALL") params.set("status", status);
      if (search.trim()) params.set("search", search.trim());
      const endpoint = viewMode === "mine"
        ? "compliance/cases/submitted-by-me"
        : "compliance/cases";
      const result = await employeeRequest<ApiPage<AmlCaseSummary>>(
        `${endpoint}?${params.toString()}`,
      );
      setPage(result);
      if (selectedId && !result.content.some((item) => item.id === selectedId)) {
        setSelectedId(null);
        setDetail(null);
      }
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setLoading(false);
    }
  }, [pageNumber, search, selectedId, status, viewMode]);

  useEffect(() => {
    const timer = window.setTimeout(() => void loadCases(), 250);
    return () => window.clearTimeout(timer);
  }, [loadCases]);

  const loadDetail = useCallback(async (caseId: string) => {
    setDetailLoading(true);
    setDetailError("");
    try {
      const result = await employeeRequest<AmlInvestigationCase>(`compliance/cases/${caseId}`);
      setDetail(result);
    } catch (cause) {
      setDetailError(getErrorMessage(cause));
    } finally {
      setDetailLoading(false);
    }
  }, []);

  function selectCase(item: AmlCaseSummary) {
    setSelectedId(item.id);
    setDetail(null);
    setNote("");
    setEscalationSummary("");
    setEscalationRecommendation("");
    setNotice("");
    setDetailError("");
    void loadDetail(item.id);
  }

  async function addNote(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId || !note.trim()) return;
    setBusy(true);
    setDetailError("");
    setNotice("");
    try {
      const updated = await employeeRequest<AmlInvestigationCase>(
        `compliance/cases/${selectedId}/notes`,
        {
          method: "POST",
          body: JSON.stringify({ note: note.trim() }),
        },
      );
      setDetail(updated);
      setNote("");
      setNotice("Investigation note added to the case activity history.");
      await loadCases();
    } catch (cause) {
      setDetailError(getErrorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function escalateCase(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selectedId || !escalationSummary.trim() || !escalationRecommendation.trim()) return;

    setBusy(true);
    setDetailError("");
    setNotice("");

    try {
      const updated = await employeeRequest<AmlInvestigationCase>(
        `compliance/cases/${selectedId}/escalate`,
        {
          method: "POST",
          body: JSON.stringify({
            investigationSummary: escalationSummary.trim(),
            recommendation: escalationRecommendation.trim(),
          }),
        },
      );

      setDetail(updated);
      setEscalationSummary("");
      setEscalationRecommendation("");
      setNotice("Case escalated to the Principal Officer. The investigation summary and recommendation are now part of the permanent case history.");
      await loadCases();
    } catch (cause) {
      setDetailError(getErrorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  const metrics = useMemo(() => {
    const items = page?.content ?? [];
    return {
      active: items.filter((item) => ["OPEN", "UNDER_INVESTIGATION"].includes(item.status)).length,
      escalated: items.filter((item) => item.status === "ESCALATED").length,
      reporting: items.filter((item) => item.status === "REPORTING").length,
    };
  }, [page]);

  if (loading && !page) return <EmployeeLoading label="Loading AML investigation cases…" />;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-default bg-surface p-3">
        <div>
          <p className="text-xs font-semibold">Investigation register</p>
          <p className="mt-1 max-w-2xl text-[10px] leading-5 text-muted">All cases and their activity journals are shared across the Compliance team. “My escalations” narrows the register to cases you personally referred; notes and assignments remain visible in the shared case dossier.</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button type="button" onClick={() => { setViewMode("all"); setPageNumber(0); setSelectedId(null); setDetail(null); }} aria-pressed={viewMode === "all"} className={`rounded-lg border px-3 py-2 text-[10px] font-semibold transition ${viewMode === "all" ? "border-accent bg-accent-soft text-foreground" : "border-default text-muted hover:border-accent"}`}>All cases</button>
          <button type="button" onClick={() => { setViewMode("mine"); setPageNumber(0); setSelectedId(null); setDetail(null); }} aria-pressed={viewMode === "mine"} className={`rounded-lg border px-3 py-2 text-[10px] font-semibold transition ${viewMode === "mine" ? "border-accent bg-accent-soft text-foreground" : "border-default text-muted hover:border-accent"}`}>My escalations</button>
        </div>
      </div>

      <div className="grid gap-3 sm:grid-cols-3">
        <EmployeeMetric label="Cases on this page" value={page?.content.length ?? 0} hint="Current filtered result page" icon={FileSearch} />
        <EmployeeMetric label="Active investigations" value={metrics.active} hint="Open or under investigation" icon={ShieldCheck} />
        <EmployeeMetric label="Escalated / reporting" value={metrics.escalated + metrics.reporting} hint="Referred or in reporting workflow" icon={Clock3} />
      </div>

      <EmployeePanel
        title={viewMode === "mine" ? "Cases escalated by me" : "Investigation case register"}
        description={viewMode === "mine" ? "A personal record of the cases you escalated, including their current Principal Officer and reporting status." : "One case groups related AML alerts for the same customer. Select a case to inspect its evidence and append investigation findings."}
        action={<button type="button" onClick={() => void loadCases()} disabled={loading} className="secondary-button !px-3 !py-2"><RefreshCw size={13} className={loading ? "animate-spin" : ""} /> Refresh</button>}
      >
        <div className="mb-4 grid gap-3 md:grid-cols-[minmax(0,1fr)_220px]">
          <label className="relative block">
            <Search size={15} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" />
            <input value={search} onChange={(event) => { setSearch(event.target.value); setPageNumber(0); }} placeholder="Search case reference, customer or email…" className="h-10 w-full rounded-xl border border-default bg-background pl-9 pr-3 text-xs outline-none focus:border-accent" />
          </label>
          <select value={status} onChange={(event) => { setStatus(event.target.value as AmlCaseStatus | "ALL"); setPageNumber(0); }} className="h-10 rounded-xl border border-default bg-background px-3 text-xs outline-none focus:border-accent">
            {AML_CASE_STATUSES.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
          </select>
        </div>

        {error && <div className="mb-4"><EmployeeError message={error} onRetry={() => void loadCases()} /></div>}
        {notice && <div className="mb-4"><EmployeeNotice>{notice}</EmployeeNotice></div>}

        <div className="grid gap-5 xl:grid-cols-[minmax(320px,.88fr)_minmax(0,1.12fr)]">
          <div className="min-w-0">
            {loading ? <div className="space-y-3">{[1, 2, 3].map((item) => <div key={item} className="h-24 animate-pulse rounded-xl bg-surface-secondary" />)}</div> : !page?.content.length ? (
              <EmptyState title={viewMode === "mine" ? "No cases escalated by you yet" : "No investigation cases found"} description={viewMode === "mine" ? "Cases you escalate will remain available in this personal register after the Principal Officer records a decision." : "Try a different search or status filter. New cases appear when AML monitoring creates an alert."} />
            ) : (
              <div className="space-y-2">
                {page.content.map((item) => (
                  <button key={item.id} type="button" onClick={() => selectCase(item)} className={`w-full rounded-xl border p-4 text-left transition ${selectedId === item.id ? "border-accent bg-accent-soft/30 ring-1 ring-accent/20" : "border-default hover:border-accent/60 hover:bg-surface-secondary/50"}`}>
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <p className="truncate text-xs font-semibold text-foreground">{item.caseReference}</p>
                        <p className="mt-1 truncate text-[11px] text-muted">{item.customerName || "Customer"} · {item.customerEmail}</p>
                      </div>
                      <CaseStatus value={item.status} />
                    </div>
                    <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-[10px] text-muted">
                      <span>{item.alertCount} linked alert{item.alertCount === 1 ? "" : "s"}</span>
                      <span>Priority: {humanizeAml(item.priority)}</span>
                      <span>Updated {formatAmlDate(item.updatedAt)}</span>
                    </div>
                    {item.assignedToEmail && <p className="mt-2 truncate text-[10px] text-muted">Assigned investigator: {item.assignedToEmail}</p>}
                  </button>
                ))}
              </div>
            )}
            {page && page.totalPages > 1 && (
              <div className="mt-4 flex items-center justify-between border-t border-default pt-4">
                <p className="text-[10px] text-muted">Page {page.number + 1} of {page.totalPages} · {page.totalElements} cases</p>
                <div className="flex gap-2">
                  <button type="button" disabled={page.first || loading} onClick={() => setPageNumber((value) => Math.max(0, value - 1))} className="secondary-button !px-3 !py-2 disabled:opacity-40"><ArrowLeft size={13} /> Previous</button>
                  <button type="button" disabled={page.last || loading} onClick={() => setPageNumber((value) => value + 1)} className="secondary-button !px-3 !py-2 disabled:opacity-40">Next <ArrowRight size={13} /></button>
                </div>
              </div>
            )}
          </div>

          <div className="min-w-0">
            <div className="rounded-2xl border border-default bg-surface-secondary/40 p-4 sm:p-5">
              {!selectedId ? (
                <EmptyState title="Select an investigation case" description="The case dossier will show customer details, linked alerts, transaction history and the chronological investigation record." />
              ) : detailLoading ? (
                <EmployeeLoading label="Loading case dossier…" />
              ) : detailError ? (
                <EmployeeError message={detailError} onRetry={() => void loadDetail(selectedId)} />
              ) : detail ? (
                <div className="space-y-5">
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div>
                      <p className="text-[9px] font-bold tracking-[0.18em] text-accent">CASE DOSSIER</p>
                      <h3 className="mt-1 text-lg font-semibold">{detail.caseReference}</h3>
                      <p className="mt-1 text-xs text-muted">{detail.customerName || "Customer"} · {detail.customerEmail}</p>
                    </div>
                    <CaseStatus value={detail.status} />
                  </div>

                  <div className="grid gap-3 sm:grid-cols-2">
                    <div className="rounded-xl border border-default bg-surface p-3"><SectionLabel>Customer identity</SectionLabel><p className="mt-2 text-xs font-semibold">{detail.customerName || "—"}</p><p className="mt-1 break-all text-[10px] text-muted">{detail.customerEmail}</p><p className="mt-1 text-[10px] text-muted">{detail.customerPhone || "Phone not available"}</p></div>
                    <div className="rounded-xl border border-default bg-surface p-3"><SectionLabel>Case ownership</SectionLabel><p className="mt-2 text-xs font-semibold">{detail.assignedToEmail || "Unassigned"}</p><p className="mt-1 text-[10px] text-muted">Priority: {humanizeAml(detail.priority)}</p><p className="mt-1 text-[10px] text-muted">Opened {formatAmlDate(detail.createdAt)}</p></div>
                  </div>

                  <section>
                    <div className="mb-3 flex items-center justify-between"><SectionLabel>Linked AML alerts ({detail.alerts.length})</SectionLabel><FileSearch size={14} className="text-muted" /></div>
                    {!detail.alerts.length ? <p className="rounded-lg border border-dashed border-default p-4 text-xs text-muted">No linked alerts are recorded for this case.</p> : <div className="space-y-2">{detail.alerts.map((alert) => <article key={alert.id} className="rounded-xl border border-default bg-surface p-3"><div className="flex flex-wrap items-center justify-between gap-2"><p className="text-xs font-semibold">{humanizeAml(alert.alertType)}</p><CaseStatus value={alert.status} /></div><p className="mt-2 text-[11px] leading-5 text-muted">{alert.description}</p><p className="mt-2 break-all font-mono text-[9px] text-muted">Trigger {alert.triggeringTransactionId}</p><p className="mt-1 text-[9px] text-muted">{formatAmlDate(alert.createdAt)}</p></article>)}</div>}
                  </section>

                  <section>
                    <div className="mb-3 flex items-center gap-2"><Wallet size={14} className="text-muted" /><SectionLabel>Customer transaction history (up to 100)</SectionLabel></div>
                    {!detail.transactions.length ? (
                      <p className="rounded-lg border border-dashed border-default p-4 text-xs text-muted">No transaction history is available.</p>
                    ) : (
                      <div className="max-h-96 space-y-2 overflow-y-auto pr-1">
                        {detail.transactions.map((transaction) => {
                          const endpoints = getAmlTransactionEndpoints(transaction);
                          return (
                            <details key={transaction.transactionId} className="group rounded-xl border border-default bg-surface p-3">
                              <summary className="flex cursor-pointer list-none items-center justify-between gap-3 [&::-webkit-details-marker]:hidden">
                                <div className="min-w-0">
                                  <p className="text-xs font-semibold">{humanizeAml(transaction.transactionType)}</p>
                                  <p className="mt-1 text-xs font-semibold tabular-nums">{formatAmlMoney(transaction.amount)}</p>
                                  <p className="mt-1 text-[10px] text-muted">{humanizeAml(transaction.status)} · {formatAmlDate(transaction.createdAt)}</p>
                                </div>
                                <ChevronDown size={16} className="shrink-0 text-muted transition-transform group-open:rotate-180" />
                              </summary>
                              <div className="mt-3 border-t border-default pt-3">
                                <div className="grid gap-3 sm:grid-cols-2">
                                  <div><SectionLabel>Source account</SectionLabel><p className="mt-1 break-all text-xs">{endpoints.source}</p></div>
                                  <div><SectionLabel>Destination account</SectionLabel><p className="mt-1 break-all text-xs">{endpoints.destination}</p></div>
                                </div>
                                <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-[10px] text-muted">
                                  <span>Fraud status: {transaction.fraudStatus ? humanizeAml(transaction.fraudStatus) : "Not scored"}</span>
                                  <span>Risk score: {transaction.fraudScore ?? "—"}</span>
                                </div>
                                <p className="mt-2 break-all font-mono text-[9px] text-muted">Transaction ID: {transaction.transactionId}</p>
                                {transaction.completedAt && <p className="mt-1 text-[9px] text-muted">Completed: {formatAmlDate(transaction.completedAt)}</p>}
                              </div>
                            </details>
                          );
                        })}
                      </div>
                    )}
                  </section>

                  <section>
                    <div className="mb-3 flex flex-wrap items-center justify-between gap-2"><div className="flex items-center gap-2"><Clock3 size={14} className="text-muted" /><SectionLabel>Shared investigation activity</SectionLabel></div><span className="text-[9px] text-muted">Visible to authorised Compliance and Principal Officers</span></div>
                    {!detail.activities.length ? <p className="rounded-lg border border-dashed border-default p-4 text-xs text-muted">No activity has been recorded yet.</p> : <ol className="space-y-3">{detail.activities.map((activity) => <li key={activity.id} className="relative border-l border-default pl-4"><span className="absolute -left-[5px] top-1 h-2 w-2 rounded-full bg-[#c5a15a]" /><p className="text-[10px] font-semibold">{humanizeAml(activity.activityType)}</p><p className="mt-1 whitespace-pre-wrap text-xs leading-5 text-muted">{activity.message}</p><p className="mt-1 text-[9px] text-muted"><span className="font-semibold text-foreground">{activity.actorName || "System"}</span>{activity.actorRole ? ` · ${humanizeAml(activity.actorRole)}` : ""}{activity.actorEmail ? ` · ${activity.actorEmail}` : ""} · {formatAmlDate(activity.createdAt)}</p></li>)}</ol>}
                  </section>

                  {["OPEN", "UNDER_INVESTIGATION"].includes(detail.status) && (
                    <form onSubmit={escalateCase} className="rounded-xl border border-amber-300/70 bg-amber-50/50 p-4 dark:border-amber-900/60 dark:bg-amber-950/15">
                      <div className="mb-2 flex items-center gap-2">
                        <ShieldCheck size={14} className="text-amber-700 dark:text-amber-300" />
                        <p className="text-xs font-semibold">Escalate to Principal Officer</p>
                      </div>
                      <p className="mb-3 text-[10px] leading-5 text-muted">
                        Submit the investigation summary and your recommendation for an independent case-level decision. Escalation moves the case and its active linked alerts into the Principal Officer queue.
                      </p>
                      <label className="block text-[10px] font-semibold text-foreground">
                        Investigation summary
                        <textarea
                          value={escalationSummary}
                          onChange={(event) => setEscalationSummary(event.target.value)}
                          maxLength={4000}
                          rows={4}
                          required
                          placeholder="Summarize the investigation performed, facts established, customer explanation and evidence reviewed…"
                          className="mt-1.5 w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs leading-5 outline-none focus:border-accent"
                        />
                      </label>
                      <div className="mt-3">
                        <label className="block text-[10px] font-semibold text-foreground">
                          Compliance Officer recommendation
                          <textarea
                            value={escalationRecommendation}
                            onChange={(event) => setEscalationRecommendation(event.target.value)}
                            maxLength={2000}
                            rows={3}
                            required
                            placeholder="Explain whether STR consideration is recommended and why. The Principal Officer makes the final decision."
                            className="mt-1.5 w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs leading-5 outline-none focus:border-accent"
                          />
                        </label>
                      </div>
                      <div className="mt-2 flex items-center justify-between text-[9px] text-muted">
                        <span>Escalation is recorded permanently in the case activity history.</span>
                        <span className="tabular-nums">{escalationSummary.length}/4000</span>
                      </div>
                      <button
                        type="submit"
                        disabled={busy || !escalationSummary.trim() || !escalationRecommendation.trim()}
                        className="mt-3 w-full justify-center rounded-xl bg-amber-700 px-4 py-2.5 text-xs font-semibold text-white transition hover:bg-amber-800 disabled:cursor-not-allowed disabled:opacity-50 dark:bg-amber-600 dark:hover:bg-amber-500"
                      >
                        {busy ? "Escalating case…" : "Escalate case to Principal Officer"}
                      </button>
                    </form>
                  )}

                  {["OPEN", "UNDER_INVESTIGATION"].includes(detail.status) && (
                    <form onSubmit={addNote} className="rounded-xl border border-default bg-surface p-4">
                      <div className="mb-3 flex items-center gap-2"><NotebookPen size={14} className="text-accent" /><p className="text-xs font-semibold">Add investigation note</p></div>
                      <textarea value={note} onChange={(event) => setNote(event.target.value)} maxLength={4000} rows={4} placeholder="Record factual findings, customer explanations, evidence reviewed or next investigative steps…" className="w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs leading-5 outline-none focus:border-accent" />
                      <div className="mt-2 flex items-center justify-between"><p className="text-[9px] text-muted">Append-only activity · Maximum 4,000 characters</p><p className="text-[9px] tabular-nums text-muted">{note.length}/4000</p></div>
                      <button type="submit" disabled={busy || !note.trim()} className="primary-button mt-3 w-full justify-center disabled:opacity-50">{busy ? "Saving note…" : "Add to case history"}</button>
                    </form>
                  )}
                  {detail.status === "ESCALATED" && (
                    <div className="rounded-xl border border-amber-200/70 bg-amber-50/60 p-3 text-[10px] leading-5 text-amber-900 dark:border-amber-900/50 dark:bg-amber-950/20 dark:text-amber-200">
                      This case has been referred to the Principal Officer. Compliance Officer investigation edits are locked while the final case-level decision is pending.
                    </div>
                  )}
                </div>
              ) : null}
            </div>
          </div>
        </div>
      </EmployeePanel>
    </div>
  );
}
