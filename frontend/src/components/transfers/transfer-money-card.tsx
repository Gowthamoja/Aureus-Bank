"use client";

import {
  FormEvent,
  useCallback,
  useEffect,
  useRef,
  useState,
} from "react";
import {
  ArrowDownLeft,
  ArrowLeftRight,
  ArrowRight,
  CheckCircle2,
  CircleAlert,
  Eye,
  EyeOff,
  LoaderCircle,
  LockKeyhole,
  ShieldCheck,
  Wallet,
  X,
} from "lucide-react";
import { useRouter } from "next/navigation";

type CustomerAccount = {
  id: string;
  accountNumber: string;
  accountType: string;
  balance: number | string;
  status: string;
  currency: string;
};

type TransferPayload = {
  fromAccountNumber: string;
  toAccountNumber: string;
  amount: string;
  transactionPin: string;
};

type TransferMoneyCardProps = {
  onTransferSuccess?: () => void;
};

function formatMoney(value: number | string, currency = "INR") {
  const amount = Number(value);

  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: currency || "INR",
    maximumFractionDigits: 2,
  }).format(Number.isFinite(amount) ? amount : 0);
}

async function readApiResponse(response: Response) {
  const result = await response.json().catch(() => null);

  if (!response.ok) {
    throw new Error(
      typeof result?.message === "string"
        ? result.message
        : "The transfer could not be completed. Please try again.",
    );
  }

  return result;
}

