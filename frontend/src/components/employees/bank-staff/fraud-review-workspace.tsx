"use client";

import { useCallback, useEffect, useState } from "react";
import { AlertTriangle, Check, ChevronDown, Eye, Mail, Phone, Search, ShieldAlert, UserRound, X } from "lucide-react";
import { employeeRequest, formatDate, formatMoney, getErrorMessage, humanize, type ApiPage } from "@/lib/employee-api";
import { EmployeeError, EmptyState, StatusPill } from "@/components/employees/shared/employee-ui";
import { RefreshButton, StaffPanel, WorkspaceLoading, WorkspaceNotice, WorkspacePagination } from "./bank-staff-workspace-ui";

type FraudItem = {
  transactionId: string;
  transactionType: string;
  fromAccountNumber?: string | null;
  toAccountNumber?: string | null;
  amount: number | string;
  fraudScore?: number | null;
  fraudStatus: string;
  transactionStatus: string;
  createdAt: string;
  fraudReasons: string[];
};

type FraudInvestigationDetails = {
  transactionId: string;
  transactionType: string;
  sourceAccountNumber?: string | null;
  sourceAccountHolderName?: string | null;
  sourceAccountHolderPhone?: string | null;
  sourceAccountHolderEmail?: string | null;
};

type Decision = "approve" | "reject";

function maskAccountNumber(value?: string | null) {
  if (!value) return "Not available";
  return value;
}

