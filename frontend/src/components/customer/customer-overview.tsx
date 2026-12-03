"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import type { LucideIcon } from "lucide-react";
import {
  ArrowDownLeft,
  ArrowLeftRight,
  ArrowRight,
  ArrowUpRight,
  Bell,
  Banknote,
  ChevronRight,
  CreditCard,
  FileCheck2,
  Landmark,
  ShieldCheck,
  Wallet,
} from "lucide-react";
import {
  CustomerMetricCard,
  CustomerPanel,
  CustomerStatusPill,
  formatCustomerDate,
  formatCustomerMoney,
} from "@/components/customer/customer-ui";

export type CustomerAccountSummary = {
  id: string;
  accountNumber: string;
  accountType: string;
  balance: number | string;
  status: string;
  currency?: string;
  createdAt?: string;
};

export type CustomerTransactionSummary = {
  transactionId: string;
  transactionType: string;
  fromAccountNumber: string | null;
  toAccountNumber: string | null;
  amount: number | string;
  status: string;
  createdAt: string;
};

export type CustomerLoanSummary = {
  id: string;
  loanType: string;
  requestedAmount: number | string;
  approvedAmount: number | string | null;
  outstandingAmount: number | string;
  emiAmount: number | string;
  status: string;
  purpose: string | null;
};

export type CustomerOverviewProps = {
  firstName: string;
  accounts: CustomerAccountSummary[];
  transactions: CustomerTransactionSummary[];
  loans: CustomerLoanSummary[];
  kycStatus: string;
  pinConfigured: boolean | null;
  pinError: string;
  unreadCount: number | null;
  loading: boolean;
  accountError: string;
  transactionError: string;
  loanError: string;
  kycError: string;
  onNavigate: (section: string) => void;
};

