
"use client";

import { useEffect, useState } from "react";
import {
  BadgeIndianRupee,
  CheckCircle2,
  CircleAlert,
  FileText,
  LoaderCircle,
  Send,
  Wallet,
} from "lucide-react";

type CustomerAccount = {
  id: string;
  accountNumber: string;
  accountType: string;
  balance: number | string;
  status: string;
  currency?: string;
};

type LoanApplicationCardProps = {
  onApplicationSuccess?: () => void;
};

const LOAN_TYPES = [
  { value: "PERSONAL", label: "Personal loan", description: "For personal expenses and planned needs." },
  { value: "HOME", label: "Home loan", description: "For home purchase or housing needs." },
  { value: "VEHICLE", label: "Vehicle loan", description: "For a vehicle purchase." },
  { value: "BUSINESS", label: "Business loan", description: "For business-related requirements." },
] as const;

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

export function LoanApplicationCard({
  onApplicationSuccess,
}: LoanApplicationCardProps) {
  const [accounts, setAccounts] = useState<CustomerAccount[]>([]);
  const [loanType, setLoanType] = useState<string>("PERSONAL");
  const [accountId, setAccountId] = useState("");
  const [requestedAmount, setRequestedAmount] = useState("");
  const [tenureMonths, setTenureMonths] = useState("12");
  const [purpose, setPurpose] = useState("");
  const [loadingAccounts, setLoadingAccounts] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const activeAccounts = accounts.filter(
    (account) => account.status === "ACTIVE",
  );

  useEffect(() => {
    let cancelled = false;

    async function loadAccounts() {
      setLoadingAccounts(true);
      try {
        const response = await fetch("/api/customer/accounts", {
          cache: "no-store",
        });
        const data = await readResponse<CustomerAccount[]>(response);

        if (!cancelled) {
          const active = Array.isArray(data)
            ? data.filter((account) => account.status === "ACTIVE")
            : [];

          setAccounts(active);
          setAccountId((current) =>
            current && active.some((account) => account.id === current)
              ? current
              : active[0]?.id ?? "",
          );
        }
      } catch (loadError) {
        if (!cancelled) {
          setError(
            loadError instanceof Error
              ? loadError.message
              : "Unable to load your accounts.",
          );
        }
      } finally {
        if (!cancelled) setLoadingAccounts(false);
      }
    }

    void loadAccounts();
    return () => {
      cancelled = true;
    };
  }, []);

  async function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setSuccess("");

    const amount = Number(requestedAmount);
    const tenure = Number(tenureMonths);

    if (!accountId) {
      setError("Select an active account for loan disbursement.");
      return;
    }

    if (!Number.isFinite(amount) || amount < 1 || !/^\d+(\.\d{1,2})?$/.test(requestedAmount)) {
      setError("Enter a valid loan amount with no more than two decimal places.");
      return;
    }

    if (!Number.isInteger(tenure) || tenure < 1) {
      setError("Enter a valid tenure of at least one month.");
      return;
    }

    if (purpose.length > 500) {
      setError("Purpose cannot exceed 500 characters.");
      return;
    }

    setSubmitting(true);

    try {
      const response = await fetch("/api/customer/loans", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          loanType,
          accountId,
          requestedAmount: amount,
          tenureMonths: tenure,
          purpose: purpose.trim() || null,
        }),
      });

      await readResponse(response);

      setSuccess("Your loan application has been submitted successfully.");
      setRequestedAmount("");
      setTenureMonths("12");
      setPurpose("");
      onApplicationSuccess?.();
    } catch (submitError) {
      setError(
        submitError instanceof Error
          ? submitError.message
          : "Unable to submit your loan application.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="overflow-hidden rounded-[24px] border border-default bg-surface">
      <div className="border-b border-default px-5 py-5 sm:px-7">
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-accent-soft text-accent">
            <BadgeIndianRupee size={21} />
          </div>
          <div>
            <p className="text-[10px] font-bold tracking-[0.2em] text-accent">
              LENDING SERVICES
            </p>
            <h2 className="mt-1 font-serif text-2xl">Apply for a loan</h2>
          </div>
        </div>
        <p className="mt-3 text-sm leading-6 text-muted">
          Submit a loan request for review. The approved amount, interest rate
          and EMI will be determined during the bank&apos;s review.
        </p>
      </div>

      <form onSubmit={handleSubmit} className="space-y-5 p-5 sm:p-7">
        {error && (
          <div role="alert" className="flex items-start gap-2 rounded-xl border border-red-500/20 bg-red-500/5 p-3 text-sm text-red-600">
            <CircleAlert size={17} className="mt-0.5 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {success && (
          <div role="status" className="flex items-start gap-2 rounded-xl border border-emerald-500/20 bg-emerald-500/5 p-3 text-sm text-emerald-600">
            <CheckCircle2 size={17} className="mt-0.5 shrink-0" />
            <span>{success}</span>
          </div>
        )}

        <div>
          <label htmlFor="loan-type" className="mb-2 block text-xs font-semibold text-muted">
            Loan type
          </label>
          <select
            id="loan-type"
            value={loanType}
            onChange={(event) => setLoanType(event.target.value)}
            className="w-full rounded-xl border border-default bg-surface px-4 py-3 text-sm text-foreground outline-none transition focus:border-accent"
          >
            {LOAN_TYPES.map((type) => (
              <option key={type.value} value={type.value}>
                {type.label}
              </option>
            ))}
          </select>
          <p className="mt-2 text-xs text-muted">
            {LOAN_TYPES.find((type) => type.value === loanType)?.description}
          </p>
        </div>

        <div>
          <label htmlFor="loan-account" className="mb-2 block text-xs font-semibold text-muted">
            Disbursement account
          </label>
          {loadingAccounts ? (
            <div className="flex items-center gap-2 rounded-xl border border-default px-4 py-3 text-sm text-muted">
              <LoaderCircle size={16} className="animate-spin" />
              Loading your accounts...
            </div>
          ) : activeAccounts.length === 0 ? (
            <div className="rounded-xl border border-default bg-surface-secondary p-4 text-sm text-muted">
              <Wallet size={18} className="mb-2 text-accent" />
              You need an active account before applying for a loan.
            </div>
          ) : (
            <select
              id="loan-account"
              value={accountId}
              onChange={(event) => setAccountId(event.target.value)}
              required
              className="w-full rounded-xl border border-default bg-surface px-4 py-3 text-sm text-foreground outline-none transition focus:border-accent"
            >
              {activeAccounts.map((account) => (
                <option key={account.id} value={account.id}>
                  {account.accountType} • {account.accountNumber}
                </option>
              ))}
            </select>
          )}
          <p className="mt-2 text-xs text-muted">
            The selected account will receive the loan amount if the application is approved and disbursed.
          </p>
        </div>

        <div className="grid gap-5 sm:grid-cols-2">
          <div>
            <label htmlFor="loan-amount" className="mb-2 block text-xs font-semibold text-muted">
              Requested amount (INR)
            </label>
            <input
              id="loan-amount"
              type="number"
              min="1"
              step="0.01"
              inputMode="decimal"
              required
              value={requestedAmount}
              onChange={(event) => setRequestedAmount(event.target.value)}
              placeholder="e.g. 250000"
              className="w-full rounded-xl border border-default bg-surface px-4 py-3 text-sm text-foreground outline-none transition focus:border-accent"
            />
          </div>

          <div>
            <label htmlFor="loan-tenure" className="mb-2 block text-xs font-semibold text-muted">
              Tenure (months)
            </label>
            <input
              id="loan-tenure"
              type="number"
              min="1"
              step="1"
              required
              value={tenureMonths}
              onChange={(event) => setTenureMonths(event.target.value)}
              placeholder="e.g. 36"
              className="w-full rounded-xl border border-default bg-surface px-4 py-3 text-sm text-foreground outline-none transition focus:border-accent"
            />
          </div>
        </div>

        <div>
          <label htmlFor="loan-purpose" className="mb-2 block text-xs font-semibold text-muted">
            Purpose <span className="font-normal text-muted">(optional)</span>
          </label>
          <textarea
            id="loan-purpose"
            rows={3}
            maxLength={500}
            value={purpose}
            onChange={(event) => setPurpose(event.target.value)}
            placeholder="Briefly describe why you need the loan..."
            className="w-full resize-y rounded-xl border border-default bg-surface px-4 py-3 text-sm text-foreground outline-none transition focus:border-accent"
          />
          <p className="mt-1 text-right text-[11px] text-muted">
            {purpose.length}/500
          </p>
        </div>

        <div className="rounded-xl border border-[#d2b477]/25 bg-accent-soft p-4">
          <div className="flex items-start gap-2">
            <FileText size={17} className="mt-0.5 shrink-0 text-accent" />
            <p className="text-xs leading-5 text-muted">
              Submitting this form creates a loan application. It does not mean
              the loan is approved. You can track its status in Loan Management.
            </p>
          </div>
        </div>

        <button
          type="submit"
          disabled={submitting || loadingAccounts || activeAccounts.length === 0}
          className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-5 py-3.5 text-sm font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-not-allowed disabled:opacity-50"
        >
          {submitting ? (
            <LoaderCircle size={17} className="animate-spin" />
          ) : (
            <Send size={16} />
          )}
          {submitting ? "Submitting application..." : "Submit loan application"}
        </button>
      </form>
    </section>
  );
}