export function FraudReviewWorkspace() {
  const [page, setPage] = useState<ApiPage<FraudItem> | null>(null);
  const [pendingQueueTotal, setPendingQueueTotal] = useState<number | null>(null);
  const [pageNumber, setPageNumber] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [selected, setSelected] = useState<FraudItem | null>(null);
  const [investigation, setInvestigation] = useState<FraudInvestigationDetails | null>(null);
  const [investigationLoading, setInvestigationLoading] = useState(false);
  const [investigationError, setInvestigationError] = useState("");
  const [investigationAttempt, setInvestigationAttempt] = useState(0);
  const [search, setSearch] = useState("");
  const [riskFilter, setRiskFilter] = useState("ALL");
  const [outcomeFilter, setOutcomeFilter] = useState("ALL");
  const [transactionFilter, setTransactionFilter] = useState("ALL");
  const [typeFilter, setTypeFilter] = useState("ALL");
  const [decision, setDecision] = useState<Decision | null>(null);
  const [reason, setReason] = useState("");
  const [busyId, setBusyId] = useState("");

  const load = useCallback(async (targetPage: number) => {
    setLoading(true);
    setError("");
    try {
      const params = new URLSearchParams({ page: String(targetPage), size: "10", sort: "createdAt,desc" });
      if (search.trim()) params.set("search", search.trim());
      if (outcomeFilter !== "ALL") params.set("fraudStatus", outcomeFilter);
      if (transactionFilter !== "ALL") params.set("transactionStatus", transactionFilter);
      if (typeFilter !== "ALL") params.set("transactionType", typeFilter);
      if (riskFilter === "LOW") { params.set("minScore", "0"); params.set("maxScore", "30"); }
      if (riskFilter === "MEDIUM") { params.set("minScore", "31"); params.set("maxScore", "60"); }
      if (riskFilter === "HIGH") params.set("minScore", "61");
      const [registerResult, queueResult] = await Promise.allSettled([
        employeeRequest<ApiPage<FraudItem>>(`fraud/register?${params.toString()}`),
        employeeRequest<ApiPage<FraudItem>>("fraud/review-queue?page=0&size=1"),
      ]);

      if (registerResult.status === "rejected") throw registerResult.reason;

      const result = registerResult.value;
      setPage(result);
      setPageNumber(result.number ?? targetPage);
      setPendingQueueTotal(
        queueResult.status === "fulfilled" ? queueResult.value.totalElements : null,
      );
    } catch (e) {
      setError(getErrorMessage(e));
    } finally {
      setLoading(false);
    }
  }, [search, riskFilter, outcomeFilter, transactionFilter, typeFilter]);

  useEffect(() => {
    let cancelled = false;
    const start = async () => {
      await Promise.resolve();
      if (!cancelled) await load(0);
    };
    void start();
    return () => { cancelled = true; };
  }, [load]);

  useEffect(() => {
    const transactionId = selected?.transactionId;
    if (!transactionId || selected?.fraudStatus !== "HOLD" || selected?.transactionStatus !== "PENDING") return;

    let active = true;
    const controller = new AbortController();

    void Promise.resolve().then(async () => {
      try {
        const result = await employeeRequest<FraudInvestigationDetails>(
          `fraud/review-queue/${transactionId}/investigation`,
          { signal: controller.signal },
        );
        if (active) setInvestigation(result);
      } catch (requestError) {
        if (active && !(requestError instanceof Error && requestError.name === "AbortError")) {
          setInvestigationError(getErrorMessage(requestError));
        }
      } finally {
        if (active) setInvestigationLoading(false);
      }
    });

    return () => {
      active = false;
      controller.abort();
    };
  }, [selected?.transactionId, selected?.fraudStatus, selected?.transactionStatus, investigationAttempt]);

  const filteredItems = page?.content ?? [];

  async function submitDecision() {
    if (!selected || !decision) return;
    if (decision === "reject" && !reason.trim()) return;
    setBusyId(selected.transactionId);
    setError("");
    setNotice("");
    try {
      await employeeRequest(`fraud/review-queue/${selected.transactionId}/${decision}`, {
        method: "POST",
        ...(decision === "reject" ? { body: JSON.stringify({ reason: reason.trim() }) } : {}),
      });
      setNotice(`Transaction ${decision === "approve" ? "approved" : "rejected"}. The review queue has been refreshed.`);
      setSelected(null);
      setInvestigation(null);
      setInvestigationLoading(false);
      setDecision(null);
      setReason("");
      await load(pageNumber);
    } catch (e) {
      setError(getErrorMessage(e));
    } finally {
      setBusyId("");
    }
  }

  if (loading && !page) return <WorkspaceLoading label="Loading fraud review queue…" />;

  return (
    <div className="space-y-5">
      <div className="grid gap-3 sm:grid-cols-3">
        <div className="rounded-2xl border border-default bg-surface p-4"><p className="text-[9px] font-bold uppercase tracking-[0.15em] text-muted">Queue total</p><p className="mt-2 text-2xl font-semibold tabular-nums text-foreground">{pendingQueueTotal ?? "—"}</p><p className="mt-1 text-[10px] text-muted">Pending HOLD transactions awaiting manual review</p></div>
        <div className="rounded-2xl border border-default bg-surface p-4"><p className="text-[9px] font-bold uppercase tracking-[0.15em] text-muted">High risk · this page</p><p className="mt-2 text-2xl font-semibold tabular-nums text-rose-600">{(page?.content ?? []).filter((item) => (item.fraudScore ?? 0) >= 61).length}</p><p className="mt-1 text-[10px] text-muted">Risk score 61 and above</p></div>
        <div className="rounded-2xl border border-default bg-surface p-4"><p className="text-[9px] font-bold uppercase tracking-[0.15em] text-muted">Review discipline</p><p className="mt-2 text-sm font-semibold text-foreground">Evidence before decision</p><p className="mt-1 text-[10px] text-muted">Review the recorded indicators and transaction context.</p></div>
      </div>

      {notice && <WorkspaceNotice kind="success">{notice}</WorkspaceNotice>}
      {error && <EmployeeError message={error} onRetry={() => void load(pageNumber)} />}

      <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.15fr)_minmax(320px,.85fr)]">
        <StaffPanel title="Flagged transaction register" description="Search and filter the full fraud register across REVIEW, HOLD and BLOCK outcomes. Only held pending transactions can be approved or rejected." action={<RefreshButton onClick={() => void load(pageNumber)} loading={loading} />}>
          <div className="mb-4 grid gap-2 sm:grid-cols-2 xl:grid-cols-4">
            <label className="relative block"><Search size={14} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" /><input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search transaction or account…" className="w-full rounded-xl border border-default bg-background py-2.5 pl-9 pr-3 text-xs outline-none transition focus:border-accent" /></label>
            <label className="relative block"><select value={riskFilter} onChange={(e) => setRiskFilter(e.target.value)} className="w-full appearance-none rounded-xl border border-default bg-background px-3 py-2.5 pr-8 text-xs outline-none focus:border-accent"><option value="ALL">All risk scores</option><option value="HIGH">High · 61+</option><option value="MEDIUM">Medium · 31–60</option><option value="LOW">Low · 0–30</option></select><ChevronDown size={13} className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-muted" /></label>
            <label><select value={outcomeFilter} onChange={(e) => setOutcomeFilter(e.target.value)} className="w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs outline-none focus:border-accent"><option value="ALL">All fraud outcomes</option><option value="REVIEW">Review</option><option value="HOLD">Hold</option><option value="BLOCK">Block</option></select></label>
            <label><select value={transactionFilter} onChange={(e) => setTransactionFilter(e.target.value)} className="w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs outline-none focus:border-accent"><option value="ALL">All transaction states</option><option value="PENDING">Pending</option><option value="COMPLETED">Completed</option><option value="FAILED">Failed</option></select></label>
            <label><select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)} className="w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs outline-none focus:border-accent"><option value="ALL">All transaction types</option><option value="DEPOSIT">Deposit</option><option value="WITHDRAWAL">Withdrawal</option><option value="TRANSFER">Transfer</option></select></label>
          </div>
          {loading && page ? <p className="mb-3 text-[10px] text-muted">Refreshing queue…</p> : null}
          {!loading && page && filteredItems.length === 0 ? <EmptyState title={page?.content.length ? "No matching transactions" : "The review queue is clear"} description={page?.content.length ? "Try a different search term or risk-score filter." : "New transactions flagged for manual review will appear here."} /> : (
            <div className="space-y-2">
              {filteredItems.map((item) => {
                const active = selected?.transactionId === item.transactionId;
                const score = item.fraudScore;
                const riskTone = score == null ? "text-muted" : score >= 61 ? "text-rose-600" : score >= 31 ? "text-amber-600" : "text-emerald-600";
                return <button key={item.transactionId} type="button" onClick={() => { setSelected(item); setDecision(null); setReason(""); setInvestigation(null); setInvestigationError(""); setInvestigationLoading(item.fraudStatus === "HOLD" && item.transactionStatus === "PENDING"); setInvestigationAttempt((attempt) => attempt + 1); }} className={`w-full rounded-xl border p-4 text-left transition ${active ? "border-accent bg-accent-soft/40 shadow-sm" : "border-default hover:border-accent/60 hover:bg-surface-secondary/60"}`}>
                  <div className="flex flex-wrap items-start justify-between gap-2"><div className="min-w-0"><p className="text-xs font-semibold text-foreground">{humanize(item.transactionType)}</p><p className="mt-1 truncate font-mono text-[9px] text-muted">{item.transactionId}</p></div><span className="rounded-full bg-rose-500/10 px-2.5 py-1 text-[9px] font-bold uppercase tracking-wider text-rose-700 dark:text-rose-300">{item.fraudStatus === "BLOCK" ? "Automatically blocked" : item.fraudStatus === "REVIEW" ? "Completed · flagged" : item.transactionStatus === "PENDING" ? "Awaiting staff review" : "Held transaction"}</span></div>
                  <div className="mt-3 grid grid-cols-3 gap-2"><div><p className="text-[9px] text-muted">Amount</p><p className="mt-1 text-sm font-semibold text-foreground">{formatMoney(item.amount)}</p></div><div><p className="text-[9px] text-muted">Risk score</p><p className={`mt-1 text-sm font-semibold ${riskTone}`}>{score ?? "—"}<span className="ml-1 text-[9px] font-normal text-muted">points</span></p></div><div><p className="text-[9px] text-muted">Flagged</p><p className="mt-1 text-[10px] font-medium text-foreground">{formatDate(item.createdAt)}</p></div></div>
                  <div className="mt-3 flex items-center justify-between gap-3"><div className="flex flex-wrap gap-1.5"><StatusPill value={item.fraudStatus} /><StatusPill value={item.transactionStatus} /></div><span className="inline-flex items-center gap-1 text-[9px] font-semibold text-accent">Review details <Eye size={12} /></span></div>
                </button>;
              })}
            </div>
          )}
          {page && <div className="mt-4"><WorkspacePagination page={page} onPageChange={(next) => { setSelected(null); setInvestigation(null); setInvestigationLoading(false); setInvestigationError(""); void load(next); }} disabled={loading} /></div>}
        </StaffPanel>

        <div className="space-y-5">
          <StaffPanel title="Transaction assessment" description={selected ? "Review the available transaction evidence before recording a decision." : "Select a flagged transaction to inspect its details."}>
            {!selected ? <EmptyState title="No transaction selected" description="Choose an item from the register to see its risk indicators, account references and review actions." /> : <div className="space-y-4">
              <div className="rounded-xl bg-surface-secondary p-4"><p className="text-[9px] font-bold uppercase tracking-[0.15em] text-muted">Transaction reference</p><p className="mt-2 break-all font-mono text-[10px] text-foreground">{selected.transactionId}</p><p className="mt-3 text-2xl font-semibold tracking-tight text-foreground">{formatMoney(selected.amount)}</p><p className="mt-1 text-[10px] text-muted">{humanize(selected.transactionType)} · {formatDate(selected.createdAt)}</p></div>
              <div className="grid grid-cols-2 gap-3"><div className="rounded-xl border border-default p-3"><p className="text-[9px] text-muted">{selected.transactionType === "DEPOSIT" ? "Deposit source" : "Source account"}</p><p className="mt-1 break-all font-mono text-[10px] font-semibold text-foreground">{selected.transactionType === "DEPOSIT" ? "Bank Cash Account" : maskAccountNumber(selected.fromAccountNumber)}</p>{selected.transactionType === "DEPOSIT" ? <p className="mt-1 text-[9px] text-muted">CASH_IN_HAND · pending posting</p> : null}</div><div className="rounded-xl border border-default p-3"><p className="text-[9px] text-muted">Destination account</p><p className="mt-1 break-all font-mono text-[10px] font-semibold text-foreground">{maskAccountNumber(selected.toAccountNumber)}</p></div></div>
              <section className="overflow-hidden rounded-2xl border border-default">
                <div className="flex items-center justify-between gap-3 border-b border-default bg-surface-secondary/70 px-4 py-3">
                  <div className="flex items-center gap-2"><UserRound size={15} className="text-accent" /><p className="text-[10px] font-bold uppercase tracking-[0.13em] text-foreground">{selected.transactionType === "DEPOSIT" ? "Deposit funding details" : "Account holder verification"}</p></div>
                  <span className="rounded-full bg-emerald-500/10 px-2 py-1 text-[8px] font-bold uppercase tracking-wider text-emerald-700 dark:text-emerald-300">On-demand details</span>
                </div>
                <div className="space-y-3 p-4">
                  {investigationLoading ? <p className="text-xs text-muted">{selected.transactionType === "DEPOSIT" ? "Loading deposit investigation details…" : "Loading registered account-holder details…"}</p> : null}
                  {investigationError ? <div className="space-y-2"><p className="text-xs text-rose-600">{investigationError}</p><button type="button" onClick={() => { setInvestigationError(""); setInvestigationLoading(
                    selected.fraudStatus === "HOLD" &&
                    selected.transactionStatus === "PENDING"
                  ); setInvestigationAttempt((attempt) => attempt + 1); }} className="text-xs font-semibold text-accent hover:underline">Retry contact lookup</button></div> : null}
                  {!investigationLoading && !investigationError && investigation ? (
                    selected.transactionType === "DEPOSIT" ? (
                      <div className="space-y-2">
                        <p className="text-xs leading-5 text-foreground">This deposit is funded through the bank&apos;s <strong>Bank Cash Account (CASH_IN_HAND)</strong>, not another customer account. The bank-side ledger debit and the credit to the destination customer account are recorded only after this held deposit is approved.</p>
                        <p className="rounded-lg bg-amber-500/10 px-3 py-2 text-[10px] leading-5 text-amber-800 dark:text-amber-200">The destination account number is shown above. The current investigation response does not include the destination account holder&apos;s registered contact details.</p>
                      </div>
                    ) : investigation.sourceAccountHolderName ? (
                      <>
                        <div><p className="text-[9px] font-semibold uppercase tracking-wider text-muted">Registered account holder</p><p className="mt-1 text-base font-semibold text-foreground">{investigation.sourceAccountHolderName}</p><p className="mt-1 font-mono text-[10px] text-muted">Source account · {maskAccountNumber(investigation.sourceAccountNumber)}</p></div>
                        <div className="grid gap-2 sm:grid-cols-2">
                          <div className="min-w-0 rounded-xl border border-default p-3"><p className="text-[9px] font-semibold uppercase tracking-wider text-muted">Registered phone</p><p className="mt-1 break-all text-xs font-semibold text-foreground">{investigation.sourceAccountHolderPhone || "Not registered"}</p>{investigation.sourceAccountHolderPhone ? <a href={`tel:${investigation.sourceAccountHolderPhone.replace(/[^+\d]/g, "")}`} className="mt-2 inline-flex items-center gap-1.5 text-[10px] font-semibold text-accent hover:underline"><Phone size={12} /> Call account holder</a> : null}</div>
                          <div className="min-w-0 rounded-xl border border-default p-3"><p className="text-[9px] font-semibold uppercase tracking-wider text-muted">Registered email</p><p className="mt-1 break-all text-xs font-semibold text-foreground">{investigation.sourceAccountHolderEmail || "Not registered"}</p>{investigation.sourceAccountHolderEmail ? <a href={`mailto:${investigation.sourceAccountHolderEmail}`} className="mt-2 inline-flex items-center gap-1.5 text-[10px] font-semibold text-accent hover:underline"><Mail size={12} /> Email account holder</a> : null}</div>
                        </div>
                        <p className="rounded-lg bg-amber-500/10 px-3 py-2 text-[10px] leading-5 text-amber-800 dark:text-amber-200">Verify the transaction with the registered account holder through approved bank channels. Never request their transaction PIN, password or OTP.</p>
                      </>
                    ) : <p className="text-xs leading-5 text-muted">No outgoing customer source-account holder was returned for this transaction.</p>
                  ) : null}
                </div>
              </section>
              <div className="flex items-center justify-between rounded-xl border border-default px-4 py-3"><div><p className="text-[10px] text-muted">Fraud risk score</p><p className="mt-1 text-xl font-semibold text-foreground">{selected.fraudScore ?? "Not scored"}<span className="ml-1 text-[10px] font-normal text-muted">{selected.fraudScore == null ? "" : "points"}</span></p></div><ShieldAlert size={22} className="text-amber-600" /></div>
              <div><p className="mb-2 flex items-center gap-2 text-[10px] font-bold uppercase tracking-wider text-muted"><AlertTriangle size={13} /> Recorded risk indicators</p>{selected.fraudReasons?.length ? <ul className="space-y-2">{selected.fraudReasons.map((item, index) => <li key={`${selected.transactionId}-${index}`} className="rounded-lg border border-amber-200/70 bg-amber-50/70 px-3 py-2 text-xs leading-5 text-amber-950 dark:border-amber-900 dark:bg-amber-950/20 dark:text-amber-100">{item}</li>)}</ul> : <p className="rounded-lg border border-dashed border-default p-3 text-xs text-muted">No risk-reason details were returned for this transaction.</p>}</div>
              {!investigationLoading && !investigation && !investigationError ? <p className="text-[10px] text-muted">Load the account-holder investigation details before recording a decision.</p> : null}
              <div className="flex flex-wrap gap-2">{selected.fraudStatus === "HOLD" && selected.transactionStatus === "PENDING" ? <><button type="button" disabled={!!busyId || investigationLoading || !investigation || !!investigationError} onClick={() => setDecision("reject")} className="inline-flex flex-1 items-center justify-center gap-2 rounded-xl border border-rose-200 px-3 py-2.5 text-xs font-semibold text-rose-700 transition hover:bg-rose-50 disabled:opacity-50 dark:border-rose-900 dark:text-rose-300 dark:hover:bg-rose-950/30"><X size={14} /> Reject</button><button type="button" disabled={!!busyId || investigationLoading || !investigation || !!investigationError} onClick={() => setDecision("approve")} className="primary-button flex-1 justify-center !py-2.5 disabled:opacity-50"><Check size={14} /> Approve</button></> : <p className="w-full rounded-lg bg-surface-secondary px-3 py-2 text-[10px] leading-5 text-muted">This record is read-only in the fraud register. Staff decisions are available only for transactions that are currently HOLD and PENDING.</p>}</div>
              {decision && <form onSubmit={(event) => { event.preventDefault(); void submitDecision(); }} className="space-y-3 rounded-xl border border-default bg-surface-secondary/60 p-4">
                <div><p className="text-xs font-semibold text-foreground">Confirm {decision === "approve" ? "approval" : "rejection"}</p><p className="mt-1 text-[10px] leading-5 text-muted">{decision === "approve" ? "You are submitting an approval decision to the banking service." : "A reason is required so the rejection is properly documented."}</p></div>
                {decision === "reject" && <label className="block text-[10px] font-semibold text-foreground">Decision reason<textarea required minLength={3} maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} rows={3} placeholder="Explain the reason for rejecting this transaction…" className="mt-1.5 w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs outline-none focus:border-accent" /></label>}
                <div className="flex gap-2"><button type="button" onClick={() => { setDecision(null); setReason(""); }} className="secondary-button flex-1 justify-center !py-2.5">Cancel</button><button type="submit" disabled={!!busyId || (decision === "reject" && !reason.trim())} className="primary-button flex-1 justify-center !py-2.5 disabled:opacity-50">{busyId ? "Submitting…" : `Confirm ${decision}`}</button></div>
              </form>}
            </div>}
          </StaffPanel>
          <WorkspaceNotice kind="info">Only decide after reviewing the recorded indicators and available transaction context. The banking backend remains responsible for authorization and the final transaction state.</WorkspaceNotice>
        </div>
      </div>
    </div>
  );
}
