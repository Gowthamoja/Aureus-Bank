"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { CalendarClock, ClipboardList, FileClock, Search, ShieldAlert } from "lucide-react";
import { employeeRequest, formatDate, formatMoney, getErrorMessage, humanize, type ApiPage } from "@/lib/employee-api";
import { EmployeeError, EmptyState, StatusPill } from "@/components/employees/shared/employee-ui";
import { RefreshButton, StaffPanel, WorkspaceLoading, WorkspaceNotice, WorkspacePagination } from "./bank-staff-workspace-ui";

type DelinquentLoan = {
  loanId: string;
  customerId: string;
  customerName: string;
  customerEmail: string;
  loanType: string;
  approvedAmount: number | string;
  outstandingPrincipal: number | string;
  overdueEmiCount: number;
  overdueAmount: number | string;
  oldestOverdueDueDate: string;
  daysPastDue: number;
  delinquencyStage: string;
  loanStatus: string;
};
type RecoveryAction = {
  id: string;
  loanId: string;
  actionType: string;
  notes: string;
  promisedPaymentDate?: string | null;
  createdAt: string;
  employeeEmail?: string;
};

const ACTION_TYPES = ["CONTACT_ATTEMPT", "PROMISE_TO_PAY", "FOLLOW_UP", "ESCALATION", "NOTE"];

