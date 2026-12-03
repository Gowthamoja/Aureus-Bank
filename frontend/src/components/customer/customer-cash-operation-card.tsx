"use client";

import { useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { ArrowDownToLine, ArrowUpFromLine, CheckCircle2, CircleAlert, Eye, EyeOff, LoaderCircle, LockKeyhole, ShieldCheck, Wallet, X } from "lucide-react";
import { CustomerStatusPill, formatCustomerMoney } from "@/components/customer/customer-ui";

type Operation = "deposit" | "withdrawal";
type Account = {
  id: string;
  accountNumber: string;
  accountType: string;
  balance: number | string;
  status: string;
};

type OperationResult = {
  transactionId: string;
  accountNumber: string;
  amount: number | string;
  status: string;
  createdAt: string;
};

function newIdempotencyKey() {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") return crypto.randomUUID();
  return `${Date.now()}-${Math.random().toString(36).slice(2)}-${Math.random().toString(36).slice(2)}`;
}

export function CustomerCashOperationCard({
  operation,
  onSuccess,
}: {
  operation: Operation;
  onSuccess?: () => void;
}) {
  const isDeposit = operation === "deposit";
  const router = useRouter();
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [accountNumber, setAccountNumber] = useState("");
  const [amount, setAmount] = useState("");
  const [pin, setPin] = useState("");
  const [showPin, setShowPin] = useState(false);
  const [loadingAccounts, setLoadingAccounts] = useState(true);
  const [accountRetry, setAccountRetry] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [checkingPinStatus, setCheckingPinStatus] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [error, setError] = useState("");
  const [accountError, setAccountError] = useState("");
  const [result, setResult] = useState<OperationResult | null>(null);
  const idempotencyKey = useRef<string | null>(null);

  useEffect(() => {
    let current = true;
    async function load() {
      try {
        const response = await fetch("/api/customer/accounts", { cache: "no-store" });
        const data = await response.json().catch(() => null);
        if (!response.ok || !Array.isArray(data)) throw new Error(typeof data?.message === "string" ? data.message : "Unable to load your accounts.");
        if (!current) return;
        setAccountError("");
        const active = (data as Account[]).filter((account) => account.status.toUpperCase() === "ACTIVE");
        setAccounts(active);
        setAccountNumber((selected) => selected && active.some((account) => account.accountNumber === selected) ? selected : active[0]?.accountNumber ?? "");
      } catch (cause) {
        if (current) setAccountError(cause instanceof Error ? cause.message : "Unable to load your accounts.");
      } finally {
        if (current) setLoadingAccounts(false);
      }
    }
    void load();
    return () => { current = false; };
  }, [accountRetry]);

  const selectedAccount = accounts.find((account) => account.accountNumber === accountNumber) ?? null;
  const title = isDeposit ? "Cash deposit" : "Cash withdrawal";
  const endpoint = isDeposit ? "/api/customer/deposits" : "/api/customer/withdrawals";

  function updateAmount(value: string) {
    setAmount(value);
    idempotencyKey.current = null;
    setError("");
    setResult(null);
  }

  function validate(requirePin = true) {
    if (!selectedAccount) return "Select an active account.";
    if (!/^\d{1,17}(?:\.\d{1,2})?$/.test(amount.trim()) || Number(amount) <= 0) return "Enter a valid amount with no more than two decimal places.";
    if (!isDeposit && requirePin && !/^\d{6}$/.test(pin)) return "Enter your six-digit transaction PIN.";
    return "";
  }

  async function handleReview(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const validation = validate(isDeposit);
    if (validation) {
      setError(validation);
      return;
    }

    if (!isDeposit) {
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
      } catch (cause) {
        setError(cause instanceof Error ? cause.message : "Unable to verify your transaction PIN status.");
        return;
      } finally {
        setCheckingPinStatus(false);
      }
    }

    const pinValidation = validate(true);
    if (pinValidation) {
      setError(pinValidation);
      return;
    }

    setError("");
    setConfirmOpen(true);
  }

  async function submit() {
    const validation = validate();
    if (validation) {
      setError(validation);
      setConfirmOpen(false);
      return;
    }
    if (submitting) return;
    setSubmitting(true);
    setError("");
    try {
      if (!idempotencyKey.current) idempotencyKey.current = newIdempotencyKey();
      const payload = isDeposit
        ? { accountNumber, amount: amount.trim() }
        : { accountNumber, amount: amount.trim(), transactionPin: pin };
      const response = await fetch(endpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Idempotency-Key": idempotencyKey.current,
        },
        body: JSON.stringify(payload),
      });
      const data = await response.json().catch(() => null);
      if (!response.ok) throw new Error(typeof data?.message === "string" ? data.message : `The ${title.toLowerCase()} could not be processed.`);
      if (!data || typeof data.transactionId !== "string" || typeof data.status !== "string") throw new Error("The banking service returned an unexpected transaction response.");
      setResult(data as OperationResult);
      setConfirmOpen(false);
      setAmount("");
      setPin("");
      setShowPin(false);
      idempotencyKey.current = null;
      onSuccess?.();
    } catch (cause) {
      setConfirmOpen(false);
      setError(cause instanceof Error ? cause.message : `Unable to process your ${title.toLowerCase()}.`);
    } finally {
      setSubmitting(false);
    }
  }

  const inputClass = "w-full rounded-xl border border-default bg-background px-3.5 py-3 text-sm outline-none transition focus:border-[#c6a15b] focus:ring-2 focus:ring-[#c6a15b]/15";

  return (
    <>
      <section className="overflow-hidden rounded-2xl border border-default bg-surface">
        <div className="flex items-center gap-3 border-b border-default px-5 py-5 sm:px-6">
          <span className="grid h-10 w-10 place-items-center rounded-xl bg-accent-soft text-accent">{isDeposit ? <ArrowDownToLine size={19} /> : <ArrowUpFromLine size={19} />}</span>
          <div><p className="text-[10px] font-bold tracking-[0.18em] text-[#a88443]">{isDeposit ? "ADD FUNDS" : "CASH ACCESS"}</p><h3 className="mt-1 text-base font-semibold">{title}</h3></div>
        </div>

        <div className="space-y-5 p-5 sm:p-6">
          <div className="flex items-start gap-3 rounded-xl border border-default bg-surface-secondary p-3.5">
            <ShieldCheck size={17} className="mt-0.5 shrink-0 text-accent" />
            <p className="text-[11px] leading-5 text-muted">{isDeposit ? "This is a simulated customer deposit in the project environment. It is not connected to a physical ATM or cash-handling terminal. Fraud controls may hold or block a deposit." : "This records a customer-initiated withdrawal in the project banking system. It does not dispense physical cash. Your six-digit T-PIN is required, and fraud controls may hold or block the request."}</p>
          </div>

          {accountError ? <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/30 dark:text-rose-300"><p>{accountError}</p><button type="button" onClick={() => { setLoadingAccounts(true); setAccountRetry((value) => value + 1); }} className="mt-2 font-semibold underline underline-offset-4">Try again</button></div> : loadingAccounts ? <div className="flex items-center gap-2 py-6 text-xs text-muted"><LoaderCircle size={16} className="animate-spin" />Loading active accounts…</div> : accounts.length === 0 ? <div className="rounded-xl border border-dashed border-default p-6 text-center"><Wallet size={22} className="mx-auto text-muted" /><p className="mt-2 text-xs font-semibold">No active account available</p><p className="mt-1 text-[11px] text-muted">Only active accounts can be used for this operation.</p></div> : (
            <form onSubmit={(event) => void handleReview(event)} className="space-y-4">
              <div><label htmlFor={`${operation}-account`} className="mb-2 block text-xs font-semibold text-muted">Account</label><select id={`${operation}-account`} value={accountNumber} onChange={(event) => { setAccountNumber(event.target.value); idempotencyKey.current = null; setError(""); setResult(null); }} className={inputClass} required>{accounts.map((account) => <option key={account.id} value={account.accountNumber}>{account.accountType.replaceAll("_", " ")} · {account.accountNumber}</option>)}</select>{selectedAccount && <p className="mt-2 text-[11px] text-muted">Current balance: <strong className="text-foreground">{formatCustomerMoney(selectedAccount.balance)}</strong></p>}</div>
              <div><label htmlFor={`${operation}-amount`} className="mb-2 block text-xs font-semibold text-muted">Amount (INR)</label><div className="relative"><span className="absolute left-3.5 top-1/2 -translate-y-1/2 text-sm font-semibold text-muted">₹</span><input id={`${operation}-amount`} inputMode="decimal" value={amount} onChange={(event) => updateAmount(event.target.value)} placeholder="0.00" className={`${inputClass} pl-8`} required /></div></div>
              {!isDeposit && <div><label htmlFor="customer-withdrawal-pin" className="mb-2 block text-xs font-semibold text-muted">Six-digit transaction PIN</label><div className="relative"><input id="customer-withdrawal-pin" type={showPin ? "text" : "password"} inputMode="numeric" pattern="[0-9]{6}" maxLength={6} autoComplete="off" value={pin} onChange={(event) => { setPin(event.target.value.replace(/\D/g, "").slice(0, 6)); idempotencyKey.current = null; setError(""); }} placeholder="Enter your T-PIN" className={`${inputClass} pr-12 tracking-[0.25em]`} /><button type="button" onClick={() => setShowPin((value) => !value)} aria-label={showPin ? "Hide PIN" : "Show PIN"} className="absolute right-3 top-1/2 -translate-y-1/2 rounded-lg p-2 text-muted hover:bg-surface-secondary">{showPin ? <EyeOff size={16} /> : <Eye size={16} />}</button></div><p className="mt-2 flex items-center gap-1.5 text-[10px] text-muted"><LockKeyhole size={12} />Your PIN is used only for transaction authorisation.</p></div>}
              {error && <p role="alert" className="rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/30 dark:text-rose-300">{error}</p>}
              {result && <div className="rounded-xl border border-default bg-surface-secondary p-4"><div className="flex flex-wrap items-center justify-between gap-2"><p className="text-xs font-semibold">Latest transaction result</p><CustomerStatusPill value={result.status} /></div><p className="mt-2 text-lg font-semibold">{formatCustomerMoney(result.amount)}</p><p className="mt-1 break-all text-[10px] text-muted">Reference: {result.transactionId}</p><p className="mt-1 text-[10px] text-muted">{result.status === "COMPLETED" ? "The transaction was completed." : ["PENDING", "PENDING_APPROVAL"].includes(result.status) ? "The request is awaiting review. The balance has not necessarily been updated." : result.status === "FAILED" ? "The transaction was not completed." : "Check the transaction history for the latest status."}</p></div>}
              <button type="submit" disabled={submitting || checkingPinStatus || loadingAccounts || !selectedAccount} className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 py-3 text-xs font-semibold text-white transition hover:bg-[#1d3c60] disabled:cursor-not-allowed disabled:opacity-50 dark:bg-[#d4b878] dark:text-[#142b4a]">{checkingPinStatus ? <LoaderCircle size={15} className="animate-spin" /> : isDeposit ? <ArrowDownToLine size={15} /> : <ArrowUpFromLine size={15} />} {checkingPinStatus ? "Checking transaction PIN…" : `Review ${title.toLowerCase()}`}</button>
            </form>
          )}
        </div>
      </section>

      {confirmOpen && (
        <div className="fixed inset-0 z-[100] flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-sm" onMouseDown={(event) => { if (event.target === event.currentTarget && !submitting) setConfirmOpen(false); }}>
          <section role="dialog" aria-modal="true" aria-labelledby={`${operation}-confirm-title`} className="w-full max-w-md overflow-hidden rounded-2xl border border-default bg-surface shadow-2xl">
            <div className="bg-[#10243d] px-6 py-6 text-white"><div className="flex items-center justify-between"><span className="grid h-10 w-10 place-items-center rounded-xl bg-[#d4b878]/15 text-[#e5cf9d]">{isDeposit ? <ArrowDownToLine size={19} /> : <ArrowUpFromLine size={19} />}</span><button type="button" onClick={() => setConfirmOpen(false)} disabled={submitting} aria-label="Close confirmation" className="rounded-lg p-2 text-white/70 hover:bg-white/10"><X size={17} /></button></div><p className="mt-4 text-[10px] font-bold tracking-[0.2em] text-[#d4b878]">TRANSACTION REVIEW</p><h3 id={`${operation}-confirm-title`} className="mt-1 font-serif text-2xl">Confirm {title.toLowerCase()}</h3><p className="mt-1 text-xs text-slate-300">Check the account and amount before continuing.</p></div>
            <div className="space-y-4 p-5"><div className="rounded-xl bg-surface-secondary p-4 text-center"><p className="text-[10px] font-bold tracking-[0.15em] text-muted">AMOUNT</p><p className="mt-2 font-serif text-3xl">{formatCustomerMoney(amount)}</p></div><div className="flex justify-between gap-4 text-xs"><span className="text-muted">Account</span><span className="text-right font-semibold">{accountNumber}</span></div><div className="flex justify-between gap-4 text-xs"><span className="text-muted">Operation</span><span className="font-semibold">{isDeposit ? "Simulated deposit" : "Customer withdrawal"}</span></div><div className="flex items-start gap-2 rounded-xl border border-amber-300/50 bg-amber-50 p-3 text-[11px] leading-5 text-amber-800 dark:border-amber-900 dark:bg-amber-950/30 dark:text-amber-200"><CircleAlert size={15} className="mt-0.5 shrink-0" />The final transaction status is determined by the banking service and its fraud controls.</div>{error && <p role="alert" className="text-xs text-rose-600">{error}</p>}<div className="grid grid-cols-2 gap-2"><button type="button" disabled={submitting} onClick={() => setConfirmOpen(false)} className="rounded-xl border border-default px-4 py-3 text-xs font-semibold">Go back</button><button type="button" disabled={submitting} onClick={() => void submit()} className="inline-flex items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 py-3 text-xs font-semibold text-white disabled:opacity-50 dark:bg-[#d4b878] dark:text-[#142b4a]">{submitting ? <><LoaderCircle size={14} className="animate-spin" /> Processing</> : <><CheckCircle2 size={14} /> Confirm</>}</button></div></div>
          </section>
        </div>
      )}
    </>
  );
}
