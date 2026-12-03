"use client";

import { useRef, useState, type FormEvent } from "react";
import {
  AlertCircle,
  ArrowDownToLine,
  ArrowUpFromLine,
  CheckCircle2,
  Clock3,
  ReceiptText,
  ShieldCheck,
} from "lucide-react";
import {
  employeeRequest,
  formatDate,
  formatMoney,
  getErrorMessage,
  humanize,
} from "@/lib/employee-api";
import {
  EmployeeConfirmDialog,
  EmployeeError,
} from "@/components/employees/shared/employee-ui";
import { StaffPanel, WorkspaceNotice } from "./bank-staff-workspace-ui";

type TellerResult = {
  transactionId: string;
  accountNumber: string;
  amount: number | string;
  status: string;
  createdAt: string;
};

type Operation = "DEPOSIT" | "WITHDRAWAL";

const verificationMethods = [
  { value: "GOVERNMENT_PHOTO_ID", label: "Government photo ID checked in person" },
  { value: "REGISTERED_MOBILE_OTP", label: "OTP verified on registered mobile" },
  { value: "REGISTERED_EMAIL_OTP", label: "OTP verified on registered email" },
  { value: "IN_PERSON_KNOWN_CUSTOMER", label: "In-person verification of known customer" },
  { value: "OTHER", label: "Other approved branch verification" },
] as const;