export function LoanRecoveryWorkspace() {
  const [page, setPage] = useState<ApiPage<DelinquentLoan> | null>(null);
  const [pageNumber, setPageNumber] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [searchInput, setSearchInput] = useState("");
  const [appliedSearch, setAppliedSearch] = useState("");
  const [stageFilter, setStageFilter] = useState("ALL");
  const [selected, setSelected] = useState<DelinquentLoan | null>(null);
  const [actions, setActions] = useState<RecoveryAction[]>([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [actionType, setActionType] = useState(ACTION_TYPES[0]);
  const [notes, setNotes] = useState("");
  const [promiseDate, setPromiseDate] = useState("");
  const [busy, setBusy] = useState(false);
  const [confirmDefault, setConfirmDefault] = useState(false);
  const [defaultReason, setDefaultReason] = useState("");
  const historyController = useRef<AbortController | null>(null);

  const load = useCallback(async (targetPage: number, searchTerm = "") => {
    setLoading(true);
    setError("");
    try {
      const query = new URLSearchParams({ page: String(targetPage), size: "10" });
      if (searchTerm.trim()) query.set("search", searchTerm.trim());
      const result = await employeeRequest<ApiPage<DelinquentLoan>>(`loans/staff/delinquency?${query}`);
      setPage(result);
      setPageNumber(result.number ?? targetPage);
    } catch (e) {
      setError(getErrorMessage(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    const start = async () => {
      await Promise.resolve();
      if (!cancelled) await load(0, "");
    };
    void start();
    return () => { cancelled = true; };
  }, [load]);

  const visibleLoans = useMemo(() => stageFilter === "ALL" ? page?.content ?? [] : (page?.content ?? []).filter((loan) => loan.delinquencyStage === stageFilter), [page, stageFilter]);
  const currentPageOverdue = (page?.content ?? []).reduce((total, loan) => total + Number(loan.overdueAmount || 0), 0);
  const currentPageHighPriority = (page?.content ?? []).filter((loan) => Number(loan.daysPastDue) >= 30).length;

  async function openLoan(loan: DelinquentLoan) {
    historyController.current?.abort();
    const controller = new AbortController();
    historyController.current = controller;
    setSelected(loan);
    setActions([]);
    setNotice("");
    setError("");
    setConfirmDefault(false);
    setHistoryLoading(true);
    try {
      const data = await employeeRequest<RecoveryAction[]>(
        `loans/staff/${loan.loanId}/recovery-actions`,
        { signal: controller.signal },
      );
      if (historyController.current === controller) setActions(data ?? []);
    } catch (e) {
      if (!(e instanceof Error && e.name === "AbortError") &&
          historyController.current === controller) {
        setError(getErrorMessage(e));
      }
    } finally {
      if (historyController.current === controller) {
        historyController.current = null;
        setHistoryLoading(false);
      }
    }
  }

  useEffect(() => () => historyController.current?.abort(), []);

  async function submitAction(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected || !notes.trim()) return;
    if (actionType === "PROMISE_TO_PAY" && !promiseDate) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await employeeRequest(`loans/staff/${selected.loanId}/recovery-actions`, {
        method: "POST",
        body: JSON.stringify({ actionType, notes: notes.trim(), ...(actionType === "PROMISE_TO_PAY" && promiseDate ? { promisedPaymentDate: promiseDate } : {}) }),
      });
      const current = selected;
      setNotes("");
      setPromiseDate("");
      await openLoan(current);
      setNotice("Recovery action recorded successfully.");
    } catch (e) {
      setError(getErrorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  async function submitDefault(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected || selected.delinquencyStage !== "DEFAULT_REVIEW_ELIGIBLE" || !defaultReason.trim()) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await employeeRequest(`loans/staff/${selected.loanId}/default`, { method: "POST", body: JSON.stringify({ reason: defaultReason.trim() }) });
      setNotice("Loan default confirmation was submitted to the banking service.");
      historyController.current?.abort();
      historyController.current = null;
      setHistoryLoading(false);
      setSelected(null);
      setActions([]);
      setConfirmDefault(false);
      setDefaultReason("");
      await load(pageNumber, appliedSearch);
    } catch (e) {
      setError(getErrorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !page) return <WorkspaceLoading label="Loading delinquency portfolio…" />;

  return (
    <div className="space-y-5">
      <div className="grid gap-3 sm:grid-cols-3">
        <div className="rounded-2xl border border-default bg-surface p-4"><p className="text-[9px] font-bold uppercase tracking-[0.15em] text-muted">Delinquent loans</p><p className="mt-2 text-2xl font-semibold tabular-nums text-foreground">{page?.totalElements ?? "—"}</p><p className="mt-1 text-[10px] text-muted">Matching the current search</p></div>
        <div className="rounded-2xl border border-default bg-surface p-4"><p className="text-[9px] font-bold uppercase tracking-[0.15em] text-muted">Overdue · current page</p><p className="mt-2 text-xl font-semibold tabular-nums text-foreground">{formatMoney(currentPageOverdue)}</p><p className="mt-1 text-[10px] text-muted">Sum of displayed records only</p></div>
        <div className="rounded-2xl border border-default bg-surface p-4"><p className="text-[9px] font-bold uppercase tracking-[0.15em] text-muted">30+ days past due</p><p className="mt-2 text-2xl font-semibold tabular-nums text-rose-600">{currentPageHighPriority}</p><p className="mt-1 text-[10px] text-muted">On the current page</p></div>
      </div>

      {notice && <WorkspaceNotice kind="success">{notice}</WorkspaceNotice>}
      {error && <EmployeeError message={error} onRetry={() => void load(pageNumber, appliedSearch)} />}

      <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.1fr)_minmax(340px,.9fr)]">
        <StaffPanel title="Delinquency portfolio" description="Overdue loans returned by the staff delinquency service." action={<RefreshButton onClick={() => void load(pageNumber, appliedSearch)} loading={loading} />}>
          <form onSubmit={(event) => { event.preventDefault(); historyController.current?.abort(); historyController.current = null; setHistoryLoading(false); setAppliedSearch(searchInput.trim()); setSelected(null); setActions([]); void load(0, searchInput.trim()); }} className="mb-3 flex gap-2"><label className="relative min-w-0 flex-1"><Search size={13} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" /><input value={searchInput} onChange={(e) => setSearchInput(e.target.value)} placeholder="Search customer or loan…" className="w-full rounded-xl border border-default bg-background py-2.5 pl-9 pr-3 text-xs outline-none focus:border-accent" /></label><button className="primary-button !px-4 !py-2.5">Search</button></form>
          <p className="mb-2 text-[9px] text-muted">Stage filters apply to the currently loaded page only.</p><div className="mb-4 flex flex-wrap gap-1.5">{[{value:"ALL",label:"All stages"},{value:"EARLY_DELINQUENCY",label:"Early"},{value:"DELINQUENT",label:"Delinquent"},{value:"SEVERE_DELINQUENCY",label:"Severe"},{value:"DEFAULT_REVIEW_ELIGIBLE",label:"Default review"}].map((item) => <button key={item.value} type="button" onClick={() => setStageFilter(item.value)} className={`rounded-full border px-3 py-1.5 text-[9px] font-semibold transition ${stageFilter === item.value ? "border-accent bg-accent-soft text-foreground" : "border-default text-muted hover:border-accent/60 hover:text-foreground"}`}>{item.label}</button>)}</div>
          {loading && page ? <p className="mb-2 text-[10px] text-muted">Refreshing portfolio…</p> : null}
          {!loading && page && visibleLoans.length === 0 ? <EmptyState title={page?.content.length ? "No loans in this stage" : "No delinquent loans found"} description={page?.content.length ? "Choose another delinquency stage to see the current page's records." : "No overdue loans match the current search."} /> : <div className="space-y-2">
            {visibleLoans.map((loan) => <button key={loan.loanId} type="button" disabled={busy} onClick={() => void openLoan(loan)} className={`w-full rounded-xl border p-4 text-left transition ${selected?.loanId === loan.loanId ? "border-accent bg-accent-soft/40" : "border-default hover:border-accent/60 hover:bg-surface-secondary/60"}`}>
              <div className="flex flex-wrap items-start justify-between gap-2"><div className="min-w-0"><p className="text-xs font-semibold text-foreground">{loan.customerName}</p><p className="mt-1 truncate text-[10px] text-muted">{loan.customerEmail} · {humanize(loan.loanType)}</p></div><StatusPill value={loan.loanStatus} /></div>
              <div className="mt-3 grid grid-cols-3 gap-2"><div><p className="text-[9px] text-muted">Overdue</p><p className="mt-1 text-sm font-semibold text-foreground">{formatMoney(loan.overdueAmount)}</p></div><div><p className="text-[9px] text-muted">Days past due</p><p className={`mt-1 text-sm font-semibold ${loan.daysPastDue >= 30 ? "text-rose-600" : "text-foreground"}`}>{loan.daysPastDue}</p></div><div><p className="text-[9px] text-muted">Overdue EMIs</p><p className="mt-1 text-sm font-semibold text-foreground">{loan.overdueEmiCount}</p></div></div>
              <div className="mt-3 flex items-center justify-between gap-2 text-[9px] text-muted"><span>{humanize(loan.delinquencyStage)}</span><span>Oldest due · {loan.oldestOverdueDueDate || "—"}</span></div>
            </button>)}
          </div>}
          {page && <div className="mt-4"><WorkspacePagination page={page} onPageChange={(next) => { historyController.current?.abort(); historyController.current = null; setHistoryLoading(false); setSelected(null); setActions([]); void load(next, appliedSearch); }} disabled={loading} /></div>}
        </StaffPanel>

        <div className="space-y-5">
          <StaffPanel title="Recovery case file" description={selected ? `${selected.customerName} · ${humanize(selected.loanType)}` : "Select a delinquent loan to inspect its case and record follow-up."}>
            {!selected ? <EmptyState title="No case selected" description="Choose a loan from the portfolio to view its exposure, repayment delay and recovery history." /> : <div className="space-y-4">
              <div className="rounded-xl bg-surface-secondary p-4"><p className="text-[9px] font-bold uppercase tracking-wider text-muted">Loan reference</p><p className="mt-1 break-all font-mono text-[10px] text-foreground">{selected.loanId}</p><p className="mt-3 text-xl font-semibold text-foreground">{formatMoney(selected.overdueAmount)}<span className="ml-2 text-[10px] font-normal text-muted">overdue</span></p><div className="mt-3 grid grid-cols-2 gap-3 border-t border-default pt-3"><div><p className="text-[9px] text-muted">Outstanding principal</p><p className="mt-1 text-xs font-semibold text-foreground">{formatMoney(selected.outstandingPrincipal)}</p></div><div><p className="text-[9px] text-muted">Approved amount</p><p className="mt-1 text-xs font-semibold text-foreground">{formatMoney(selected.approvedAmount)}</p></div></div></div>
              <div className="grid grid-cols-2 gap-2"><div className="rounded-xl border border-default p-3"><p className="text-[9px] text-muted">Customer</p><p className="mt-1 text-xs font-semibold text-foreground">{selected.customerName}</p><p className="mt-1 break-all text-[9px] text-muted">{selected.customerEmail}</p></div><div className="rounded-xl border border-default p-3"><p className="text-[9px] text-muted">Delinquency</p><p className="mt-1 text-xs font-semibold text-foreground">{selected.daysPastDue} days</p><p className="mt-1 text-[9px] text-muted">{selected.overdueEmiCount} overdue instalments</p></div></div>
              <form onSubmit={(event) => void submitAction(event)} className="space-y-3 rounded-xl border border-default p-4">
                <div><p className="text-xs font-semibold text-foreground">Record recovery activity</p><p className="mt-1 text-[10px] leading-5 text-muted">Keep notes factual, relevant and suitable for the case history.</p></div>
                <label className="block text-[10px] font-semibold text-foreground">Action type<select value={actionType} onChange={(e) => { setActionType(e.target.value); if (e.target.value !== "PROMISE_TO_PAY") setPromiseDate(""); }} className="mt-1.5 w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs">{ACTION_TYPES.map((type) => <option key={type} value={type}>{humanize(type)}</option>)}</select></label>
                {actionType === "PROMISE_TO_PAY" && <label className="block text-[10px] font-semibold text-foreground">Promised payment date<input required type="date" value={promiseDate} onChange={(e) => setPromiseDate(e.target.value)} className="mt-1.5 w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs" /></label>}
                <label className="block text-[10px] font-semibold text-foreground">Case notes<textarea required minLength={3} maxLength={2000} value={notes} onChange={(e) => setNotes(e.target.value)} rows={3} placeholder="Record the contact attempt, customer response or agreed next step…" className="mt-1.5 w-full resize-y rounded-xl border border-default bg-background px-3 py-2.5 text-xs outline-none focus:border-accent" /><span className="mt-1 block text-right text-[9px] font-normal text-muted">{notes.length}/2000</span></label>
                <button disabled={busy || !notes.trim() || (actionType === "PROMISE_TO_PAY" && !promiseDate)} className="primary-button w-full justify-center !py-2.5 disabled:opacity-50"><ClipboardList size={14} /> {busy ? "Saving…" : "Record recovery action"}</button>
              </form>
              {selected.loanStatus !== "DEFAULTED" && selected.delinquencyStage === "DEFAULT_REVIEW_ELIGIBLE" && <div className="rounded-xl border border-rose-200 p-4 dark:border-rose-900"><div className="flex items-start gap-2"><ShieldAlert size={15} className="mt-0.5 text-rose-600" /><div><p className="text-xs font-semibold text-foreground">Confirm loan default</p><p className="mt-1 text-[10px] leading-5 text-muted">This is a consequential status change. Confirm only after the required review.</p></div></div>
                {!confirmDefault ? <button type="button" disabled={busy} onClick={() => setConfirmDefault(true)} className="mt-3 w-full rounded-lg border border-rose-200 px-3 py-2 text-[10px] font-semibold text-rose-700 transition hover:bg-rose-50 disabled:opacity-50 dark:border-rose-900 dark:text-rose-300 dark:hover:bg-rose-950/30">Start default confirmation</button> : <form onSubmit={(event) => void submitDefault(event)} className="mt-3 space-y-2"><label className="block text-[10px] font-semibold text-foreground">Reason for confirming default<textarea required minLength={3} maxLength={1000} value={defaultReason} onChange={(e) => setDefaultReason(e.target.value)} rows={3} className="mt-1.5 w-full rounded-lg border border-default bg-background px-3 py-2 text-xs outline-none focus:border-accent" /></label><div className="flex gap-2"><button type="button" onClick={() => { setConfirmDefault(false); setDefaultReason(""); }} className="secondary-button flex-1 justify-center !py-2">Cancel</button><button disabled={busy || !defaultReason.trim()} className="flex-1 rounded-lg bg-rose-700 px-3 py-2 text-[10px] font-semibold text-white disabled:opacity-50">{busy ? "Submitting…" : "Confirm default"}</button></div></form>}</div>}
              {selected.loanStatus !== "DEFAULTED" && selected.delinquencyStage !== "DEFAULT_REVIEW_ELIGIBLE" ? <p className="rounded-xl border border-default bg-surface-secondary px-3 py-2.5 text-[10px] leading-5 text-muted">Default confirmation is not available yet. This loan has not reached the bank&apos;s configured default-review threshold.</p> : null}
            </div>}
          </StaffPanel>

          {selected && <StaffPanel title="Recovery timeline" description="Recorded follow-up actions returned for this loan." action={<FileClock size={16} className="text-muted" />}>
            {historyLoading ? <p className="py-5 text-center text-xs text-muted">Loading recovery history…</p> : actions.length === 0 ? <EmptyState title="No recovery activity recorded" description="The timeline will appear here after the first recovery action is saved." /> : <div className="space-y-4">{actions.map((action, index) => <div key={action.id} className="relative pl-5"><span className="absolute left-0 top-1.5 h-2 w-2 rounded-full bg-accent" />{index !== actions.length - 1 && <span className="absolute bottom-[-17px] left-[3px] top-4 w-px bg-default" />}<div className="flex flex-wrap items-center justify-between gap-2"><p className="text-xs font-semibold text-foreground">{humanize(action.actionType)}</p><span className="text-[9px] text-muted">{formatDate(action.createdAt)}</span></div><p className="mt-1 text-xs leading-5 text-muted">{action.notes}</p>{action.promisedPaymentDate && <p className="mt-2 inline-flex items-center gap-1.5 rounded-lg bg-surface-secondary px-2.5 py-1.5 text-[9px] font-medium text-muted"><CalendarClock size={12} /> Promised payment · {action.promisedPaymentDate}</p>}{action.employeeEmail && <p className="mt-1 text-[9px] text-muted">Recorded by {action.employeeEmail}</p>}</div>)}</div>}
          </StaffPanel>}
        </div>
      </div>
      <WorkspaceNotice kind="info">Portfolio summary amounts labelled “current page” are calculated only from the records currently loaded. Default confirmation and recovery actions are submitted to the existing banking service and remain subject to backend authorization.</WorkspaceNotice>
    </div>
  );
}
