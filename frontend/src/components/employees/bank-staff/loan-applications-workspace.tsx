"use client";

import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent, type ReactNode } from "react";
import {
  BadgeCheck,
  Banknote,
  Check,
  ChevronDown,
  CircleAlert,
  FileCheck2,
  FileText,
  Search,
  ShieldCheck,
  Wallet,
  X,
} from "lucide-react";
import {
  employeeRequest,
  formatDate,
  formatMoney,
  getErrorMessage,
  humanize,
  type ApiPage,
} from "@/lib/employee-api";
import {
  EmptyState,
  EmployeeError,
  StatusPill,
} from "@/components/employees/shared/employee-ui";
import {
  RefreshButton,
  StaffPanel,
  WorkspaceLoading,
  WorkspaceNotice,
  WorkspacePagination,
} from "./bank-staff-workspace-ui";

type LoanStatus =
  | "APPLIED"
  | "UNDER_REVIEW"
  | "APPROVED"
  | "REJECTED"
  | "DISBURSED"
  | "ACTIVE"
  | "CLOSED"
  | "DEFAULTED";

type LoanApplicationSummary = {
  id: string;
  customerName: string;
  loanType: string;
  requestedAmount: number | string;
  tenureMonths: number;
  status: LoanStatus;
  appliedAt: string;
};

type LoanApplicationDetails = {
  id: string;
  customerId: string;
  customerName: string;
  customerEmail: string;
  customerPhone?: string | null;
  disbursementAccountId: string;
  maskedDisbursementAccountNumber: string;
  disbursementAccountType: string;
  disbursementAccountStatus: string;
  loanType: string;
  requestedAmount: number | string;
  approvedAmount?: number | string | null;
  annualInterestRate?: number | string | null;
  tenureMonths: number;
  emiAmount?: number | string | null;
  outstandingAmount?: number | string | null;
  status: LoanStatus;
  purpose?: string | null;
  rejectionReason?: string | null;
  appliedAt: string;
  reviewedAt?: string | null;
  disbursedAt?: string | null;
};

type ReviewMode = "APPROVE" | "REJECT";

const STATUS_FILTERS = [
  { value: "ALL", label: "Action required + awaiting disbursement" },
  { value: "APPLIED", label: "New applications" },
  { value: "UNDER_REVIEW", label: "Under review" },
  { value: "APPROVED", label: "Awaiting disbursement" },
] as const;

function calculateEmi(principal: number, annualRate: number, months: number) {
  if (!Number.isFinite(principal) || principal <= 0 || months <= 0) return null;
  if (!Number.isFinite(annualRate) || annualRate < 0) return null;
  const monthlyRate = annualRate / 1200;
  if (monthlyRate === 0) return principal / months;
  const factor = Math.pow(1 + monthlyRate, months);
  return (principal * monthlyRate * factor) / (factor - 1);
}

function Field({
  label,
  value,
}: {
  label: string;
  value: ReactNode;
}) {
  return (
    <div className="min-w-0 rounded-xl border border-[#e7ebf0] bg-white p-3 dark:border-[#29384c] dark:bg-[#0d1928]">
      <p className="text-[9px] font-bold uppercase tracking-[0.13em] text-slate-500 dark:text-slate-400">
        {label}
      </p>
      <div className="mt-1.5 break-words text-xs font-semibold text-[#17283d] dark:text-[#edf1f7]">
        {value}
      </div>
    </div>
  );
}