export function CustomerOverview({
  firstName,
  accounts,
  transactions,
  loans,
  kycStatus,
  pinConfigured,
  pinError,
  unreadCount,
  loading,
  accountError,
  transactionError,
  loanError,
  kycError,
  onNavigate,
}: CustomerOverviewProps) {
  const [showBalance, setShowBalance] = useState(false);
  useEffect(() => {
    if (!showBalance) return;
    const timeout = window.setTimeout(() => setShowBalance(false), 20_000);
    return () => window.clearTimeout(timeout);
  }, [showBalance]);
  const activeAccounts = accounts.filter(
    (account) => account.status.toUpperCase() === "ACTIVE",
  );
  const totalBalance = activeAccounts.reduce(
    (sum, account) => sum + Number(account.balance || 0),
    0,
  );
  const fundedLoans = loans.filter((loan) =>
    ["DISBURSED", "ACTIVE", "DEFAULTED"].includes(loan.status.toUpperCase()),
  );
  const outstanding = fundedLoans.reduce(
    (sum, loan) => sum + Number(loan.outstandingAmount || 0),
    0,
  );
  const pendingAccount = accounts.some(
    (account) => account.status.toUpperCase() === "PENDING",
  );
  const verified = kycStatus.toUpperCase() === "VERIFIED";
  const kycAwaitingReview = ["PENDING", "UNDER_REVIEW"].includes(
    kycStatus.toUpperCase(),
  );
  const kycNeedsCorrection = ["REQUIRES_CORRECTION", "REJECTED"].includes(
    kycStatus.toUpperCase(),
  );

  return (
    <div className="space-y-6">
      <section className="portal-hero-card relative overflow-hidden rounded-[24px] px-6 py-7 sm:px-8 sm:py-8">
        <div className="pointer-events-none absolute -right-20 -top-28 h-80 w-80 rounded-full border border-[#d4b878]/15" />
        <div className="pointer-events-none absolute -right-4 -top-12 h-56 w-56 rounded-full border border-[#d4b878]/10" />
        <div className="relative flex flex-col justify-between gap-6 sm:flex-row sm:items-end">
          <div>
            <p className="text-[10px] font-bold tracking-[0.22em] portal-hero-eyebrow text-[#d9c18c]">
              AUREUS PERSONAL BANKING
            </p>
            <h2 className="mt-3 font-serif text-3xl tracking-tight sm:text-[38px]">
              Good to see you, {firstName || "there"}.
            </h2>
            <p className="mt-2 max-w-xl text-sm leading-6 portal-hero-muted text-slate-300">
              Your accounts, everyday banking and financial commitments —
              organised in one secure place.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => onNavigate("transfers")}
              disabled={activeAccounts.length === 0}
              className="inline-flex items-center gap-2 rounded-xl bg-[#d4b878] px-4 py-3 text-xs font-semibold text-[#142b4a] transition hover:bg-[#e5cb91] disabled:cursor-not-allowed disabled:opacity-50"
            >
              <ArrowLeftRight size={15} /> Move money
            </button>
            <button
              type="button"
              onClick={() => onNavigate("accounts")}
              className="inline-flex items-center gap-2 rounded-xl border border-white/20 bg-white/[0.06] px-4 py-3 text-xs font-semibold text-white transition hover:bg-white/10"
            >
              View accounts <ArrowRight size={15} />
            </button>
          </div>
        </div>
      </section>

      {!accountError && activeAccounts.length === 0 && (
        <section className="rounded-2xl border border-[#d8c69f] bg-[#fbf7ed] p-5 dark:border-[#5b4b2d] dark:bg-[#292315] sm:p-6">
          <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-center">
            <div className="flex items-start gap-3">
              <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-[#efe3c8] text-[#8f6b2e] dark:bg-[#493b22] dark:text-[#e5c477]">
                <FileCheck2 size={19} />
              </span>
              <div>
                <p className="text-[10px] font-bold tracking-[0.18em] text-[#9b742d]">
                  ACCOUNT SETUP
                </p>
                <h3 className="mt-1 text-base font-semibold text-[#263a52] dark:text-[#f0dfb6]">
                  {pendingAccount
                    ? "Your account application is under review"
                    : kycAwaitingReview
                      ? "Your identity documents are being reviewed"
                      : verified
                        ? "Your identity is verified — open your account next"
                        : kycNeedsCorrection
                          ? "Your identity submission needs attention"
                          : "Complete identity verification to get started"}
                </h3>
                <p className="mt-1 max-w-2xl text-xs leading-5 text-[#786b52] dark:text-[#c6b991]">
                  {pendingAccount
                    ? "Your application has been received. You can follow its status from My accounts while the bank completes its review."
                    : kycAwaitingReview
                      ? "Your KYC submission has been received. You can check its progress in Identity verification; no further action is needed unless the reviewer requests it."
                      : verified
                        ? "Your KYC is complete. Continue to the Accounts workspace to choose an account type and submit your application."
                        : kycNeedsCorrection
                          ? "Review the KYC feedback available from your bank and submit corrected identity documents in the Identity verification workspace."
                          : "Submit an accepted identity document. Once it is verified, you can apply for a Savings or Current account."}
                </p>
              </div>
            </div>
            <div className="flex shrink-0 flex-wrap gap-2">
              {!verified && (
                <button
                  type="button"
                  onClick={() => onNavigate("kyc")}
                  className="rounded-xl bg-[#142b4a] px-4 py-2.5 text-xs font-semibold text-white hover:bg-[#1d3c60] dark:bg-[#d4b878] dark:text-[#142b4a]"
                >
                  {kycAwaitingReview ? "View KYC status" : "Continue KYC"}
                </button>
              )}
              <button
                type="button"
                onClick={() => onNavigate("accounts")}
                className="rounded-xl border border-[#d4c49f] px-4 py-2.5 text-xs font-semibold text-[#735b30] hover:bg-white/60 dark:border-[#5b4b2d] dark:text-[#e5d3a6]"
              >
                Account applications
              </button>
            </div>
          </div>
          {kycError && (
            <p className="mt-3 text-[11px] text-rose-600 dark:text-rose-300">
              KYC status could not be loaded: {kycError}
            </p>
          )}
        </section>
      )}

      {accounts.length > 0 && pinConfigured !== true && (
        <section className="rounded-2xl border border-[#d8c69f] bg-[#fbf7ed] p-5 dark:border-[#5b4b2d] dark:bg-[#292315] sm:p-6">
          <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
            <div className="flex items-start gap-3">
              <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-[#efe3c8] text-[#8f6b2e] dark:bg-[#493b22] dark:text-[#e5c477]">
                <ShieldCheck size={19} />
              </span>
              <div>
                <p className="text-[10px] font-bold tracking-[0.18em] text-[#9b742d]">
                  TRANSACTION SECURITY
                </p>
                <h3 className="mt-1 text-base font-semibold text-[#263a52] dark:portal-hero-eyebrow text-[#f0dfb6]">
                  {pinConfigured === false
                    ? "Set up your transaction PIN"
                    : "Check your transaction PIN setup"}
                </h3>
                <p className="mt-1 max-w-2xl text-xs leading-5 text-[#786b52] dark:text-[#c6b991]">
                  {pinConfigured === false
                    ? "Your account application is on file. Create your six-digit T-PIN now so it is ready when your account is activated and you begin PIN-protected transactions."
                    : pinError ||
                      "We could not confirm your T-PIN status. Check your security settings before making a PIN-protected transaction."}
                </p>
              </div>
            </div>
            {pinConfigured === false ? (
              <Link
                href="/setup-pin?callbackUrl=%2F"
                className="inline-flex shrink-0 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 py-2.5 text-xs font-semibold text-white transition hover:bg-[#1d3c60] dark:bg-[#d4b878] dark:text-[#142b4a]"
              >
                Set up T-PIN <ArrowRight size={14} />
              </Link>
            ) : (
              <button
                type="button"
                onClick={() => onNavigate("security")}
                className="inline-flex shrink-0 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 py-2.5 text-xs font-semibold text-white transition hover:bg-[#1d3c60] dark:bg-[#d4b878] dark:text-[#142b4a]"
              >
                Review security <ArrowRight size={14} />
              </button>
            )}
          </div>
        </section>
      )}

      <section className="grid gap-4 sm:grid-cols-2 2xl:grid-cols-4">
        <CustomerMetricCard
          label="Total available balance"
          value={
            loading ? (
              "—"
            ) : accountError ? (
              "Unavailable"
            ) : (
              <button
                type="button"
                onClick={() => setShowBalance((visible) => !visible)}
                aria-label={
                  showBalance
                    ? "Hide available balance"
                    : "Reveal available balance"
                }
                aria-live="polite"
                title="Click the amount to show or hide it"
                className="max-w-full truncate text-left decoration-dotted underline-offset-4 hover:underline focus-visible:rounded focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
              >
                {showBalance ? formatCustomerMoney(totalBalance) : "₹ ••••••••"}
              </button>
            )
          }
          detail={`${activeAccounts.length} active ${activeAccounts.length === 1 ? "account" : "accounts"} · Click the amount to reveal it temporarily`}
          icon={Wallet}
          tone="blue"
        />
        <CustomerMetricCard
          label="Accounts"
          value={
            loading
              ? "—"
              : accountError
                ? "Unavailable"
                : String(accounts.length)
          }
          detail={
            accountError
              ? "Account information could not be loaded"
              : `${accounts.filter((account) => account.status.toUpperCase() === "PENDING").length} awaiting review`
          }
          icon={CreditCard}
          tone="gold"
        />
        <CustomerMetricCard
          label="Outstanding loans"
          value={
            loading
              ? "—"
              : loanError
                ? "Unavailable"
                : showBalance
                  ? formatCustomerMoney(outstanding)
                  : "₹ ••••••••"
          }
          detail={
            loanError
              ? "Loan information could not be loaded"
              : `${fundedLoans.length} funded facilities · ${loans.length} total loan records`
          }
          icon={Landmark}
          tone="violet"
        />
        <CustomerMetricCard
          label="Unread updates"
          value={unreadCount === null ? "—" : String(unreadCount)}
          detail={
            unreadCount === null
              ? "Notification status unavailable"
              : unreadCount
                ? "You have updates to review"
                : "You're all caught up"
          }
          icon={Bell}
          tone="green"
        />
      </section>

      <section className="grid gap-5 2xl:grid-cols-[1.35fr_0.85fr]">
        <CustomerPanel
          title="Recent account activity"
          description="The latest transactions recorded across your accounts."
          action={
            <button
              type="button"
              onClick={() => onNavigate("transactions")}
              className="inline-flex items-center gap-1 text-xs font-semibold text-[#9b742d] hover:gap-2"
            >
              View all <ChevronRight size={14} />
            </button>
          }
        >
          {transactionError ? (
            <p className="rounded-xl bg-rose-50 p-3 text-xs text-rose-700 dark:bg-rose-950/30 dark:text-rose-300">
              {transactionError}
            </p>
          ) : loading ? (
            <div className="py-10 text-center text-xs text-muted">
              Loading recent activity…
            </div>
          ) : transactions.length === 0 ? (
            <div className="flex min-h-36 flex-col items-center justify-center rounded-xl border border-dashed border-default px-4 text-center">
              <Banknote size={22} className="text-muted" />
              <p className="mt-3 text-sm font-semibold">No transactions yet</p>
              <p className="mt-1 max-w-sm text-xs leading-5 text-muted">
                Once you make a deposit, withdrawal or transfer, your activity
                will appear here.
              </p>
            </div>
          ) : (
            <div className="divide-y divide-default">
              {transactions.slice(0, 5).map((transaction) => {
                const type = transaction.transactionType.replaceAll("_", " ");
                const incoming = ["DEPOSIT", "LOAN_DISBURSEMENT"].includes(
                  transaction.transactionType.toUpperCase(),
                );
                return (
                  <div
                    key={transaction.transactionId}
                    className="flex items-center gap-3 py-3 first:pt-0 last:pb-0"
                  >
                    <span
                      className={`grid h-9 w-9 shrink-0 place-items-center rounded-xl ${incoming ? "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/30 dark:text-emerald-300" : "bg-[#edf3fa] text-[#557ba7] dark:bg-[#20364f] dark:text-[#a7c5e7]"}`}
                    >
                      {incoming ? (
                        <ArrowDownLeft size={17} />
                      ) : (
                        <ArrowUpRight size={17} />
                      )}
                    </span>
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-xs font-semibold">{type}</p>
                      <p className="mt-1 truncate text-[10px] text-muted">
                        {formatCustomerDate(transaction.createdAt)} · Ref{" "}
                        {transaction.transactionId.slice(0, 8).toUpperCase()}
                      </p>
                    </div>
                    <div className="shrink-0 text-right">
                      <p className="text-xs font-semibold">
                        {formatCustomerMoney(transaction.amount)}
                      </p>
                      <div className="mt-1">
                        <CustomerStatusPill value={transaction.status} />
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </CustomerPanel>

        <CustomerPanel
          title="Your accounts"
          description="A quick view of your current banking relationship."
          action={
            <button
              type="button"
              onClick={() => onNavigate("accounts")}
              className="text-xs font-semibold text-[#9b742d]"
            >
              Manage
            </button>
          }
        >
          {accountError ? (
            <p className="text-xs text-rose-600">{accountError}</p>
          ) : loading ? (
            <div className="py-8 text-center text-xs text-muted">
              Loading accounts…
            </div>
          ) : accounts.length === 0 ? (
            <div className="rounded-xl border border-dashed border-default p-5 text-center">
              <Wallet size={22} className="mx-auto text-muted" />
              <p className="mt-2 text-xs font-semibold">
                No accounts linked yet
              </p>
              <button
                type="button"
                onClick={() => onNavigate(verified ? "accounts" : "kyc")}
                className="mt-3 text-xs font-semibold text-[#9b742d]"
              >
                Continue setup <ArrowRight size={13} className="ml-1 inline" />
              </button>
            </div>
          ) : (
            <div className="space-y-3">
              {accounts.slice(0, 4).map((account) => (
                <div
                  key={account.id}
                  className="flex items-center justify-between gap-3 rounded-xl border border-default p-3"
                >
                  <div className="flex min-w-0 items-center gap-3">
                    <span className="grid h-9 w-9 shrink-0 place-items-center rounded-lg bg-surface-secondary text-accent">
                      <Wallet size={17} />
                    </span>
                    <div className="min-w-0">
                      <p className="text-xs font-semibold">
                        {account.accountType.replaceAll("_", " ")}
                      </p>
                      <p className="mt-1 text-[10px] text-muted">
                        •••• {account.accountNumber.slice(-4)}
                      </p>
                    </div>
                  </div>
                  <div className="shrink-0 text-right">
                    <CustomerStatusPill value={account.status} />
                    <p className="mt-1 text-[11px] font-semibold">
                      {showBalance
                        ? formatCustomerMoney(account.balance)
                        : "₹ ••••••"}
                    </p>
                  </div>
                </div>
              ))}
            </div>
          )}
        </CustomerPanel>
      </section>

      <section className="grid gap-5 lg:grid-cols-2">
        <CustomerPanel
          title="Loan snapshot"
          description="Your current borrowing and repayment position."
          action={
            <button
              type="button"
              onClick={() => onNavigate("loans")}
              className="text-xs font-semibold text-[#9b742d]"
            >
              Open loans
            </button>
          }
        >
          {loanError ? (
            <p className="text-xs text-rose-600">{loanError}</p>
          ) : loans.length === 0 ? (
            <div className="flex items-center gap-3 py-3">
              <span className="grid h-10 w-10 place-items-center rounded-xl bg-surface-secondary text-muted">
                <Landmark size={18} />
              </span>
              <div>
                <p className="text-xs font-semibold">
                  No loan applications yet
                </p>
                <p className="mt-1 text-[10px] text-muted">
                  Your loan requests and repayment details will appear here.
                </p>
              </div>
            </div>
          ) : (
            <div className="space-y-3">
              {loans.slice(0, 3).map((loan) => {
                const funded = ["DISBURSED", "ACTIVE", "DEFAULTED"].includes(
                  loan.status.toUpperCase(),
                );
                const normalizedStatus = loan.status.toUpperCase();
                const outstandingLabel = funded
                  ? showBalance
                    ? formatCustomerMoney(loan.outstandingAmount)
                    : "₹ ••••••"
                  : normalizedStatus === "APPROVED"
                    ? "Awaiting disbursement"
                    : normalizedStatus === "CLOSED"
                      ? "Fully repaid"
                      : normalizedStatus === "REJECTED"
                        ? "Application declined"
                        : "Awaiting approval";
                return (
                  <div
                    key={loan.id}
                    className="flex items-center justify-between gap-3 border-b border-default pb-3 last:border-0 last:pb-0"
                  >
                    <div className="min-w-0">
                      <p className="truncate text-xs font-semibold">
                        {loan.loanType.replaceAll("_", " ")} ·{" "}
                        {loan.purpose || "Loan facility"}
                      </p>
                      <p className="mt-1 text-[10px] text-muted">
                        {funded ? "Outstanding" : "Loan status"}{" "}
                        {outstandingLabel}
                      </p>
                    </div>
                    <CustomerStatusPill value={loan.status} />
                  </div>
                );
              })}
            </div>
          )}
        </CustomerPanel>

        <CustomerPanel
          title="Quick access"
          description="Go straight to a frequently used banking service."
        >
          <div className="grid gap-2 sm:grid-cols-2">
            <QuickAction
              icon={ArrowLeftRight}
              title="Money movement"
              detail="Transfer, deposit or withdraw"
              onClick={() => onNavigate("transfers")}
              disabled={activeAccounts.length === 0}
            />
            <QuickAction
              icon={FileCheck2}
              title="Identity verification"
              detail="Submit or review KYC"
              onClick={() => onNavigate("kyc")}
            />
            <QuickAction
              icon={Bell}
              title="Notifications"
              detail={
                unreadCount === null
                  ? "Review your banking updates"
                  : `${unreadCount} unread updates`
              }
              onClick={() => onNavigate("notifications")}
            />
            <QuickAction
              icon={ShieldCheck}
              title="Security settings"
              detail="Review your transaction PIN"
              onClick={() => onNavigate("security")}
            />
          </div>
        </CustomerPanel>
      </section>

      {accountError && <p className="text-xs text-rose-600">{accountError}</p>}
    </div>
  );
}

function QuickAction({
  icon: Icon,
  title,
  detail,
  onClick,
  disabled = false,
}: {
  icon: LucideIcon;
  title: string;
  detail: string;
  onClick: () => void;
  disabled?: boolean;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      className="group flex min-h-[72px] items-center gap-3 rounded-xl border border-default p-3 text-left transition hover:border-[#c6a15b]/50 hover:bg-surface-secondary disabled:cursor-not-allowed disabled:opacity-45"
    >
      <span className="grid h-9 w-9 shrink-0 place-items-center rounded-lg bg-surface-secondary text-accent">
        <Icon size={17} />
      </span>
      <span className="min-w-0 flex-1">
        <span className="block text-xs font-semibold">{title}</span>
        <span className="mt-1 block text-[10px] text-muted">{detail}</span>
      </span>
      <ChevronRight
        size={14}
        className="shrink-0 text-muted transition group-hover:translate-x-0.5"
      />
    </button>
  );
}
