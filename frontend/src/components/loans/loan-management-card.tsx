
"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import {
  AlertCircle,
  CheckCircle2,
  ChevronDown,
  CircleAlert,
  Clock3,
  CreditCard,
  Eye,
  EyeOff,
  FileClock,
  LoaderCircle,
  LockKeyhole,
  RefreshCw,
  ShieldCheck,
  Wallet,
  X,
} from "lucide-react";

type Loan = {
  id: string;
  loanType: string;
  requestedAmount: number | string;
  approvedAmount: number | string | null;
  annualInterestRate: number | string | null;
  tenureMonths: number;
  emiAmount: number | string | null;
  outstandingAmount: number | string;
  status: string;
  purpose: string | null;
  rejectionReason: string | null;
  appliedAt: string | null;
  reviewedAt: string | null;
  disbursedAt: string | null;
};

type CustomerAccount = {
  id: string;
  accountNumber: string;
  accountType: string;
  balance: number | string;
  status: string;
};

type RepaymentSchedule = {
  scheduleId: string;
  loanId: string;
  emiNumber: number;
  dueDate: string;
  scheduledEmi: number | string;
  principalDue: number | string;
  interestDue: number | string;
  status: string;
  paidAt: string | null;
};

type LoanRepayment = {
  id: string;
  loanId: string;
  transactionId: string;
  amount: number | string;
  principalPaid: number | string;
  interestPaid: number | string;
  lateFeePaid: number | string;
  outstandingBalance: number | string;
  repaymentDate: string;
};

type LatePaymentCharge = {
  id: string;
  loanId: string;
  repaymentScheduleId: string;
  emiNumber: number;
  chargePercentage: number | string;
  amount: number | string;
  status: string;
  assessedAt: string;
  paidAt: string | null;
};

type ResourceTab = "schedule" | "repayments" | "charges";

function money(value: number | string | null | undefined) {
  const amount = Number(value ?? 0);
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 2,
  }).format(Number.isFinite(amount) ? amount : 0);
}

function dateLabel(value: string | null | undefined) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return date.toLocaleDateString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
}

function dateTimeLabel(value: string | null | undefined) {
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

function statusStyle(status: string) {
  switch (status) {
    case "ACTIVE":
    case "DISBURSED":
    case "CLOSED":
    case "PAID":
      return "border-emerald-500/20 bg-emerald-500/8 text-emerald-600";
    case "REJECTED":
    case "DEFAULTED":
    case "OVERDUE":
      return "border-red-500/20 bg-red-500/8 text-red-600";
    case "APPROVED":
    case "UNDER_REVIEW":
    case "APPLIED":
    case "PENDING":
      return "border-amber-500/20 bg-amber-500/8 text-amber-700 dark:text-amber-300";
    default:
      return "border-default bg-surface-secondary text-muted";
  }
}

async function readResponse<T>(response: Response): Promise<T> {
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(
      typeof data?.message === "string"
        ? data.message
        : "The request could not be completed. Please try again.",
    );
  }
  return data as T;
}