export function LoanApplicationsWorkspace() {
  const [page, setPage] = useState<ApiPage<LoanApplicationSummary> | null>(null);
  const [pageNumber, setPageNumber] = useState(0);
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [searchInput, setSearchInput] = useState("");
  const [appliedSearch, setAppliedSearch] = useState("");
  const [selected, setSelected] = useState<LoanApplicationDetails | null>(null);
  const [selectedId, setSelectedId] = useState("");
  const [loading, setLoading] = useState(true);
  const [detailsLoading, setDetailsLoading] = useState(false);
  const [error, setError] = useState("");
  const [detailsError, setDetailsError] = useState("");
  const [notice, setNotice] = useState("");
  const [reviewMode, setReviewMode] = useState<ReviewMode | null>(null);
  const [approvedAmount, setApprovedAmount] = useState("");
  const [annualInterestRate, setAnnualInterestRate] = useState("");
  const [rejectionReason, setRejectionReason] = useState("");
  const [confirmDisbursement, setConfirmDisbursement] = useState(false);
  const [busy, setBusy] = useState(false);
  const detailsController = useRef<AbortController | null>(null);

  const load = useCallback(
    async (
      targetPage: number,
      selectedStatus = "ALL",
      searchTerm = "",
    ) => {
      setLoading(true);
      setError("");
      try {
        const query = new URLSearchParams({
          page: String(targetPage),
          size: "10",
        });
        if (selectedStatus !== "ALL") query.set("status", selectedStatus);
        if (searchTerm.trim()) query.set("search", searchTerm.trim());
        const result = await employeeRequest<ApiPage<LoanApplicationSummary>>(
          `loans/staff/applications?${query.toString()}`,
        );
        setPage(result);
        setPageNumber(result.number ?? targetPage);
      } catch (requestError) {
        setError(getErrorMessage(requestError));
      } finally {
        setLoading(false);
      }
    },
    [],
  );

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (active) void load(0, "ALL", "");
    });
    return () => {
      active = false;
    };
  }, [load]);

  const loadDetails = useCallback(async (loanId: string) => {
    detailsController.current?.abort();
    const controller = new AbortController();
    detailsController.current = controller;
    setDetailsLoading(true);
    setDetailsError("");
    setSelectedId(loanId);
    setSelected(null);
    setReviewMode(null);
    setConfirmDisbursement(false);
    try {
      const details = await employeeRequest<LoanApplicationDetails>(
        `loans/staff/applications/${loanId}`,
        { signal: controller.signal },
      );
      if (detailsController.current !== controller) return;
      setSelected(details);
      setApprovedAmount(String(details.requestedAmount));
      setAnnualInterestRate(
        details.annualInterestRate == null
          ? ""
          : String(details.annualInterestRate),
      );
    } catch (requestError) {
      if (!(requestError instanceof Error && requestError.name === "AbortError")) {
        setDetailsError(getErrorMessage(requestError));
      }
    } finally {
      if (detailsController.current === controller) {
        detailsController.current = null;
        setDetailsLoading(false);
      }
    }
  }, []);

  useEffect(() => () => detailsController.current?.abort(), []);

  function clearSelection() {
    detailsController.current?.abort();
    detailsController.current = null;
    setDetailsLoading(false);
    setSelected(null);
    setSelectedId("");
    setDetailsError("");
  }

  const emiPreview = useMemo(() => {
    if (!selected) return null;
    if (!annualInterestRate.trim()) return null;
    return calculateEmi(
      Number(approvedAmount),
      Number(annualInterestRate),
      selected.tenureMonths,
    );
  }, [selected, approvedAmount, annualInterestRate]);

  const pageCounts = useMemo(() => {
    const items = page?.content ?? [];
    return {
      new: items.filter((item) => item.status === "APPLIED").length,
      review: items.filter((item) => item.status === "UNDER_REVIEW").length,
      approved: items.filter((item) => item.status === "APPROVED").length,
    };
  }, [page]);

  function applySearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAppliedSearch(searchInput.trim());
    clearSelection();
    void load(0, statusFilter, searchInput.trim());
  }

  function changeStatus(nextStatus: string) {
    setStatusFilter(nextStatus);
    clearSelection();
    void load(0, nextStatus, appliedSearch);
  }

  async function startReview() {
    if (!selected || selected.status !== "APPLIED") return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await employeeRequest(`loans/${selected.id}/start-review`, {
        method: "POST",
      });
      setNotice("Application moved into the review queue. You can now record the lending decision.");
      await load(pageNumber, statusFilter, appliedSearch);
      await loadDetails(selected.id);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  async function submitReview(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected || !reviewMode) return;

    const amount = Number(approvedAmount);
    const rate = Number(annualInterestRate);
    if (reviewMode === "APPROVE") {
      if (!Number.isFinite(amount) || amount <= 0 || amount > Number(selected.requestedAmount)) {
        setError("Enter an approved amount greater than zero and no higher than the requested amount.");
        return;
      }
      if (!Number.isFinite(rate) || rate < 0) {
        setError("Enter a valid non-negative annual interest rate.");
        return;
      }
    } else if (!rejectionReason.trim()) {
      setError("A rejection reason is required.");
      return;
    }

    setBusy(true);
    setError("");
    setNotice("");
    try {
      await employeeRequest(`loans/${selected.id}/review`, {
        method: "POST",
        body: JSON.stringify(
          reviewMode === "APPROVE"
            ? {
                approved: true,
                approvedAmount: amount,
                annualInterestRate: rate,
              }
            : {
                approved: false,
                rejectionReason: rejectionReason.trim(),
              },
        ),
      });
      const message =
        reviewMode === "APPROVE"
          ? "Loan application approved. It is now awaiting disbursement."
          : "Loan application rejected and the customer will be notified.";
      setNotice(message);
      setReviewMode(null);
      setRejectionReason("");
      await load(pageNumber, statusFilter, appliedSearch);
      await loadDetails(selected.id);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  async function disburseLoan() {
    if (!selected || selected.status !== "APPROVED") return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await employeeRequest(`loans/${selected.id}/disburse`, {
        method: "POST",
      });
      setNotice("Loan disbursed successfully. The repayment schedule has been generated.");
      setConfirmDisbursement(false);
      await load(pageNumber, statusFilter, appliedSearch);
      await loadDetails(selected.id);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !page) {
    return <WorkspaceLoading label="Loading loan application register…" />;
  }

  return (
    <div className="space-y-5">
      <div className="grid gap-3 sm:grid-cols-3">
        <div className="rounded-2xl border border-[#e2e7ed] bg-white p-4 dark:border-[#29384c] dark:bg-[#101d2d]">
          <p className="text-[9px] font-bold uppercase tracking-[0.15em] text-slate-500 dark:text-slate-400">Applications in this page</p>
          <p className="mt-2 text-2xl font-semibold tabular-nums text-[#17283d] dark:text-white">{page?.content.length ?? 0}</p>
          <p className="mt-1 text-[10px] text-slate-500 dark:text-slate-400">Of {page?.totalElements ?? 0} matching records</p>
        </div>
        <div className="rounded-2xl border border-[#e2e7ed] bg-white p-4 dark:border-[#29384c] dark:bg-[#101d2d]">
          <p className="text-[9px] font-bold uppercase tracking-[0.15em] text-slate-500 dark:text-slate-400">Awaiting review · this page</p>
          <p className="mt-2 text-2xl font-semibold tabular-nums text-amber-600">{pageCounts.new + pageCounts.review}</p>
          <p className="mt-1 text-[10px] text-slate-500 dark:text-slate-400">{pageCounts.new} new · {pageCounts.review} under review</p>
        </div>
        <div className="rounded-2xl border border-[#e2e7ed] bg-white p-4 dark:border-[#29384c] dark:bg-[#101d2d]">
          <p className="text-[9px] font-bold uppercase tracking-[0.15em] text-slate-500 dark:text-slate-400">Awaiting disbursement · this page</p>
          <p className="mt-2 text-2xl font-semibold tabular-nums text-emerald-600">{pageCounts.approved}</p>
          <p className="mt-1 text-[10px] text-slate-500 dark:text-slate-400">Approved applications</p>
        </div>
      </div>

      {notice ? <WorkspaceNotice kind="success">{notice}</WorkspaceNotice> : null}
      {error ? <EmployeeError message={error} onRetry={() => void load(pageNumber, statusFilter, appliedSearch)} /> : null}

      <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.05fr)_minmax(340px,.95fr)]">
        <StaffPanel
          title="Loan application register"
          description="Review new applications and track approved loans awaiting disbursement."
          action={<RefreshButton onClick={() => void load(pageNumber, statusFilter, appliedSearch)} loading={loading} />}
        >
          <form onSubmit={applySearch} className="mb-4 grid gap-2 sm:grid-cols-[minmax(0,1fr)_220px_auto]">
            <label className="relative block">
              <Search size={14} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
              <input
                value={searchInput}
                onChange={(event) => setSearchInput(event.target.value)}
                placeholder="Customer, email or account number…"
                maxLength={100}
                className="w-full rounded-xl border border-[#dce2e9] bg-white py-2.5 pl-9 pr-3 text-xs text-[#17283d] outline-none transition focus:border-[#c6a15b] dark:border-[#34445a] dark:bg-[#0d1928] dark:text-white"
              />
            </label>
            <label className="relative block">
              <select
                value={statusFilter}
                onChange={(event) => changeStatus(event.target.value)}
                className="w-full appearance-none rounded-xl border border-[#dce2e9] bg-white px-3 py-2.5 pr-8 text-xs text-[#17283d] outline-none focus:border-[#c6a15b] dark:border-[#34445a] dark:bg-[#0d1928] dark:text-white"
              >
                {STATUS_FILTERS.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
              </select>
              <ChevronDown size={13} className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-slate-400" />
            </label>
            <button type="submit" className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 text-xs font-semibold text-white transition hover:bg-[#203d61] dark:bg-[#d4b878] dark:text-[#142b4a] dark:hover:bg-[#e4ca91]">
              Search
            </button>
          </form>

          {loading && page ? <p className="mb-3 text-[10px] text-slate-500">Refreshing application register…</p> : null}
          {!loading && page && page.content.length === 0 ? (
            <EmptyState
              title="No applications found"
              description="There are no loan applications matching this status and search. Try another filter or refresh the register."
            />
          ) : (
            <div className="space-y-2">
              {(page?.content ?? []).map((application) => {
                const active = selected?.id === application.id;
                return (
                  <button
                    type="button"
                    key={application.id}
                    onClick={() => void loadDetails(application.id)}
                    className={`w-full rounded-xl border p-4 text-left transition ${
                      active
                        ? "border-[#c6a15b] bg-[#fbf8f1] shadow-sm dark:bg-[#2c281f]/50"
                        : "border-[#e7ebf0] bg-white hover:border-[#c6a15b]/70 hover:bg-slate-50 dark:border-[#29384c] dark:bg-[#0d1928] dark:hover:bg-[#142337]"
                    }`}
                  >
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="truncate text-xs font-semibold text-[#17283d] dark:text-[#edf1f7]">{application.customerName}</p>
                        <p className="mt-1 text-[10px] text-slate-500 dark:text-slate-400">{humanize(application.loanType)} loan · {application.tenureMonths} months</p>
                      </div>
                      <StatusPill value={application.status} />
                    </div>
                    <div className="mt-3 flex flex-wrap items-end justify-between gap-3">
                      <div>
                        <p className="text-[9px] text-slate-500 dark:text-slate-400">Requested amount</p>
                        <p className="mt-1 text-base font-semibold tabular-nums text-[#17283d] dark:text-white">{formatMoney(application.requestedAmount)}</p>
                      </div>
                      <div className="text-right">
                        <p className="text-[9px] text-slate-500 dark:text-slate-400">Submitted</p>
                        <p className="mt-1 text-[10px] font-medium text-[#17283d] dark:text-slate-200">{formatDate(application.appliedAt)}</p>
                      </div>
                    </div>
                  </button>
                );
              })}
            </div>
          )}
          {page ? (
            <div className="mt-4">
              <WorkspacePagination
                page={page}
                onPageChange={(nextPage) => {
                  clearSelection();
                  void load(nextPage, statusFilter, appliedSearch);
                }}
                disabled={loading}
              />
            </div>
          ) : null}
        </StaffPanel>

        <div className="space-y-5">
          <StaffPanel
            title="Application dossier"
            description="Customer and lending details are retrieved when you open an application."
            action={selected ? <span className="inline-flex items-center gap-1.5 text-[9px] font-semibold uppercase tracking-wider text-emerald-700 dark:text-emerald-300"><ShieldCheck size={13} /> Audited access</span> : undefined}
          >
            {detailsLoading ? (
              <div className="flex min-h-44 items-center justify-center text-xs text-slate-500">Loading application dossier…</div>
            ) : detailsError ? (
              <div className="space-y-3"><WorkspaceNotice kind="error">{detailsError}</WorkspaceNotice><button type="button" onClick={() => { if (selectedId) void loadDetails(selectedId); }} className="text-xs font-semibold text-[#9a783e] hover:underline">Retry details</button></div>
            ) : !selected ? (
              <EmptyState title="Select an application" description="Choose an application from the register to inspect the customer profile, loan terms and available actions." />
            ) : (
              <div className="space-y-4">
                <div className="rounded-2xl bg-[linear-gradient(120deg,#10243d,#244563)] p-4 text-white">
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0"><p className="text-[9px] font-bold uppercase tracking-[0.16em] text-[#e5d2a5]">Loan application</p><p className="mt-2 break-all font-mono text-[10px] text-slate-300">{selected.id}</p></div>
                    <FileCheck2 size={20} className="shrink-0 text-[#e5d2a5]" />
                  </div>
                  <p className="mt-4 text-2xl font-semibold tracking-tight">{formatMoney(selected.requestedAmount)}</p>
                  <p className="mt-1 text-[10px] text-slate-300">{humanize(selected.loanType)} · {selected.tenureMonths} month tenure</p>
                  <div className="mt-4 flex items-center justify-between gap-3 border-t border-white/15 pt-3"><StatusPill value={selected.status} /><span className="text-[9px] text-slate-300">Applied {formatDate(selected.appliedAt)}</span></div>
                </div>

                <section className="space-y-2">
                  <p className="flex items-center gap-2 text-[10px] font-bold uppercase tracking-[0.14em] text-slate-500 dark:text-slate-400"><FileText size={13} /> Applicant details</p>
                  <div className="grid grid-cols-2 gap-2">
                    <Field label="Customer" value={selected.customerName} />
                    <Field label="Customer reference" value={<span className="font-mono text-[10px]">{selected.customerId}</span>} />
                    <Field label="Email" value={selected.customerEmail ? <a className="break-all text-[#9a783e] hover:underline" href={`mailto:${selected.customerEmail}`}>{selected.customerEmail}</a> : "Not registered"} />
                    <Field label="Phone" value={selected.customerPhone ? <a className="text-[#9a783e] hover:underline" href={`tel:${selected.customerPhone.replace(/[^+\d]/g, "")}`}>{selected.customerPhone}</a> : "Not registered"} />
                  </div>
                </section>

                <section className="space-y-2">
                  <p className="flex items-center gap-2 text-[10px] font-bold uppercase tracking-[0.14em] text-slate-500 dark:text-slate-400"><Wallet size={13} /> Disbursement account</p>
                  <div className="grid grid-cols-2 gap-2">
                    <Field label="Account number" value={<span className="font-mono">{selected.maskedDisbursementAccountNumber}</span>} />
                    <Field label="Account type" value={humanize(selected.disbursementAccountType)} />
                    <Field label="Account status" value={humanize(selected.disbursementAccountStatus)} />
                    <Field label="Account reference" value={<span className="font-mono text-[10px]">{selected.disbursementAccountId}</span>} />
                  </div>
                  {selected.disbursementAccountStatus !== "ACTIVE" ? (
                    <WorkspaceNotice kind="error">The linked account is not active. The backend will reject disbursement until the account is eligible.</WorkspaceNotice>
                  ) : null}
                </section>

                <section className="space-y-2">
                  <p className="flex items-center gap-2 text-[10px] font-bold uppercase tracking-[0.14em] text-slate-500 dark:text-slate-400"><Banknote size={13} /> Loan terms</p>
                  <div className="grid grid-cols-2 gap-2">
                    <Field label="Requested amount" value={formatMoney(selected.requestedAmount)} />
                    <Field label="Tenure" value={`${selected.tenureMonths} months`} />
                    <Field label="Approved amount" value={selected.approvedAmount == null ? "Not approved" : formatMoney(selected.approvedAmount)} />
                    <Field label="Annual interest" value={selected.annualInterestRate == null ? "Not set" : `${selected.annualInterestRate}%`} />
                    <Field label="Monthly EMI" value={selected.emiAmount == null ? "Not calculated" : formatMoney(selected.emiAmount)} />
                    <Field label="Outstanding" value={selected.outstandingAmount == null ? "—" : formatMoney(selected.outstandingAmount)} />
                  </div>
                  <div className="rounded-xl border border-[#e7ebf0] p-3 dark:border-[#29384c]"><p className="text-[9px] font-bold uppercase tracking-[0.13em] text-slate-500 dark:text-slate-400">Application purpose</p><p className="mt-1.5 whitespace-pre-wrap text-xs leading-5 text-[#17283d] dark:text-slate-200">{selected.purpose || "No purpose provided."}</p></div>
                </section>

                {selected.rejectionReason ? <WorkspaceNotice kind="error">Rejection reason: {selected.rejectionReason}</WorkspaceNotice> : null}
                {selected.reviewedAt ? <p className="text-[10px] text-slate-500">Last reviewed: {formatDate(selected.reviewedAt)}</p> : null}
                {selected.disbursedAt ? <p className="text-[10px] text-slate-500">Disbursed: {formatDate(selected.disbursedAt)}</p> : null}

                {selected.status === "APPLIED" ? (
                  <div className="space-y-3 border-t border-[#e7ebf0] pt-4 dark:border-[#29384c]">
                    <div className="rounded-xl border border-amber-200 bg-amber-50 p-3 dark:border-amber-900 dark:bg-amber-950/20">
                      <p className="text-xs font-semibold text-amber-900 dark:text-amber-100">New application · not yet assigned for review</p>
                      <p className="mt-1 text-[10px] leading-5 text-amber-900/80 dark:text-amber-100/80">Start the review to record that this application has been picked up by the branch team. The customer will be notified.</p>
                    </div>
                    <button type="button" disabled={busy} onClick={() => void startReview()} className="inline-flex min-h-10 w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-3 text-xs font-semibold text-white transition hover:bg-[#203d61] disabled:opacity-50 dark:bg-[#d4b878] dark:text-[#142b4a]">{busy ? "Starting review…" : "Start application review"}</button>
                  </div>
                ) : null}

                {selected.status === "UNDER_REVIEW" ? (
                  <div className="space-y-3 border-t border-[#e7ebf0] pt-4 dark:border-[#29384c]">
                    {!reviewMode ? (
                      <>
                        <p className="text-[10px] font-semibold text-slate-600 dark:text-slate-300">Record a lending decision</p>
                        <div className="grid grid-cols-2 gap-2">
                          <button type="button" onClick={() => { setReviewMode("APPROVE"); setApprovedAmount(String(selected.requestedAmount)); setError(""); }} className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-3 text-xs font-semibold text-white transition hover:bg-[#203d61] dark:bg-[#d4b878] dark:text-[#142b4a]"><Check size={14} /> Approve</button>
                          <button type="button" onClick={() => { setReviewMode("REJECT"); setError(""); }} className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl border border-rose-200 px-3 text-xs font-semibold text-rose-700 transition hover:bg-rose-50 dark:border-rose-900 dark:text-rose-300 dark:hover:bg-rose-950/30"><X size={14} /> Reject</button>
                        </div>
                      </>
                    ) : (
                      <form onSubmit={submitReview} className="space-y-3 rounded-xl border border-[#e7ebf0] bg-slate-50/80 p-4 dark:border-[#29384c] dark:bg-[#0d1928]">
                        <div><p className="text-xs font-semibold text-[#17283d] dark:text-white">{reviewMode === "APPROVE" ? "Approve loan application" : "Reject loan application"}</p><p className="mt-1 text-[10px] leading-5 text-slate-500 dark:text-slate-400">{reviewMode === "APPROVE" ? "Set the approved principal and annual interest rate. The backend calculates and stores the official EMI." : "Provide a clear reason. The customer will receive a notification."}</p></div>
                        {reviewMode === "APPROVE" ? (
                          <>
                            <label className="block text-[10px] font-semibold text-[#17283d] dark:text-slate-200">Approved amount (INR)<input type="number" min="1" max={Number(selected.requestedAmount)} step="0.01" required value={approvedAmount} onChange={(event) => setApprovedAmount(event.target.value)} className="mt-1.5 w-full rounded-lg border border-[#dce2e9] bg-white px-3 py-2.5 text-xs outline-none focus:border-[#c6a15b] dark:border-[#34445a] dark:bg-[#101d2d] dark:text-white" /></label>
                            <label className="block text-[10px] font-semibold text-[#17283d] dark:text-slate-200">Annual interest rate (%)<input type="number" min="0" max="999.99" step="0.01" required value={annualInterestRate} onChange={(event) => setAnnualInterestRate(event.target.value)} placeholder="Enter the approved annual rate" className="mt-1.5 w-full rounded-lg border border-[#dce2e9] bg-white px-3 py-2.5 text-xs outline-none focus:border-[#c6a15b] dark:border-[#34445a] dark:bg-[#101d2d] dark:text-white" /></label>
                            <div className="rounded-lg border border-[#e7ebf0] bg-white p-3 dark:border-[#29384c] dark:bg-[#101d2d]"><p className="text-[9px] font-bold uppercase tracking-wider text-slate-500">Indicative EMI preview</p><p className="mt-1 text-lg font-semibold text-[#17283d] dark:text-white">{emiPreview == null ? "Enter valid terms" : formatMoney(emiPreview)}</p><p className="mt-1 text-[9px] leading-4 text-slate-500">Estimate for review only. The backend calculation is authoritative.</p></div>
                          </>
                        ) : (
                          <label className="block text-[10px] font-semibold text-[#17283d] dark:text-slate-200">Rejection reason<textarea required maxLength={500} rows={3} value={rejectionReason} onChange={(event) => setRejectionReason(event.target.value)} placeholder="Document the reason for declining this application…" className="mt-1.5 w-full rounded-lg border border-[#dce2e9] bg-white px-3 py-2.5 text-xs outline-none focus:border-[#c6a15b] dark:border-[#34445a] dark:bg-[#101d2d] dark:text-white" /><span className="mt-1 block text-right text-[9px] font-normal text-slate-500">{rejectionReason.length}/500</span></label>
                        )}
                        <div className="flex gap-2"><button type="button" onClick={() => setReviewMode(null)} disabled={busy} className="min-h-10 flex-1 rounded-lg border border-[#dce2e9] px-3 text-xs font-semibold text-slate-600 dark:border-[#34445a] dark:text-slate-300">Cancel</button><button type="submit" disabled={busy || (reviewMode === "REJECT" && !rejectionReason.trim())} className="min-h-10 flex-1 rounded-lg bg-[#142b4a] px-3 text-xs font-semibold text-white transition hover:bg-[#203d61] disabled:opacity-50 dark:bg-[#d4b878] dark:text-[#142b4a]">{busy ? "Submitting…" : `Confirm ${reviewMode.toLowerCase()}`}</button></div>
                      </form>
                    )}
                  </div>
                ) : null}

                {selected.status === "APPROVED" ? (
                  <div className="space-y-3 border-t border-[#e7ebf0] pt-4 dark:border-[#29384c]">
                    <div className="flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-200"><BadgeCheck size={15} className="mt-0.5 shrink-0" /><p className="text-[10px] leading-5">This application is approved. Disbursement will credit the linked customer account and generate the repayment schedule.</p></div>
                    {!confirmDisbursement ? (
                      <button type="button" disabled={selected.disbursementAccountStatus !== "ACTIVE" || busy} onClick={() => setConfirmDisbursement(true)} className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 text-xs font-semibold text-white transition hover:bg-[#203d61] disabled:cursor-not-allowed disabled:opacity-40 dark:bg-[#d4b878] dark:text-[#142b4a]"><Banknote size={15} /> Disburse {formatMoney(selected.approvedAmount)}</button>
                    ) : (
                      <div className="space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4 dark:border-amber-900 dark:bg-amber-950/20"><div className="flex items-start gap-2 text-amber-900 dark:text-amber-100"><CircleAlert size={15} className="mt-0.5 shrink-0" /><p className="text-xs font-semibold">Confirm loan disbursement</p></div><p className="text-[10px] leading-5 text-amber-900/80 dark:text-amber-100/80">You are about to credit {formatMoney(selected.approvedAmount)} to account {selected.maskedDisbursementAccountNumber}. This is a financial transaction and cannot be casually reversed.</p><div className="flex gap-2"><button type="button" onClick={() => setConfirmDisbursement(false)} disabled={busy} className="min-h-10 flex-1 rounded-lg border border-amber-300 px-3 text-xs font-semibold text-amber-900 dark:border-amber-800 dark:text-amber-100">Cancel</button><button type="button" onClick={() => void disburseLoan()} disabled={busy || selected.disbursementAccountStatus !== "ACTIVE"} className="min-h-10 flex-1 rounded-lg bg-[#142b4a] px-3 text-xs font-semibold text-white disabled:opacity-50 dark:bg-[#d4b878] dark:text-[#142b4a]">{busy ? "Processing…" : "Confirm disbursement"}</button></div></div>
                    )}
                  </div>
                ) : null}
              </div>
            )}
          </StaffPanel>
          <WorkspaceNotice kind="info">Loan approval and disbursement are separate decisions. The backend validates the requested amount, calculates the official EMI, verifies the employee and destination account, records audit events, notifies the customer and generates the repayment schedule after successful disbursement.</WorkspaceNotice>
        </div>
      </div>
    </div>
  );
}
