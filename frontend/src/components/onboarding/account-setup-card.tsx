"use client";

import { useCallback, useEffect, useState } from "react";
import {
  CheckCircle2,
  CreditCard,
  LoaderCircle,
  LockKeyhole,
  Plus,
  ShieldCheck,
  Wallet,
} from "lucide-react";

type AccountType = "SAVINGS" | "CURRENT";

type CustomerAccount = {
  id: string;
  customerId: string;
  accountNumber: string;
  accountType: AccountType;
  balance: number | string;
  status: string;
  currency: string;
  createdAt: string;
};

type KycSubmission = {
  id: string;
  status: string;
  submittedAt: string;
  updatedAt: string;
};

async function readApiResponse(response: Response) {
  const result = await response.json().catch(() => null);

  if (!response.ok) {
    throw new Error(
      typeof result?.message === "string"
        ? result.message
        : "The request could not be completed. Please try again.",
    );
  }

  return result;
}

function formatDate(value?: string) {
  if (!value) return "Date unavailable";

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return "Date unavailable";
  }

  return date.toLocaleDateString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
}

function accountStatusClass(status: string) {
  switch (status.toUpperCase()) {
    case "ACTIVE":
      return "bg-emerald-500/10 text-emerald-600";

    case "PENDING":
      return "bg-amber-500/10 text-amber-700 dark:text-amber-400";

    case "REJECTED":
    case "CLOSED":
    case "SUSPENDED":
      return "bg-red-500/10 text-red-600";

    default:
      return "bg-surface-secondary text-muted";
  }
}

