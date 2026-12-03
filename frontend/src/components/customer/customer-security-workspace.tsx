"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { Clock3, KeyRound, LockKeyhole, RefreshCw, ShieldCheck, ShieldX } from "lucide-react";
import { CustomerError, CustomerLoading, CustomerPageHeading, CustomerPanel, CustomerStatusPill } from "@/components/customer/customer-ui";

type PinStatus = {
  configured: boolean;
  locked: boolean;
  lockedUntil: string | null;
  resetRequired: boolean;
};

function formatLockTime(value: string | null) {
  if (!value) return null;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return null;
  return date.toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" });
}

export function CustomerSecurityWorkspace() {
  const [status, setStatus] = useState<PinStatus | null>(null);
  const [error, setError] = useState("");
  const [refreshKey, setRefreshKey] = useState(0);

  useEffect(() => {
    let current = true;
    async function load() {
      try {
        const response = await fetch("/api/pin/status", { cache: "no-store" });
        const data = await response.json().catch(() => null);
        if (!response.ok || typeof data?.configured !== "boolean") {
          throw new Error(typeof data?.message === "string" ? data.message : "Unable to retrieve your transaction PIN status.");
        }
        if (!current) return;
        setStatus({
          configured: data.configured,
          locked: data.locked === true,
          lockedUntil: typeof data.lockedUntil === "string" ? data.lockedUntil : null,
          resetRequired: data.resetRequired === true,
        });
        setError("");
      } catch (cause) {
        if (current) setError(cause instanceof Error ? cause.message : "Unable to retrieve your transaction PIN status.");
      }
    }
    void load();
    return () => { current = false; };
  }, [refreshKey]);

  const lockTime = formatLockTime(status?.lockedUntil ?? null);

  return (
    <div>
      <CustomerPageHeading eyebrow="ACCOUNT PROTECTION" title="Security & transaction PIN" description="Review the security status used to authorise transfers, withdrawals and loan repayments." action={<button type="button" onClick={() => setRefreshKey((value) => value + 1)} className="inline-flex items-center gap-2 rounded-xl border border-default bg-surface px-3.5 py-2.5 text-xs font-semibold hover:bg-surface-secondary"><RefreshCw size={14} /> Refresh status</button>} />
      {error ? <CustomerError message={error} onRetry={() => setRefreshKey((value) => value + 1)} /> : !status ? <CustomerLoading label="Checking your transaction security…" /> : (
        <div className="grid gap-5 xl:grid-cols-[1.1fr_0.9fr]">
          <CustomerPanel title="Transaction PIN status" description="Your T-PIN is separate from the password used to sign in.">
            <div className="flex items-start gap-4 rounded-xl border border-default bg-surface-secondary p-4 sm:p-5">
              <span className={`grid h-12 w-12 shrink-0 place-items-center rounded-xl ${status.locked ? "bg-rose-100 text-rose-700 dark:bg-rose-950/40 dark:text-rose-300" : status.configured ? "bg-emerald-100 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300" : "bg-amber-100 text-amber-700 dark:bg-amber-950/40 dark:text-amber-300"}`}>{status.locked ? <ShieldX size={22} /> : status.configured ? <ShieldCheck size={22} /> : <KeyRound size={22} />}</span>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2"><h3 className="text-sm font-semibold">{status.locked ? "Transaction PIN temporarily locked" : status.configured ? "Transaction PIN configured" : "Transaction PIN setup required"}</h3><CustomerStatusPill value={status.locked ? "LOCKED" : status.configured ? "CONFIGURED" : "SETUP_REQUIRED"} /></div>
                <p className="mt-2 text-xs leading-5 text-muted">{status.locked ? "PIN-protected transactions are unavailable while the PIN is locked. Contact Bank Staff for assistance." : status.configured ? "Your T-PIN is configured and can be used to authorise supported banking transactions." : status.resetRequired ? "Bank Staff has required a PIN reset. Create a new six-digit T-PIN before using protected transactions." : "You will be asked to create a six-digit T-PIN the first time you attempt a protected transaction."}</p>
                {lockTime && <p className="mt-3 flex items-center gap-2 text-[11px] text-muted"><Clock3 size={14} /> Lock recorded until {lockTime}</p>}
              </div>
            </div>
            {!status.configured && (
              <Link href="/setup-pin?callbackUrl=%2F%3Fsection%3Dsecurity" className="mt-5 inline-flex items-center gap-2 rounded-xl bg-[#142b4a] px-4 py-3 text-xs font-semibold text-white transition hover:bg-[#1d3c60] dark:bg-[#d4b878] dark:text-[#142b4a]">
                <LockKeyhole size={15} /> Set up transaction PIN
              </Link>
            )}
          </CustomerPanel>

          <CustomerPanel title="How transaction security works" description="A few important points about your banking PIN.">
            <div className="space-y-4">
              <SecurityPoint title="Separate from your sign-in password" detail="Your six-digit T-PIN is used only for supported banking transaction authorisation." />
              <SecurityPoint title="Never share your PIN" detail="Bank employees should never ask you to disclose your T-PIN, including during support calls." />
              <SecurityPoint title="Locked PINs need assistance" detail="If your PIN is locked, contact Bank Staff through your branch support process. This portal does not provide a self-service unlock action." />
            </div>
          </CustomerPanel>
        </div>
      )}
    </div>
  );
}

function SecurityPoint({ title, detail }: { title: string; detail: string }) {
  return <div className="flex gap-3"><span className="grid h-8 w-8 shrink-0 place-items-center rounded-lg bg-accent-soft text-accent"><ShieldCheck size={16} /></span><div><p className="text-xs font-semibold">{title}</p><p className="mt-1 text-[11px] leading-5 text-muted">{detail}</p></div></div>;
}