export function TransferMoneyCard({
  onTransferSuccess,
}: TransferMoneyCardProps) {
  const router = useRouter();
  const [accounts, setAccounts] = useState<CustomerAccount[]>([]);
  const [loadingAccounts, setLoadingAccounts] = useState(true);
  const [accountError, setAccountError] = useState("");

  const [fromAccountNumber, setFromAccountNumber] = useState("");
  const [toAccountNumber, setToAccountNumber] = useState("");
  const [amount, setAmount] = useState("");
  const [transactionPin, setTransactionPin] = useState("");

  const [showPin, setShowPin] = useState(false);
  const [showConfirmation, setShowConfirmation] = useState(false);
  const [checkingPinStatus, setCheckingPinStatus] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const [formError, setFormError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");

  const idempotencyKeyRef = useRef<string | null>(null);

  const loadAccounts = useCallback(async () => {
    setAccountError("");

    try {
      const response = await fetch("/api/customer/accounts", {
        method: "GET",
        cache: "no-store",
      });

      const result = await readApiResponse(response);

      if (!Array.isArray(result)) {
        throw new Error("The account service returned an unexpected response.");
      }

      const customerAccounts = result as CustomerAccount[];

      setAccounts(customerAccounts);

      const activeAccounts = customerAccounts.filter(
        (account) => account.status?.toUpperCase() === "ACTIVE",
      );

      setFromAccountNumber((current) => {
        if (
          current &&
          activeAccounts.some(
            (account) => account.accountNumber === current,
          )
        ) {
          return current;
        }

        return activeAccounts[0]?.accountNumber ?? "";
      });
    } catch (error) {
      setAccountError(
        error instanceof Error
          ? error.message
          : "Unable to retrieve your accounts.",
      );
    } finally {
      setLoadingAccounts(false);
    }
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void loadAccounts();
    }, 0);

    return () => window.clearTimeout(timer);
  }, [loadAccounts]);

  const activeAccounts = accounts.filter(
    (account) => account.status?.toUpperCase() === "ACTIVE",
  );

  const selectedAccount = activeAccounts.find(
    (account) => account.accountNumber === fromAccountNumber,
  );

  function resetIdempotencyKey() {
    idempotencyKeyRef.current = null;
  }

  function validateForm(requirePin = true): string | null {
    if (!fromAccountNumber) {
      return "Select an active source account.";
    }

    if (!toAccountNumber.trim()) {
      return "Enter the destination account number.";
    }

    if (toAccountNumber.trim() === fromAccountNumber) {
      return "Source and destination accounts must be different.";
    }

    if (!/^\d{1,17}(?:\.\d{1,2})?$/.test(amount.trim())) {
      return "Enter a valid amount with no more than two decimal places.";
    }

    const numericAmount = Number(amount);

    if (!Number.isFinite(numericAmount) || numericAmount < 0.01) {
      return "The transfer amount must be at least ₹0.01.";
    }

    if (
      selectedAccount &&
      numericAmount > Number(selectedAccount.balance)
    ) {
      return "The transfer amount exceeds the available account balance.";
    }

    if (requirePin && !/^\d{6}$/.test(transactionPin)) {
      return "Enter your six-digit transaction PIN.";
    }

    return null;
  }

  async function handleReviewTransfer(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    setFormError("");
    setSuccessMessage("");

    const validationError = validateForm(false);

    if (validationError) {
      setFormError(validationError);
      return;
    }

    setCheckingPinStatus(true);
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
        const currentPath = `${window.location.pathname}${window.location.search}`;
        const callbackUrl =
          currentPath.startsWith("/") &&
          !currentPath.startsWith("//") &&
          !currentPath.includes("\\")
            ? currentPath
            : "/";
        router.push(`/setup-pin?callbackUrl=${encodeURIComponent(callbackUrl)}`);
        return;
      }

      if (status.locked === true) {
        const lockedUntil =
          typeof status.lockedUntil === "string"
            ? new Date(status.lockedUntil)
            : null;
        const message =
          lockedUntil && !Number.isNaN(lockedUntil.getTime())
            ? `Your transaction PIN is locked until ${lockedUntil.toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" })}.`
            : "Your transaction PIN is temporarily locked.";
        throw new Error(`${message} Contact Bank Staff if you need assistance.`);
      }

      const pinValidationError = validateForm(true);
      if (pinValidationError) {
        setFormError(pinValidationError);
        return;
      }

      setShowConfirmation(true);
    } catch (cause) {
      setFormError(
        cause instanceof Error
          ? cause.message
          : "Unable to verify your transaction PIN status.",
      );
    } finally {
      setCheckingPinStatus(false);
    }
  }

  async function handleConfirmTransfer() {
    if (submitting) return;

    setFormError("");

    const validationError = validateForm();

    if (validationError) {
      setShowConfirmation(false);
      setFormError(validationError);
      return;
    }

    setSubmitting(true);

    try {
      if (!idempotencyKeyRef.current) {
        idempotencyKeyRef.current = crypto.randomUUID();
      }

      const payload: TransferPayload = {
        fromAccountNumber,
        toAccountNumber: toAccountNumber.trim(),
        amount: amount.trim(),
        transactionPin,
      };

      const response = await fetch("/api/customer/transfers", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Idempotency-Key": idempotencyKeyRef.current,
        },
        body: JSON.stringify(payload),
      });

      await readApiResponse(response);

      idempotencyKeyRef.current = null;

      setShowConfirmation(false);
      setToAccountNumber("");
      setAmount("");
      setTransactionPin("");
      setShowPin(false);

      setSuccessMessage("Your transfer has been submitted successfully.");

      await loadAccounts();

      onTransferSuccess?.();
    } catch (error) {
      setShowConfirmation(false);

      setFormError(
        error instanceof Error
          ? error.message
          : "Unable to process your transfer. Please try again.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  const inputClass =
    "w-full rounded-xl border border-default bg-background px-4 py-3 text-sm text-foreground outline-none transition placeholder:text-muted/70 focus:border-accent focus:ring-2 focus:ring-accent/20";

  const labelClass = "mb-2 block text-xs font-semibold text-muted";

  return (
    <>
      <section className="overflow-hidden rounded-[24px] border border-default bg-surface shadow-sm">
        <div className="flex items-center gap-3 border-b border-default px-5 py-5 sm:px-6">
          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-accent-soft text-accent">
            <ArrowLeftRight size={21} />
          </div>

          <div>
            <p className="text-[10px] font-bold tracking-[0.2em] text-accent">
              ACCOUNT SERVICES
            </p>
            <h2 className="mt-1 font-serif text-2xl">
              Transfer money
            </h2>
          </div>
        </div>

        <div className="p-5 sm:p-6">
          <div className="mb-5 flex items-start gap-3 rounded-2xl border border-default bg-surface-secondary p-4">
            <ShieldCheck
              size={19}
              className="mt-0.5 shrink-0 text-accent"
            />

            <p className="text-xs leading-5 text-muted">
              Transfer funds between eligible Aureus Bank accounts. Review
              the recipient and amount carefully before confirming.
            </p>
          </div>

          {loadingAccounts ? (
            <div className="flex items-center gap-2 py-8 text-sm text-muted">
              <LoaderCircle size={17} className="animate-spin" />
              Loading your accounts...
            </div>
          ) : accountError ? (
            <div
              role="alert"
              className="rounded-2xl border border-red-500/30 bg-red-500/10 p-4"
            >
              <p className="text-sm text-red-600">{accountError}</p>

              <button
                type="button"
                onClick={() => {
                  setLoadingAccounts(true);
                  void loadAccounts();
                }}
                className="mt-3 text-xs font-semibold text-accent underline underline-offset-4"
              >
                Try again
              </button>
            </div>
          ) : activeAccounts.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-default bg-surface-secondary px-5 py-8 text-center">
              <Wallet
                size={23}
                className="mx-auto text-accent"
              />

              <h3 className="mt-3 text-sm font-semibold">
                No active account available
              </h3>

              <p className="mx-auto mt-2 max-w-sm text-xs leading-5 text-muted">
                You need an active Aureus account to initiate an internal
                transfer.
              </p>
            </div>
          ) : (
            <form onSubmit={handleReviewTransfer} className="space-y-5">
              <div>
                <label
                  htmlFor="transfer-source-account"
                  className={labelClass}
                >
                  From account
                </label>

                <select
                  id="transfer-source-account"
                  value={fromAccountNumber}
                  onChange={(event) => {
                    setFromAccountNumber(event.target.value);
                    resetIdempotencyKey();
                    setFormError("");
                    setSuccessMessage("");
                  }}
                  className={inputClass}
                  required
                >
                  {activeAccounts.map((account) => (
                    <option
                      key={account.id}
                      value={account.accountNumber}
                    >
                      {account.accountType.replaceAll("_", " ")} ·{" "}
                      {account.accountNumber}
                    </option>
                  ))}
                </select>

                {selectedAccount && (
                  <div className="mt-2 flex items-center justify-between gap-2 text-[11px] text-muted">
                    <span>Available balance</span>
                    <span className="font-semibold text-foreground">
                      {formatMoney(
                        selectedAccount.balance,
                        selectedAccount.currency,
                      )}
                    </span>
                  </div>
                )}
              </div>

              <div className="flex justify-center">
                <div className="flex h-9 w-9 items-center justify-center rounded-full border border-default bg-surface-secondary text-accent">
                  <ArrowDownLeft size={17} />
                </div>
              </div>

              <div>
                <label
                  htmlFor="transfer-destination-account"
                  className={labelClass}
                >
                  To account number
                </label>

                <input
                  id="transfer-destination-account"
                  type="text"
                  value={toAccountNumber}
                  onChange={(event) => {
                    setToAccountNumber(event.target.value);
                    resetIdempotencyKey();
                    setFormError("");
                    setSuccessMessage("");
                  }}
                  placeholder="Enter recipient account number"
                  autoComplete="off"
                  className={inputClass}
                  required
                />
              </div>

              <div>
                <label
                  htmlFor="transfer-amount"
                  className={labelClass}
                >
                  Transfer amount
                </label>

                <div className="relative">
                  <span className="absolute left-4 top-1/2 -translate-y-1/2 text-sm font-semibold text-muted">
                    ₹
                  </span>

                  <input
                    id="transfer-amount"
                    type="text"
                    inputMode="decimal"
                    value={amount}
                    onChange={(event) => {
                      setAmount(event.target.value);
                      resetIdempotencyKey();
                      setFormError("");
                      setSuccessMessage("");
                    }}
                    placeholder="0.00"
                    autoComplete="off"
                    className={`${inputClass} pl-9`}
                    required
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="transfer-pin"
                  className={labelClass}
                >
                  Six-digit transaction PIN
                </label>

                <div className="relative">
                  <input
                    id="transfer-pin"
                    type={showPin ? "text" : "password"}
                    inputMode="numeric"
                    maxLength={6}
                    value={transactionPin}
                    onChange={(event) => {
                      const value = event.target.value.replace(/\D/g, "");
                      setTransactionPin(value.slice(0, 6));
                      resetIdempotencyKey();
                      setFormError("");
                    }}
                    placeholder="Enter your transaction PIN"
                    autoComplete="off"
                    className={`${inputClass} pr-12 tracking-[0.3em]`}
                  />

                  <button
                    type="button"
                    onClick={() => setShowPin((value) => !value)}
                    aria-label={showPin ? "Hide PIN" : "Show PIN"}
                    className="absolute right-3 top-1/2 -translate-y-1/2 rounded-lg p-2 text-muted transition hover:bg-surface-secondary hover:text-foreground"
                  >
                    {showPin ? <EyeOff size={17} /> : <Eye size={17} />}
                  </button>
                </div>

                <p className="mt-2 flex items-center gap-1.5 text-[10px] text-muted">
                  <LockKeyhole size={12} />
                  Your PIN is used only to authorize this transfer.
                </p>
              </div>

              {formError && (
                <div
                  role="alert"
                  className="flex items-start gap-2 rounded-xl border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-600"
                >
                  <CircleAlert size={15} className="mt-0.5 shrink-0" />
                  {formError}
                </div>
              )}

              {successMessage && (
                <div
                  role="status"
                  className="flex items-start gap-2 rounded-xl border border-emerald-500/20 bg-emerald-500/5 p-3 text-xs text-emerald-700 dark:text-emerald-400"
                >
                  <CheckCircle2 size={15} className="mt-0.5 shrink-0" />
                  {successMessage}
                </div>
              )}

              <button
                type="submit"
                disabled={checkingPinStatus}
                className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-5 py-3.5 text-sm font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-not-allowed disabled:opacity-60 dark:bg-[#d2b477] dark:text-[#142b4a] dark:hover:bg-[#e4c98f]"
              >
                {checkingPinStatus ? <LoaderCircle size={17} className="animate-spin" /> : <ArrowRight size={17} />}
                {checkingPinStatus ? "Checking transaction PIN…" : "Review transfer"}
              </button>
            </form>
          )}
        </div>
      </section>

      {showConfirmation && (
        <div
          className="fixed inset-0 z-[100] flex items-center justify-center bg-[#081426]/65 p-4 backdrop-blur-sm"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget && !submitting) {
              setShowConfirmation(false);
            }
          }}
        >
          <section
            role="dialog"
            aria-modal="true"
            aria-labelledby="transfer-confirmation-title"
            className="w-full max-w-[440px] overflow-hidden rounded-[26px] border border-default bg-surface shadow-2xl"
          >
            <div className="relative overflow-hidden bg-[#142b4a] px-6 py-7 text-white">
              <div className="pointer-events-none absolute -right-10 -top-14 h-40 w-40 rounded-full border border-[#d2b477]/20" />

              <button
                type="button"
                onClick={() => setShowConfirmation(false)}
                disabled={submitting}
                aria-label="Close transfer confirmation"
                className="absolute right-4 top-4 rounded-full p-2 text-white/70 transition hover:bg-white/10 hover:text-white disabled:opacity-50"
              >
                <X size={18} />
              </button>

              <div className="flex h-12 w-12 items-center justify-center rounded-2xl border border-[#d2b477]/35 bg-[#d2b477]/10 text-[#e4c98f]">
                <ArrowLeftRight size={22} />
              </div>

              <p className="mt-5 text-[10px] font-bold tracking-[0.22em] text-[#d2b477]">
                TRANSFER AUTHORIZATION
              </p>

              <h2
                id="transfer-confirmation-title"
                className="mt-2 font-serif text-3xl"
              >
                Confirm transfer
              </h2>

              <p className="mt-2 text-xs leading-5 text-white/65">
                Please verify the details before authorizing this transaction.
              </p>
            </div>

            <div className="p-6">
              <div className="rounded-2xl border border-default bg-surface-secondary p-4 text-center">
                <p className="text-[10px] font-bold tracking-[0.18em] text-muted">
                  TRANSFER AMOUNT
                </p>

                <p className="mt-2 font-serif text-3xl">
                  {formatMoney(amount)}
                </p>
              </div>

              <div className="mt-5 space-y-4">
                <div className="flex items-start justify-between gap-4">
                  <span className="text-xs text-muted">From account</span>
                  <span className="max-w-[65%] break-all text-right text-xs font-semibold">
                    {fromAccountNumber}
                  </span>
                </div>

                <div className="flex items-start justify-between gap-4">
                  <span className="text-xs text-muted">To account</span>
                  <span className="max-w-[65%] break-all text-right text-xs font-semibold">
                    {toAccountNumber.trim()}
                  </span>
                </div>

                <div className="flex items-start justify-between gap-4">
                  <span className="text-xs text-muted">Transfer type</span>
                  <span className="text-right text-xs font-semibold">
                    Internal bank transfer
                  </span>
                </div>
              </div>

              <div className="mt-5 flex items-start gap-2 rounded-xl border border-amber-500/20 bg-amber-500/5 p-3">
                <ShieldCheck
                  size={16}
                  className="mt-0.5 shrink-0 text-amber-600"
                />
                <p className="text-[11px] leading-5 text-muted">
                  Make sure the destination account number is correct.
                  Transfers are subject to bank validation and authorization.
                </p>
              </div>

              <div className="mt-6 grid grid-cols-2 gap-3">
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => setShowConfirmation(false)}
                  className="rounded-xl border border-default px-4 py-3 text-sm font-semibold transition hover:bg-surface-secondary disabled:opacity-50"
                >
                  Go back
                </button>

                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => void handleConfirmTransfer()}
                  className="inline-flex items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 py-3 text-sm font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-not-allowed disabled:opacity-60 dark:bg-[#d2b477] dark:text-[#142b4a] dark:hover:bg-[#e4c98f]"
                >
                  {submitting ? (
                    <>
                      <LoaderCircle size={16} className="animate-spin" />
                      Processing
                    </>
                  ) : (
                    <>
                      Confirm
                      <ArrowRight size={15} />
                    </>
                  )}
                </button>
              </div>
            </div>
          </section>
        </div>
      )}
    </>
  );
}