export function LoanManagementCard({
  refreshToken = 0,
  onRepaymentSuccess,
  initialLoanId,
}: {
  refreshToken?: number;
  onRepaymentSuccess?: () => void;
  initialLoanId?: string;
}) {
  const router = useRouter();
  const [loans, setLoans] = useState<Loan[]>([]);
  const [accounts, setAccounts] = useState<CustomerAccount[]>([]);
  const [selectedLoanId, setSelectedLoanId] = useState(initialLoanId ?? "");
  const [selectedTab, setSelectedTab] = useState<ResourceTab>("schedule");

  const [schedule, setSchedule] = useState<RepaymentSchedule[]>([]);
  const [repayments, setRepayments] = useState<LoanRepayment[]>([]);
  const [charges, setCharges] = useState<LatePaymentCharge[]>([]);

  const [loadingLoans, setLoadingLoans] = useState(true);
  const [loadingResource, setLoadingResource] = useState(false);
  const [resourceError, setResourceError] = useState("");
  const [pageError, setPageError] = useState("");

  const [repaymentOpen, setRepaymentOpen] = useState(false);
  const [checkingPinStatus, setCheckingPinStatus] = useState(false);
  const [repaymentMode, setRepaymentMode] = useState<"EMI" | "FORECLOSURE">("EMI");
  const [repaymentAccountId, setRepaymentAccountId] = useState("");
  const [transactionPin, setTransactionPin] = useState("");
  const [showPin, setShowPin] = useState(false);
  const [submittingRepayment, setSubmittingRepayment] = useState(false);
  const [repaymentError, setRepaymentError] = useState("");
  const [repaymentSuccess, setRepaymentSuccess] = useState("");

  const idempotencyKeyRef = useRef<string | null>(null);

  const selectedLoan = loans.find((loan) => loan.id === selectedLoanId) ?? null;
  const activeAccounts = accounts.filter((account) => account.status === "ACTIVE");

  const loadLoans = useCallback(async () => {
    setPageError("");
    try {
      const response = await fetch("/api/customer/loans", {
        cache: "no-store",
      });
      const data = await readResponse<Loan[]>(response);
      const result = Array.isArray(data) ? data : [];
      setLoans(result);
      setSelectedLoanId((current) =>
        current && result.some((loan) => loan.id === current)
          ? current
          : result[0]?.id ?? "",
      );
    } catch (error) {
      setPageError(
        error instanceof Error ? error.message : "Unable to load your loans.",
      );
    } finally {
      setLoadingLoans(false);
    }
  }, []);

  const loadAccounts = useCallback(async () => {
    try {
      const response = await fetch("/api/customer/accounts", {
        cache: "no-store",
      });
      const data = await readResponse<CustomerAccount[]>(response);
      const result = Array.isArray(data) ? data : [];
      const active = result.filter((account) => account.status === "ACTIVE");
      setAccounts(active);
      setRepaymentAccountId((current) =>
        current && active.some((account) => account.id === current)
          ? current
          : active[0]?.id ?? "",
      );
    } catch (error) {
      setPageError(
        error instanceof Error ? error.message : "Unable to load your accounts.",
      );
    }
  }, []);

  const loadResource = useCallback(async (loanId: string, tab: ResourceTab) => {
    setLoadingResource(true);
    setResourceError("");

    try {
      const resource = tab === "charges" ? "late-payment-charges" : tab;
      const response = await fetch(
        `/api/customer/loans/${encodeURIComponent(loanId)}/${resource}`,
        { cache: "no-store" },
      );

      if (tab === "schedule") {
        const data = await readResponse<RepaymentSchedule[]>(response);
        setSchedule(Array.isArray(data) ? data : []);
      } else if (tab === "repayments") {
        const data = await readResponse<LoanRepayment[]>(response);
        setRepayments(Array.isArray(data) ? data : []);
      } else {
        const data = await readResponse<LatePaymentCharge[]>(response);
        setCharges(Array.isArray(data) ? data : []);
      }
    } catch (error) {
      setResourceError(
        error instanceof Error
          ? error.message
          : "Unable to load this loan information.",
      );
    } finally {
      setLoadingResource(false);
    }
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void loadLoans();
      void loadAccounts();
    }, 0);

    return () => window.clearTimeout(timer);
  }, [loadLoans, loadAccounts, refreshToken]);

  useEffect(() => {
    if (!selectedLoanId) return;

    const timer = window.setTimeout(() => {
      void loadResource(selectedLoanId, selectedTab);
    }, 0);

    return () => window.clearTimeout(timer);
  }, [selectedLoanId, selectedTab, loadResource]);

  async function openRepayment(mode: "EMI" | "FORECLOSURE") {
    if (checkingPinStatus) return;
    setCheckingPinStatus(true);
    setRepaymentError("");
    setRepaymentSuccess("");

    try {
      const response = await fetch("/api/pin/status", { cache: "no-store" });
      const status = await response.json().catch(() => null);

      if (!response.ok || typeof status?.configured !== "boolean") {
        throw new Error(
          typeof status?.message === "string"
            ? status.message
            : "Unable to verify your transaction PIN status.",
        );
      }

      if (!status.configured) {
        const callbackUrl = selectedLoan
          ? `/?section=loans&loanId=${encodeURIComponent(selectedLoan.id)}`
          : "/?section=loans";
        router.push(`/setup-pin?callbackUrl=${encodeURIComponent(callbackUrl)}`);
        return;
      }

      if (status.locked === true) {
        setRepaymentError(
          "Your transaction PIN is temporarily locked. Contact Bank Staff for assistance before making a repayment.",
        );
        return;
      }

      setRepaymentMode(mode);
      setTransactionPin("");
      setShowPin(false);
      idempotencyKeyRef.current = null;
      setRepaymentOpen(true);
    } catch (error) {
      setRepaymentError(
        error instanceof Error
          ? error.message
          : "Unable to verify your transaction PIN status.",
      );
    } finally {
      setCheckingPinStatus(false);
    }
  }

  async function submitRepayment(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setRepaymentError("");
    setRepaymentSuccess("");

    if (!selectedLoan) {
      setRepaymentError("Select a loan first.");
      return;
    }

    if (!repaymentAccountId) {
      setRepaymentError("Select an active account for repayment.");
      return;
    }

    if (!/^[0-9]{6}$/.test(transactionPin)) {
      setRepaymentError("Enter your six-digit transaction PIN.");
      return;
    }

    if (!idempotencyKeyRef.current) {
      idempotencyKeyRef.current = crypto.randomUUID();
    }

    setSubmittingRepayment(true);

    try {
      const response = await fetch("/api/customer/loans/repayments", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Idempotency-Key": idempotencyKeyRef.current,
        },
        body: JSON.stringify({
          loanId: selectedLoan.id,
          accountId: repaymentAccountId,
          repaymentMode,
          transactionPin,
        }),
      });

      await readResponse(response);

      setRepaymentSuccess(
        repaymentMode === "FORECLOSURE"
          ? "Your foreclosure repayment request was processed successfully."
          : "Your EMI repayment was processed successfully.",
      );
      setTransactionPin("");
      idempotencyKeyRef.current = null;

      await Promise.all([
        loadLoans(),
        loadResource(selectedLoan.id, selectedTab),
      ]);
      onRepaymentSuccess?.();
    } catch (error) {
      setRepaymentError(
        error instanceof Error
          ? error.message
          : "Unable to process the repayment.",
      );
    } finally {
      setSubmittingRepayment(false);
    }
  }

  const canRepay =
    selectedLoan !== null &&
    ["DISBURSED", "ACTIVE"].includes(selectedLoan.status) &&
    Number(selectedLoan.outstandingAmount) > 0 &&
    activeAccounts.length > 0;

  return (
    <section className="overflow-hidden rounded-[24px] border border-default bg-surface">
      <div className="flex flex-col justify-between gap-4 border-b border-default px-5 py-5 sm:flex-row sm:items-center sm:px-7">
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-accent-soft text-accent">
            <FileClock size={21} />
          </div>
          <div>
            <p className="text-[10px] font-bold tracking-[0.2em] text-accent">
              YOUR LENDING PORTFOLIO
            </p>
            <h2 className="mt-1 font-serif text-2xl">Loan management</h2>
          </div>
        </div>

        <button
          type="button"
          onClick={() => {
            void loadLoans();
            void loadAccounts();
          }}
          disabled={loadingLoans}
          className="inline-flex items-center justify-center gap-2 rounded-xl border border-default px-4 py-2.5 text-xs font-semibold text-muted transition hover:bg-surface-secondary disabled:opacity-50"
        >
          <RefreshCw size={14} className={loadingLoans ? "animate-spin" : ""} />
          Refresh
        </button>
      </div>

      <div className="p-5 sm:p-7">
        {pageError && (
          <div role="alert" className="mb-5 flex items-start gap-2 rounded-xl border border-red-500/20 bg-red-500/5 p-3 text-sm text-red-600">
            <AlertCircle size={17} className="mt-0.5 shrink-0" />
            {pageError}
          </div>
        )}

        {loadingLoans ? (
          <div className="flex items-center justify-center gap-2 py-14 text-sm text-muted">
            <LoaderCircle size={18} className="animate-spin" />
            Loading your loan portfolio...
          </div>
        ) : loans.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-default bg-surface-secondary px-5 py-10 text-center">
            <CreditCard size={28} className="mx-auto text-accent" />
            <h3 className="mt-4 font-serif text-xl">No loan applications yet</h3>
            <p className="mx-auto mt-2 max-w-md text-sm leading-6 text-muted">
              Your submitted loan applications and repayment details will appear here.
            </p>
          </div>
        ) : (
          <>
            <div>
              <label htmlFor="managed-loan" className="mb-2 block text-xs font-semibold text-muted">
                Select a loan application
              </label>
              <div className="relative">
                <select
                  id="managed-loan"
                  value={selectedLoanId}
                  onChange={(event) => {
                    const nextLoanId = event.target.value;
                    setSelectedLoanId(nextLoanId);
                    setRepaymentSuccess("");
                    window.history.replaceState(
                      null,
                      "",
                      `/?section=loans&loanId=${encodeURIComponent(nextLoanId)}`,
                    );
                  }}
                  className="w-full appearance-none rounded-xl border border-default bg-surface px-4 py-3 pr-10 text-sm text-foreground outline-none transition focus:border-accent"
                >
                  {loans.map((loan) => (
                    <option key={loan.id} value={loan.id}>
                      {loan.loanType} loan • {money(loan.requestedAmount)} • {loan.status}
                    </option>
                  ))}
                </select>
                <ChevronDown size={16} className="pointer-events-none absolute right-4 top-1/2 -translate-y-1/2 text-muted" />
              </div>
            </div>

            {selectedLoan && (
              <>
                <div className="mt-5 rounded-2xl border border-default bg-surface-secondary p-5">
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div>
                      <p className="text-[10px] font-bold tracking-[0.18em] text-muted">
                        {selectedLoan.loanType} LOAN
                      </p>
                      <p className="mt-2 font-serif text-2xl">
                        {money(selectedLoan.approvedAmount ?? selectedLoan.requestedAmount)}
                      </p>
                      <p className="mt-1 text-xs text-muted">
                        {selectedLoan.approvedAmount === null
                          ? "Requested amount"
                          : "Approved amount"}
                      </p>
                    </div>
                    <span className={`rounded-full border px-3 py-1.5 text-[10px] font-bold tracking-wide ${statusStyle(selectedLoan.status)}`}>
                      {selectedLoan.status.replaceAll("_", " ")}
                    </span>
                  </div>

                  <div className="mt-5 grid grid-cols-2 gap-4 border-t border-default pt-4 sm:grid-cols-4">
                    <div>
                      <p className="text-[10px] text-muted">Outstanding</p>
                      <p className="mt-1 text-sm font-semibold">{money(selectedLoan.outstandingAmount)}</p>
                    </div>
                    <div>
                      <p className="text-[10px] text-muted">Monthly EMI</p>
                      <p className="mt-1 text-sm font-semibold">
                        {selectedLoan.emiAmount == null ? "—" : money(selectedLoan.emiAmount)}
                      </p>
                    </div>
                    <div>
                      <p className="text-[10px] text-muted">Interest rate</p>
                      <p className="mt-1 text-sm font-semibold">
                        {selectedLoan.annualInterestRate == null
                          ? "—"
                          : `${selectedLoan.annualInterestRate}%`}
                      </p>
                    </div>
                    <div>
                      <p className="text-[10px] text-muted">Tenure</p>
                      <p className="mt-1 text-sm font-semibold">
                        {selectedLoan.tenureMonths} months
                      </p>
                    </div>
                  </div>

                  <div className="mt-4 grid gap-3 border-t border-default pt-4 text-xs text-muted sm:grid-cols-2">
                    <p>Applied: <span className="font-medium text-foreground">{dateLabel(selectedLoan.appliedAt)}</span></p>
                    <p>Disbursed: <span className="font-medium text-foreground">{dateLabel(selectedLoan.disbursedAt)}</span></p>
                  </div>

                  {selectedLoan.status === "REJECTED" && selectedLoan.rejectionReason && (
                    <div className="mt-4 rounded-xl border border-red-500/20 bg-red-500/5 p-3 text-xs leading-5 text-red-600">
                      <strong>Reason:</strong> {selectedLoan.rejectionReason}
                    </div>
                  )}

                  {selectedLoan.purpose && (
                    <p className="mt-4 border-t border-default pt-4 text-xs leading-5 text-muted">
                      <strong className="text-foreground">Purpose:</strong> {selectedLoan.purpose}
                    </p>
                  )}
                </div>

                {canRepay && (
                  <div className="mt-5 grid gap-3 sm:grid-cols-2">
                    <button
                      type="button"
                      onClick={() => void openRepayment("EMI")}
                      disabled={checkingPinStatus}
                      className="flex items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 py-3 text-sm font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-wait disabled:opacity-60"
                    >
                      {checkingPinStatus ? <LoaderCircle size={16} className="animate-spin" /> : <Wallet size={16} />}
                      {checkingPinStatus ? "Checking T-PIN…" : "Pay EMI"}
                    </button>
                    <button
                      type="button"
                      onClick={() => void openRepayment("FORECLOSURE")}
                      disabled={checkingPinStatus}
                      className="flex items-center justify-center gap-2 rounded-xl border border-[#d2b477]/50 bg-accent-soft px-4 py-3 text-sm font-semibold text-foreground transition hover:border-accent disabled:cursor-wait disabled:opacity-60"
                    >
                      <ShieldCheck size={16} />
                      Foreclose loan
                    </button>
                  </div>
                )}

                {["APPLIED", "UNDER_REVIEW", "APPROVED"].includes(selectedLoan.status) && (
                  <div className="mt-4 flex items-start gap-2 rounded-xl border border-amber-500/20 bg-amber-500/5 p-3 text-xs leading-5 text-muted">
                    <Clock3 size={16} className="mt-0.5 shrink-0 text-amber-600" />
                    Your application is being processed or is awaiting disbursement. Repayment options become available after the loan is disbursed.
                  </div>
                )}

                {selectedLoan.status === "DEFAULTED" && (
                  <div className="mt-4 flex items-start gap-2 rounded-xl border border-red-500/20 bg-red-500/5 p-3 text-xs leading-5 text-red-600">
                    <CircleAlert size={16} className="mt-0.5 shrink-0" />
                    This loan is marked as defaulted. Contact the bank to discuss the available recovery process.
                  </div>
                )}

                <div className="mt-7 border-t border-default pt-6">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <h3 className="font-serif text-xl">Loan activity</h3>
                    <div className="flex flex-wrap gap-2">
                      {([
                        ["schedule", "Schedule"],
                        ["repayments", "Payments"],
                        ["charges", "Late charges"],
                      ] as [ResourceTab, string][]).map(([tab, label]) => (
                        <button
                          key={tab}
                          type="button"
                          onClick={() => setSelectedTab(tab)}
                          className={`rounded-lg px-3 py-2 text-xs font-semibold transition ${
                            selectedTab === tab
                              ? "bg-[#142b4a] text-white"
                              : "border border-default text-muted hover:bg-surface-secondary"
                          }`}
                        >
                          {label}
                        </button>
                      ))}
                    </div>
                  </div>

                  {resourceError && (
                    <div role="alert" className="mt-4 rounded-xl border border-red-500/20 bg-red-500/5 p-3 text-xs text-red-600">
                      {resourceError}
                    </div>
                  )}

                  {loadingResource ? (
                    <div className="flex items-center justify-center gap-2 py-10 text-sm text-muted">
                      <LoaderCircle size={17} className="animate-spin" />
                      Loading loan activity...
                    </div>
                  ) : (
                    <div className="mt-4 overflow-x-auto">
                      {selectedTab === "schedule" && (
                        schedule.length === 0 ? (
                          <p className="py-8 text-center text-sm text-muted">
                            No repayment schedule is available for this loan yet.
                          </p>
                        ) : (
                          <table className="w-full min-w-[620px] text-left text-xs">
                            <thead>
                              <tr className="border-b border-default text-muted">
                                <th className="px-3 py-3 font-semibold">EMI</th>
                                <th className="px-3 py-3 font-semibold">Due date</th>
                                <th className="px-3 py-3 font-semibold">EMI amount</th>
                                <th className="px-3 py-3 font-semibold">Principal</th>
                                <th className="px-3 py-3 font-semibold">Interest</th>
                                <th className="px-3 py-3 font-semibold">Status</th>
                              </tr>
                            </thead>
                            <tbody>
                              {schedule.map((item) => (
                                <tr key={item.scheduleId} className="border-b border-default last:border-0">
                                  <td className="px-3 py-3 font-semibold">{item.emiNumber}</td>
                                  <td className="px-3 py-3">{dateLabel(item.dueDate)}</td>
                                  <td className="px-3 py-3">{money(item.scheduledEmi)}</td>
                                  <td className="px-3 py-3">{money(item.principalDue)}</td>
                                  <td className="px-3 py-3">{money(item.interestDue)}</td>
                                  <td className="px-3 py-3">
                                    <span className={`rounded-full border px-2 py-1 text-[10px] font-semibold ${statusStyle(item.status)}`}>
                                      {item.status.replaceAll("_", " ")}
                                    </span>
                                  </td>
                                </tr>
                              ))}
                            </tbody>
                          </table>
                        )
                      )}

                      {selectedTab === "repayments" && (
                        repayments.length === 0 ? (
                          <p className="py-8 text-center text-sm text-muted">
                            No repayments have been recorded for this loan yet.
                          </p>
                        ) : (
                          <table className="w-full min-w-[620px] text-left text-xs">
                            <thead>
                              <tr className="border-b border-default text-muted">
                                <th className="px-3 py-3 font-semibold">Date</th>
                                <th className="px-3 py-3 font-semibold">Amount</th>
                                <th className="px-3 py-3 font-semibold">Principal</th>
                                <th className="px-3 py-3 font-semibold">Interest</th>
                                <th className="px-3 py-3 font-semibold">Late fee</th>
                                <th className="px-3 py-3 font-semibold">Outstanding</th>
                              </tr>
                            </thead>
                            <tbody>
                              {repayments.map((item) => (
                                <tr key={item.id} className="border-b border-default last:border-0">
                                  <td className="px-3 py-3">{dateTimeLabel(item.repaymentDate)}</td>
                                  <td className="px-3 py-3 font-semibold">{money(item.amount)}</td>
                                  <td className="px-3 py-3">{money(item.principalPaid)}</td>
                                  <td className="px-3 py-3">{money(item.interestPaid)}</td>
                                  <td className="px-3 py-3">{money(item.lateFeePaid)}</td>
                                  <td className="px-3 py-3">{money(item.outstandingBalance)}</td>
                                </tr>
                              ))}
                            </tbody>
                          </table>
                        )
                      )}

                      {selectedTab === "charges" && (
                        charges.length === 0 ? (
                          <p className="py-8 text-center text-sm text-muted">
                            No late-payment charges are recorded for this loan.
                          </p>
                        ) : (
                          <table className="w-full min-w-[520px] text-left text-xs">
                            <thead>
                              <tr className="border-b border-default text-muted">
                                <th className="px-3 py-3 font-semibold">EMI</th>
                                <th className="px-3 py-3 font-semibold">Assessed</th>
                                <th className="px-3 py-3 font-semibold">Rate</th>
                                <th className="px-3 py-3 font-semibold">Amount</th>
                                <th className="px-3 py-3 font-semibold">Status</th>
                              </tr>
                            </thead>
                            <tbody>
                              {charges.map((item) => (
                                <tr key={item.id} className="border-b border-default last:border-0">
                                  <td className="px-3 py-3">{item.emiNumber}</td>
                                  <td className="px-3 py-3">{dateLabel(item.assessedAt)}</td>
                                  <td className="px-3 py-3">{item.chargePercentage}%</td>
                                  <td className="px-3 py-3 font-semibold">{money(item.amount)}</td>
                                  <td className="px-3 py-3">
                                    <span className={`rounded-full border px-2 py-1 text-[10px] font-semibold ${statusStyle(item.status)}`}>
                                      {item.status.replaceAll("_", " ")}
                                    </span>
                                  </td>
                                </tr>
                              ))}
                            </tbody>
                          </table>
                        )
                      )}
                    </div>
                  )}
                </div>
              </>
            )}
          </>
        )}
      </div>

      {repaymentOpen && selectedLoan && (
        <div
          className="fixed inset-0 z-[110] flex items-center justify-center bg-[#081426]/65 p-4 backdrop-blur-sm"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget && !submittingRepayment) {
              setRepaymentOpen(false);
            }
          }}
        >
          <section
            role="dialog"
            aria-modal="true"
            aria-labelledby="loan-repayment-title"
            className="max-h-[90vh] w-full max-w-[470px] overflow-y-auto rounded-[24px] border border-default bg-surface shadow-2xl"
          >
            <div className="flex items-start justify-between gap-4 border-b border-default p-5 sm:p-6">
              <div>
                <p className="text-[10px] font-bold tracking-[0.2em] text-accent">
                  SECURE LOAN PAYMENT
                </p>
                <h3 id="loan-repayment-title" className="mt-2 font-serif text-2xl">
                  {repaymentMode === "EMI" ? "Pay your EMI" : "Foreclose loan"}
                </h3>
                <p className="mt-1 text-xs text-muted">
                  {selectedLoan.loanType} loan
                </p>
              </div>
              <button
                type="button"
                disabled={submittingRepayment}
                onClick={() => setRepaymentOpen(false)}
                aria-label="Close repayment dialog"
                className="rounded-full p-2 text-muted transition hover:bg-surface-secondary disabled:opacity-40"
              >
                <X size={18} />
              </button>
            </div>

            <form onSubmit={submitRepayment} className="space-y-5 p-5 sm:p-6">
              {repaymentError && (
                <div role="alert" className="flex items-start gap-2 rounded-xl border border-red-500/20 bg-red-500/5 p-3 text-sm text-red-600">
                  <AlertCircle size={17} className="mt-0.5 shrink-0" />
                  {repaymentError}
                </div>
              )}

              {repaymentSuccess && (
                <div role="status" className="flex items-start gap-2 rounded-xl border border-emerald-500/20 bg-emerald-500/5 p-3 text-sm text-emerald-600">
                  <CheckCircle2 size={17} className="mt-0.5 shrink-0" />
                  {repaymentSuccess}
                </div>
              )}

              <div className="rounded-xl border border-default bg-surface-secondary p-4">
                <p className="text-xs text-muted">
                  {repaymentMode === "EMI" ? "Scheduled EMI" : "Current outstanding balance"}
                </p>
                <p className="mt-1 font-serif text-2xl">
                  {repaymentMode === "EMI"
                    ? money(selectedLoan.emiAmount)
                    : money(selectedLoan.outstandingAmount)}
                </p>
                {repaymentMode === "FORECLOSURE" && (
                  <p className="mt-2 text-[11px] leading-5 text-muted">
                    This is the displayed outstanding balance, not a final settlement quotation. The backend determines the actual foreclosure amount when processing the request.
                  </p>
                )}
              </div>

              <div>
                <label htmlFor="repayment-account" className="mb-2 block text-xs font-semibold text-muted">
                  Pay from account
                </label>
                {activeAccounts.length === 0 ? (
                  <p className="rounded-xl border border-default p-3 text-sm text-muted">
                    No active account is available for repayment.
                  </p>
                ) : (
                  <select
                    id="repayment-account"
                    required
                    value={repaymentAccountId}
                    onChange={(event) => setRepaymentAccountId(event.target.value)}
                    className="w-full rounded-xl border border-default bg-surface px-4 py-3 text-sm text-foreground outline-none focus:border-accent"
                  >
                    {activeAccounts.map((account) => (
                      <option key={account.id} value={account.id}>
                        {account.accountType} • {account.accountNumber} • {money(account.balance)}
                      </option>
                    ))}
                  </select>
                )}
              </div>

              <div>
                <label htmlFor="loan-transaction-pin" className="mb-2 block text-xs font-semibold text-muted">
                  Six-digit transaction PIN
                </label>
                <div className="relative">
                  <input
                    id="loan-transaction-pin"
                    type={showPin ? "text" : "password"}
                    inputMode="numeric"
                    autoComplete="off"
                    maxLength={6}
                    pattern="[0-9]{6}"
                    required
                    value={transactionPin}
                    onChange={(event) => {
                      setTransactionPin(event.target.value.replace(/\D/g, "").slice(0, 6));
                      idempotencyKeyRef.current = null;
                    }}
                    placeholder="Enter your transaction PIN"
                    className="w-full rounded-xl border border-default bg-surface px-4 py-3 pr-12 text-sm tracking-[0.25em] text-foreground outline-none focus:border-accent"
                  />
                  <button
                    type="button"
                    onClick={() => setShowPin((value) => !value)}
                    aria-label={showPin ? "Hide PIN" : "Show PIN"}
                    className="absolute right-3 top-1/2 -translate-y-1/2 rounded-lg p-1.5 text-muted hover:bg-surface-secondary"
                  >
                    {showPin ? <EyeOff size={17} /> : <Eye size={17} />}
                  </button>
                </div>
              </div>

              <div className="flex items-start gap-2 rounded-xl border border-[#d2b477]/25 bg-accent-soft p-3">
                <LockKeyhole size={16} className="mt-0.5 shrink-0 text-accent" />
                <p className="text-[11px] leading-5 text-muted">
                  Your PIN is sent securely to the authenticated backend for validation. It is not stored by this page.
                </p>
              </div>

              <button
                type="submit"
                disabled={
                  submittingRepayment ||
                  activeAccounts.length === 0 ||
                  transactionPin.length !== 6 ||
                  !repaymentAccountId ||
                  Boolean(repaymentSuccess)
                }
                className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-5 py-3.5 text-sm font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-not-allowed disabled:opacity-50"
              >
                {submittingRepayment ? (
                  <LoaderCircle size={17} className="animate-spin" />
                ) : (
                  <CheckCircle2 size={16} />
                )}
                {submittingRepayment
                  ? "Processing repayment..."
                  : repaymentMode === "EMI"
                    ? "Confirm EMI payment"
                    : "Confirm foreclosure"}
              </button>
            </form>
          </section>
        </div>
      )}
    </section>
  );
}