export function TellerOperationsWorkspace() {
  const [operation, setOperation] = useState<Operation>("DEPOSIT");
  const [accountNumber, setAccountNumber] = useState("");
  const [amount, setAmount] = useState("");
  const [customerIdentityVerified, setCustomerIdentityVerified] = useState(false);
  const [verificationMethod, setVerificationMethod] = useState("");
  const [verificationReference, setVerificationReference] = useState("");
  const [verificationNotes, setVerificationNotes] = useState("");
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [requiresNewAttemptConfirmation, setRequiresNewAttemptConfirmation] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [result, setResult] = useState<TellerResult | null>(null);
  const idempotencyKeyRef = useRef<string | null>(null);
  const IDEMPOTENCY_STORAGE_KEY = "aureus:teller:idempotency-key";

  function clearIdempotencyKey() {
    idempotencyKeyRef.current = null;
    try {
      window.sessionStorage.removeItem(IDEMPOTENCY_STORAGE_KEY);
    } catch {
      // The in-memory key still protects retries for the current page session.
    }
  }

  function getIdempotencyKey(): string {
    if (!idempotencyKeyRef.current) {
      let storedKey: string | null = null;
      try {
        storedKey = window.sessionStorage.getItem(IDEMPOTENCY_STORAGE_KEY);
      } catch {
        // Continue with an in-memory key if session storage is unavailable.
      }
      const key = storedKey || crypto.randomUUID();
      idempotencyKeyRef.current = key;
      try {
        window.sessionStorage.setItem(IDEMPOTENCY_STORAGE_KEY, key);
      } catch {
        // The in-memory key still protects retries for the current page session.
      }
    }
    return idempotencyKeyRef.current!;
  }

  function selectOperation(nextOperation: Operation) {
    if (busy || result?.status === "PENDING" || requiresNewAttemptConfirmation) return;
    clearIdempotencyKey();
    setOperation(nextOperation);
    setResult(null);
    setError("");
    setCustomerIdentityVerified(false);
    setVerificationMethod("");
    setVerificationReference("");
    setVerificationNotes("");
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");

    if (!/^\d{12}$/.test(accountNumber)) {
      setError("Enter a valid 12-digit account number.");
      return;
    }

    const numericAmount = Number(amount);
    if (
      !Number.isFinite(numericAmount) ||
      numericAmount <= 0 ||
      Math.round(numericAmount * 100) !== numericAmount * 100
    ) {
      setError("Enter a valid amount with no more than two decimal places.");
      return;
    }

    if (operation === "WITHDRAWAL") {
      if (!customerIdentityVerified) {
        setError("Confirm that you verified the customer's identity before processing this withdrawal.");
        return;
      }
      if (!verificationMethod) {
        setError("Select the identity-verification method used.");
        return;
      }
      if (verificationNotes.trim().length < 10) {
        setError("Enter at least 10 characters describing the verification performed.");
        return;
      }
      if (verificationReference.trim().length > 100) {
        setError("The verification reference cannot exceed 100 characters.");
        return;
      }
    }

    setConfirmOpen(true);
  }

  async function confirmTransaction() {
    if (busy) return;
    const numericAmount = Number(amount);
    setBusy(true);
    setError("");

    try {
      const payload = operation === "WITHDRAWAL"
        ? {
            accountNumber,
            amount: numericAmount,
            customerIdentityVerified: true,
            verificationMethod,
            ...(verificationReference.trim()
              ? { verificationReference: verificationReference.trim() }
              : {}),
            verificationNotes: verificationNotes.trim(),
          }
        : { accountNumber, amount: numericAmount };

      const response = await employeeRequest<TellerResult>(
        `transactions/${operation === "DEPOSIT" ? "deposit" : "withdraw"}`,
        {
          method: "POST",
          headers: { "Idempotency-Key": getIdempotencyKey() },
          body: JSON.stringify(payload),
        },
      );

      setResult(response);
      setRequiresNewAttemptConfirmation(false);
      setConfirmOpen(false);

      if (response.status === "COMPLETED") {
        clearIdempotencyKey();
        setAmount("");
        setCustomerIdentityVerified(false);
        setVerificationMethod("");
        setVerificationReference("");
        setVerificationNotes("");
      }
    } catch (requestError) {
      setConfirmOpen(false);
      setRequiresNewAttemptConfirmation(true);
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  const numericAmount = Number(amount);
  const formattedAmount = Number.isFinite(numericAmount) && numericAmount > 0
    ? formatMoney(numericAmount)
    : "—";

  return (
    <div className="space-y-5">
      <section className="rounded-[22px] bg-[linear-gradient(112deg,#10243d_0%,#183858_58%,#31516b_100%)] p-6 text-white shadow-lg sm:p-7">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#e7ce9b]">Branch cash desk · teller operations</p>
            <h2 className="mt-2 font-serif text-2xl sm:text-3xl">Cash transaction desk</h2>
            <p className="mt-2 max-w-xl text-xs leading-5 text-white/65">
              Process over-the-counter deposits and withdrawals with duplicate-submission protection and recorded customer identity verification for withdrawals.
            </p>
          </div>
          <span className="grid h-12 w-12 place-items-center rounded-2xl border border-white/15 bg-white/[0.07] text-[#e7ce9b]">
            <ReceiptText size={22} />
          </span>
        </div>
      </section>

      <WorkspaceNotice kind="info">
        Follow branch cash-handling procedures. For withdrawals, the banking service requires the employee to attest to customer identity verification and record the verification method and notes. Never record a full government ID number or the customer&apos;s Transaction PIN in the notes.
      </WorkspaceNotice>

      {error && <EmployeeError message={error} />}
      {requiresNewAttemptConfirmation ? (
        <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 dark:border-amber-900 dark:bg-amber-950/30">
          <p className="text-xs font-semibold text-amber-900 dark:text-amber-100">Transaction outcome could not be confirmed</p>
          <p className="mt-1 text-[10px] leading-5 text-amber-800 dark:text-amber-200">
            Do not immediately submit another request. Check the account activity or transaction records first. Only clear the idempotency key after confirming that no transaction was created.
          </p>
          <button
            type="button"
            disabled={busy}
            onClick={() => {
              clearIdempotencyKey();
              setRequiresNewAttemptConfirmation(false);
              setResult(null);
              setError("");
            }}
            className="mt-3 rounded-lg border border-amber-300 px-3 py-2 text-[10px] font-bold text-amber-900 hover:bg-amber-100 dark:border-amber-800 dark:text-amber-100 dark:hover:bg-amber-950"
          >
            I verified no transaction was created — start a new attempt
          </button>
        </div>
      ) : null}

      <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1fr)_minmax(280px,.8fr)]">
        <StaffPanel title="New teller transaction" description="Choose the operation and enter the account and amount.">
          <div className="mb-5 grid grid-cols-2 gap-2">
            <button
              type="button"
              disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
              onClick={() => selectOperation("DEPOSIT")}
              className={`rounded-xl border px-3 py-3 text-xs font-bold disabled:opacity-40 ${operation === "DEPOSIT" ? "border-emerald-500 bg-emerald-50 text-emerald-800 dark:bg-emerald-950/30 dark:text-emerald-200" : "border-default text-muted"}`}
            >
              <ArrowDownToLine size={15} className="mr-2 inline" /> Cash deposit
            </button>
            <button
              type="button"
              disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
              onClick={() => selectOperation("WITHDRAWAL")}
              className={`rounded-xl border px-3 py-3 text-xs font-bold disabled:opacity-40 ${operation === "WITHDRAWAL" ? "border-amber-500 bg-amber-50 text-amber-800 dark:bg-amber-950/30 dark:text-amber-200" : "border-default text-muted"}`}
            >
              <ArrowUpFromLine size={15} className="mr-2 inline" /> Cash withdrawal
            </button>
          </div>

          <form onSubmit={submit} className="space-y-4">
            <label className="block">
              <span className="mb-1.5 block text-[10px] font-semibold text-muted">Customer account number</span>
              <input
                value={accountNumber}
                disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
                onChange={(event) => {
                  if (result && result.status !== "PENDING") clearIdempotencyKey();
                  setResult(null);
                  setAccountNumber(event.target.value.replace(/\D/g, "").slice(0, 12));
                }}
                inputMode="numeric"
                autoComplete="off"
                maxLength={12}
                placeholder="12-digit account number"
                className="min-h-11 w-full rounded-xl border border-default bg-surface px-4 text-sm text-foreground outline-none focus:border-accent disabled:opacity-60"
              />
            </label>

            <label className="block">
              <span className="mb-1.5 block text-[10px] font-semibold text-muted">Amount (INR)</span>
              <input
                value={amount}
                disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
                onChange={(event) => {
                  if (result && result.status !== "PENDING") clearIdempotencyKey();
                  setResult(null);
                  setAmount(event.target.value);
                }}
                type="number"
                min="0.01"
                step="0.01"
                placeholder="0.00"
                className="min-h-11 w-full rounded-xl border border-default bg-surface px-4 text-sm text-foreground outline-none focus:border-accent disabled:opacity-60"
              />
            </label>

            {operation === "WITHDRAWAL" ? (
              <div className="space-y-3 rounded-xl border border-amber-200 bg-amber-50/70 p-4 dark:border-amber-900 dark:bg-amber-950/20">
                <div>
                  <p className="text-xs font-bold text-foreground">Customer identity verification</p>
                  <p className="mt-1 text-[10px] leading-5 text-muted">
                    Complete the branch-approved identity check before submitting a withdrawal.
                  </p>
                </div>

                <label className="block">
                  <span className="mb-1.5 block text-[10px] font-semibold text-foreground">Verification method <span className="text-rose-600">*</span></span>
                  <select
                    value={verificationMethod}
                    disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
                    onChange={(event) => {
                      if (result && result.status !== "PENDING") clearIdempotencyKey();
                      setResult(null);
                      setVerificationMethod(event.target.value);
                    }}
                    className="min-h-11 w-full rounded-xl border border-default bg-surface px-3 text-xs text-foreground outline-none focus:border-accent"
                  >
                    <option value="">Select verification method</option>
                    {verificationMethods.map((method) => (
                      <option key={method.value} value={method.value}>{method.label}</option>
                    ))}
                  </select>
                </label>

                <label className="block">
                  <span className="mb-1.5 block text-[10px] font-semibold text-foreground">Verification reference (optional)</span>
                  <input
                    value={verificationReference}
                    disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
                    onChange={(event) => {
                      if (result && result.status !== "PENDING") clearIdempotencyKey();
                      setResult(null);
                      setVerificationReference(event.target.value.slice(0, 100));
                    }}
                    maxLength={100}
                    placeholder="Internal case/reference code only"
                    className="min-h-10 w-full rounded-xl border border-default bg-surface px-3 text-xs text-foreground outline-none focus:border-accent"
                  />
                </label>

                <label className="block">
                  <span className="mb-1.5 block text-[10px] font-semibold text-foreground">Verification notes <span className="text-rose-600">*</span></span>
                  <textarea
                    value={verificationNotes}
                    disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
                    onChange={(event) => {
                      if (result && result.status !== "PENDING") clearIdempotencyKey();
                      setResult(null);
                      setVerificationNotes(event.target.value.slice(0, 500));
                    }}
                    minLength={10}
                    maxLength={500}
                    rows={3}
                    placeholder="Describe the checks performed. Do not enter full identity numbers or PINs."
                    className="w-full resize-y rounded-xl border border-default bg-surface px-3 py-2 text-xs text-foreground outline-none focus:border-accent"
                  />
                  <span className="mt-1 block text-right text-[9px] text-muted">{verificationNotes.length}/500</span>
                </label>

                <label className="flex items-start gap-2 text-[10px] leading-5 text-foreground">
                  <input
                    type="checkbox"
                    checked={customerIdentityVerified}
                    disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
                    onChange={(event) => {
                      if (result && result.status !== "PENDING") clearIdempotencyKey();
                      setResult(null);
                      setCustomerIdentityVerified(event.target.checked);
                    }}
                    className="mt-1 accent-[#b18a45]"
                  />
                  <span>I confirm that I personally completed the selected identity-verification procedure and the customer is authorized to request this withdrawal.</span>
                </label>
              </div>
            ) : null}

            <button
              disabled={busy || result?.status === "PENDING" || requiresNewAttemptConfirmation}
              className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 text-xs font-bold text-white hover:bg-[#1d3c60] disabled:opacity-50"
            >
              {operation === "DEPOSIT" ? <ArrowDownToLine size={15} /> : <ArrowUpFromLine size={15} />}
              {operation === "DEPOSIT" ? "Review cash deposit" : "Review cash withdrawal"}
            </button>
          </form>
        </StaffPanel>

        <StaffPanel title="Transaction outcome" description="The server response is the source of truth for transaction status.">
          {!result ? (
            <div className="flex min-h-[220px] flex-col items-center justify-center text-center">
              <span className="grid h-12 w-12 place-items-center rounded-2xl bg-surface-secondary text-accent"><ShieldCheck size={21} /></span>
              <p className="mt-4 text-sm font-semibold text-foreground">Awaiting transaction</p>
              <p className="mt-1 max-w-xs text-xs leading-5 text-muted">Submit a teller operation to see its transaction reference and final status here.</p>
            </div>
          ) : (
            <div className="space-y-4">
              {(() => {
                const completed = result.status === "COMPLETED";
                const pending = result.status === "PENDING";
                const Icon = completed ? CheckCircle2 : pending ? Clock3 : AlertCircle;
                const tone = completed
                  ? "border-emerald-200 bg-emerald-50 text-emerald-900 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-100"
                  : pending
                    ? "border-amber-200 bg-amber-50 text-amber-900 dark:border-amber-900 dark:bg-amber-950/30 dark:text-amber-100"
                    : "border-rose-200 bg-rose-50 text-rose-900 dark:border-rose-900 dark:bg-rose-950/30 dark:text-rose-100";
                const heading = completed
                  ? "Transaction completed"
                  : pending
                    ? "Transaction pending review"
                    : "Transaction not completed";
                return (
                  <div className={`rounded-xl border p-4 ${tone}`}>
                    <Icon size={17} />
                    <p className="mt-2 text-sm font-bold">{heading}</p>
                    <p className="mt-1 text-[10px]">{humanize(result.status)}</p>
                    {pending ? (
                      <p className="mt-2 text-[10px] leading-5">Do not submit this transaction again while it is awaiting review. It will appear in the Fraud Review workspace if staff action is required.</p>
                    ) : null}
                    {!completed && !pending ? (
                      <p className="mt-2 text-[10px] leading-5">No successful transaction was reported. Review the banking service response before starting another attempt.</p>
                    ) : null}
                  </div>
                );
              })()}

              <dl className="space-y-3">
                {[
                  ["Transaction reference", result.transactionId],
                  ["Account number", `•••• ${result.accountNumber.slice(-4)}`],
                  ["Amount", formatMoney(result.amount)],
                  ["Status", humanize(result.status)],
                  ["Processed", formatDate(result.createdAt)],
                ].map(([label, value]) => (
                  <div key={label} className="border-b border-default pb-2 last:border-0">
                    <dt className="text-[9px] font-semibold uppercase tracking-wider text-muted">{label}</dt>
                    <dd className="mt-1 break-all text-xs font-medium text-foreground">{value}</dd>
                  </div>
                ))}
              </dl>

              {result.status === "COMPLETED" ? (
                <button type="button" onClick={() => window.print()} className="w-full rounded-xl border border-default px-3 py-2.5 text-xs font-semibold text-foreground hover:border-accent">
                  Print transaction summary
                </button>
              ) : result.status !== "PENDING" ? (
                <button
                  type="button"
                  onClick={() => {
                    clearIdempotencyKey();
                    setRequiresNewAttemptConfirmation(false);
                    setResult(null);
                    setError("");
                  }}
                  className="w-full rounded-xl border border-default px-3 py-2.5 text-xs font-semibold text-foreground hover:border-accent"
                >
                  Start a new transaction attempt
                </button>
              ) : null}
            </div>
          )}
        </StaffPanel>
      </div>

      <EmployeeConfirmDialog
        open={confirmOpen}
        title={operation === "DEPOSIT" ? "Confirm cash deposit" : "Confirm teller withdrawal"}
        description={
          operation === "DEPOSIT"
            ? `Record a cash deposit of ${formattedAmount} into account ending ${accountNumber.slice(-4)}? Confirm that the cash has been received and counted.`
            : `Process a cash withdrawal of ${formattedAmount} from account ending ${accountNumber.slice(-4)}? This request will be recorded with your identity-verification attestation.`
        }
        confirmLabel={operation === "DEPOSIT" ? "Confirm deposit" : "Confirm withdrawal"}
        tone={operation === "WITHDRAWAL" ? "warning" : "primary"}
        busy={busy}
        onConfirm={() => void confirmTransaction()}
        onCancel={() => {
          if (!busy) setConfirmOpen(false);
        }}
      >
        <div className="rounded-xl border border-default bg-surface-secondary p-3">
          <div className="flex justify-between gap-3 text-xs">
            <span className="text-muted">Account</span>
            <span className="font-mono font-semibold text-foreground">•••• {accountNumber.slice(-4)}</span>
          </div>
          <div className="mt-2 flex justify-between gap-3 text-xs">
            <span className="text-muted">Amount</span>
            <span className="font-semibold text-foreground">{formattedAmount}</span>
          </div>
          {operation === "WITHDRAWAL" ? (
            <>
              <div className="mt-2 flex justify-between gap-3 text-xs">
                <span className="text-muted">Identity check</span>
                <span className="font-semibold text-emerald-700 dark:text-emerald-300">Attested</span>
              </div>
              <p className="mt-2 text-[10px] leading-5 text-muted">
                Method: {humanize(verificationMethod)}. Notes: {verificationNotes.trim()}
              </p>
            </>
          ) : null}
        </div>
      </EmployeeConfirmDialog>
    </div>
  );
}