export function AccountSetupCard({
  onApplicationSuccess,
}: {
  onApplicationSuccess?: () => void;
}) {
  const [accounts, setAccounts] = useState<CustomerAccount[]>([]);
  const [kycVerified, setKycVerified] = useState(false);
  const [kycStatus, setKycStatus] = useState("");
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");
  const [accountType, setAccountType] = useState<AccountType>("SAVINGS");

  const loadAccountSetup = useCallback(async () => {
    setLoadError("");

    try {
      const [accountResponse, kycResponse] = await Promise.all([
        fetch("/api/customer/accounts", {
          method: "GET",
          cache: "no-store",
        }),
        fetch("/api/customer/kyc", {
          method: "GET",
          cache: "no-store",
        }),
      ]);

      const [accountData, kycData] = await Promise.all([
        readApiResponse(accountResponse),
        readApiResponse(kycResponse),
      ]);

      if (!Array.isArray(accountData)) {
        throw new Error("The account service returned an unexpected response.");
      }

      if (!Array.isArray(kycData)) {
        throw new Error("The KYC service returned an unexpected response.");
      }

      const orderedSubmissions = [...(kycData as KycSubmission[])].sort(
        (a, b) => {
          const first = new Date(a?.submittedAt ?? 0).getTime();
          const second = new Date(b?.submittedAt ?? 0).getTime();

          return second - first;
        },
      );

      const latestStatus =
        orderedSubmissions[0]?.status?.toUpperCase() ?? "";

      setAccounts(accountData as CustomerAccount[]);
      setKycStatus(latestStatus);
      setKycVerified(latestStatus === "VERIFIED");
    } catch (error) {
      setLoadError(
        error instanceof Error
          ? error.message
          : "Unable to retrieve your account setup information.",
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void loadAccountSetup();
    }, 0);

    return () => window.clearTimeout(timer);
  }, [loadAccountSetup]);

  async function handleApply() {
    setSubmitError("");
    setSuccessMessage("");

    if (!kycVerified) {
      setSubmitError(
        "Your latest KYC submission must be verified before you can apply for an account.",
      );
      return;
    }

    setSubmitting(true);

    try {
      const response = await fetch("/api/customer/accounts", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ accountType }),
      });

      await readApiResponse(response);

      setSuccessMessage(
        "Your account application has been submitted and is awaiting review.",
      );

      await loadAccountSetup();
      onApplicationSuccess?.();
    } catch (error) {
      setSubmitError(
        error instanceof Error
          ? error.message
          : "Unable to submit your account application. Please try again.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  const canApply = kycVerified && !submitting;

  return (
    <section className="overflow-hidden rounded-[24px] border border-default bg-surface shadow-sm">
      <div className="flex flex-col gap-4 border-b border-default px-5 py-5 sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-accent-soft text-accent">
            <Wallet size={21} />
          </div>

          <div>
            <p className="text-[10px] font-bold tracking-[0.2em] text-accent">
              ACCOUNT OPENING
            </p>
            <h3 className="mt-1 font-serif text-2xl">Your Aureus accounts</h3>
          </div>
        </div>

        <span className="inline-flex w-fit items-center gap-1.5 rounded-full border border-default px-3 py-1.5 text-[10px] font-bold uppercase tracking-wide text-muted">
          <CreditCard size={13} />
          {accounts.length} {accounts.length === 1 ? "ACCOUNT" : "ACCOUNTS"}
        </span>
      </div>

      <div className="p-5 sm:p-6">
        {loading ? (
          <div className="flex items-center gap-2 py-8 text-sm text-muted">
            <LoaderCircle size={17} className="animate-spin" />
            Checking your account eligibility...
          </div>
        ) : loadError ? (
          <div
            role="alert"
            className="rounded-2xl border border-red-500/30 bg-red-500/10 p-4"
          >
            <p className="text-sm text-red-600">{loadError}</p>

            <button
              type="button"
              onClick={() => {
                setLoading(true);
                void loadAccountSetup();
              }}
              className="mt-3 text-xs font-semibold text-accent underline underline-offset-4"
            >
              Try again
            </button>
          </div>
        ) : (
          <>
            {accounts.length > 0 ? (
              <div className="space-y-3">
                <div className="flex items-center justify-between gap-3">
                  <p className="text-sm font-semibold">Existing accounts</p>
                  <span className="text-[10px] text-muted">
                    {accounts.length} linked
                  </span>
                </div>

                {accounts.map((account) => (
                  <article
                    key={account.id}
                    className="rounded-2xl border border-default bg-surface-secondary p-4"
                  >
                    <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                      <div className="flex items-center gap-3">
                        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-surface text-accent">
                          <CreditCard size={18} />
                        </div>

                        <div>
                          <p className="text-xs font-bold uppercase tracking-wide">
                            {account.accountType.replaceAll("_", " ")} account
                          </p>

                          <p className="mt-1 text-xs text-muted">
                            {account.accountNumber}
                          </p>

                          <p className="mt-1 text-[10px] text-muted">
                            Opened {formatDate(account.createdAt)}
                          </p>
                        </div>
                      </div>

                      <span
                        className={`inline-flex w-fit rounded-full px-3 py-1.5 text-[10px] font-bold uppercase tracking-wide ${accountStatusClass(account.status)}`}
                      >
                        {account.status.replaceAll("_", " ")}
                      </span>
                    </div>
                  </article>
                ))}
              </div>
            ) : (
              <div className="rounded-2xl border border-dashed border-default bg-surface-secondary px-5 py-7 text-center">
                <div className="mx-auto flex h-11 w-11 items-center justify-center rounded-xl bg-surface text-accent">
                  <CreditCard size={20} />
                </div>

                <h4 className="mt-3 text-sm font-semibold">
                  Your banking relationship starts here
                </h4>

                <p className="mx-auto mt-1 max-w-md text-xs leading-5 text-muted">
                  Once your identity is verified, you can submit an application
                  for your first Aureus Bank account.
                </p>
              </div>
            )}

            <div className="mt-5 rounded-2xl border border-default p-4">
              <div className="flex items-start gap-3">
                {kycVerified ? (
                  <CheckCircle2
                    size={19}
                    className="mt-0.5 shrink-0 text-emerald-600"
                  />
                ) : (
                  <LockKeyhole
                    size={19}
                    className="mt-0.5 shrink-0 text-muted"
                  />
                )}

                <div>
                  <p className="text-sm font-semibold">
                    {kycVerified
                      ? "KYC verification complete"
                      : "Identity verification required"}
                  </p>

                  <p className="mt-1 text-xs leading-5 text-muted">
                    {kycVerified
                      ? "Your latest KYC submission is verified. You are eligible to apply for an account."
                      : kycStatus
                        ? `Your latest KYC status is ${kycStatus.replaceAll("_", " ").toLowerCase()}. Account applications become available after verification.`
                        : "Submit your identity documents in the KYC section. Account applications unlock after verification."}
                  </p>
                </div>
              </div>
            </div>

            <div className="mt-5">
              <p className="text-sm font-semibold">Apply for an account</p>

              <p className="mt-1 text-xs leading-5 text-muted">
                Choose the account type you would like to open. Your application
                will be submitted for bank review.
              </p>

              <div className="mt-4 grid gap-3 sm:grid-cols-2">
                <button
                  type="button"
                  onClick={() => setAccountType("SAVINGS")}
                  disabled={!kycVerified || submitting}
                  aria-pressed={accountType === "SAVINGS"}
                  className={`rounded-2xl border p-4 text-left transition disabled:cursor-not-allowed disabled:opacity-50 ${
                    accountType === "SAVINGS"
                      ? "border-accent bg-accent-soft/50"
                      : "border-default bg-surface hover:border-accent/50"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold">Savings</span>
                    {accountType === "SAVINGS" && (
                      <CheckCircle2 size={17} className="text-accent" />
                    )}
                  </div>

                  <p className="mt-2 text-xs leading-5 text-muted">
                    A personal account for everyday banking and savings.
                  </p>
                </button>

                <button
                  type="button"
                  onClick={() => setAccountType("CURRENT")}
                  disabled={!kycVerified || submitting}
                  aria-pressed={accountType === "CURRENT"}
                  className={`rounded-2xl border p-4 text-left transition disabled:cursor-not-allowed disabled:opacity-50 ${
                    accountType === "CURRENT"
                      ? "border-accent bg-accent-soft/50"
                      : "border-default bg-surface hover:border-accent/50"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold">Current</span>
                    {accountType === "CURRENT" && (
                      <CheckCircle2 size={17} className="text-accent" />
                    )}
                  </div>

                  <p className="mt-2 text-xs leading-5 text-muted">
                    A current account for regular transactions and business use.
                  </p>
                </button>
              </div>

              {submitError && (
                <p
                  role="alert"
                  className="mt-4 rounded-xl border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-600"
                >
                  {submitError}
                </p>
              )}

              {successMessage && (
                <p
                  role="status"
                  className="mt-4 flex items-start gap-2 rounded-xl border border-emerald-500/20 bg-emerald-500/5 p-3 text-xs text-emerald-700 dark:text-emerald-400"
                >
                  <CheckCircle2 size={15} className="mt-0.5 shrink-0" />
                  {successMessage}
                </p>
              )}

              <button
                type="button"
                onClick={() => void handleApply()}
                disabled={!canApply}
                className="mt-4 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-5 py-3.5 text-sm font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-not-allowed disabled:opacity-50 dark:bg-[#d2b477] dark:text-[#142b4a] dark:hover:bg-[#e4c98f]"
              >
                {submitting ? (
                  <>
                    <LoaderCircle size={17} className="animate-spin" />
                    Submitting application...
                  </>
                ) : !kycVerified ? (
                  <>
                    <LockKeyhole size={16} />
                    Complete KYC to continue
                  </>
                ) : (
                  <>
                    <Plus size={17} />
                    Apply for {accountType.toLowerCase()} account
                  </>
                )}
              </button>

              <p className="mt-3 flex items-center justify-center gap-1.5 text-center text-[10px] text-muted">
                <ShieldCheck size={13} />
                Account approval is subject to bank review.
              </p>
            </div>
          </>
        )}
      </div>
    </section>
  );
}