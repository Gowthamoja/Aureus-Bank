"use client";

import { useState } from "react";
import { ArrowDownLeft, ArrowLeftRight, ArrowUpRight, Search, WalletCards } from "lucide-react";
import { employeeRequest, formatDate, formatMoney, getErrorMessage, humanize, type ApiPage } from "@/lib/employee-api";
import { EmployeeError, EmptyState, StatusPill } from "@/components/employees/shared/employee-ui";
import { StaffPanel, WorkspaceNotice, WorkspacePagination } from "./bank-staff-workspace-ui";

type Transaction = {
  transactionId: string;
  transactionType: string;
  fromAccountNumber?: string | null;
  toAccountNumber?: string | null;
  amount: number | string;
  status: string;
  createdAt: string;
};

function maskAccountNumber(value?: string | null) {
  if (!value) return "Not provided";
  return `•••• ${value.slice(-4)}`;
}

function getSourceLabel(transaction: Transaction) {
  if (transaction.transactionType !== "DEPOSIT") {
    return maskAccountNumber(transaction.fromAccountNumber);
  }
  if (transaction.status === "PENDING") return "Bank Cash Account · pending posting";
  if (transaction.status === "COMPLETED") return "Bank Cash Account · posted";
  return "Bank Cash Account · not posted";
}

export function AccountActivityWorkspace() {
  const [accountNumber, setAccountNumber] = useState("");
  const [searchedAccount, setSearchedAccount] = useState("");
  const [result, setResult] = useState<ApiPage<Transaction> | null>(null);
  const [selected, setSelected] = useState<Transaction | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function search(event?: React.FormEvent<HTMLFormElement>, targetPage = 0) {
    event?.preventDefault();
    const value = (event ? accountNumber : searchedAccount).trim();
    if (!/^\d{12}$/.test(value)) {
      setError("Enter the 12-digit account number.");
      return;
    }
    setBusy(true);
    setError("");
    setSelected(null);
    try {
      const data = await employeeRequest<ApiPage<Transaction>>(`transactions/account/${value}?page=${targetPage}&size=10`);
      setResult(data);
      setSearchedAccount(value);
      setAccountNumber(value);
    } catch (e) {
      setResult(null);
      setError(getErrorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  function transactionIcon(type: string) {
    const normalized = type.toUpperCase();
    if (normalized.includes("DEPOSIT")) return ArrowDownLeft;
    if (normalized.includes("WITHDRAW")) return ArrowUpRight;
    return ArrowLeftRight;
  }

  return (
    <div className="space-y-5">
      <section className="relative isolate overflow-hidden rounded-[24px] bg-[linear-gradient(112deg,#10243d_0%,#183858_58%,#31516b_100%)] p-6 text-white shadow-lg sm:p-7">
        <div aria-hidden="true" className="absolute -right-16 -top-24 -z-10 h-64 w-64 rounded-full border border-white/10" />
        <div className="relative flex flex-col gap-5 sm:flex-row sm:items-end sm:justify-between">
          <div><p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#e7ce9b]">Customer service · account records</p><h2 className="mt-3 font-serif text-2xl sm:text-3xl">Account activity lookup</h2><p className="mt-2 max-w-xl text-xs leading-5 text-white/65">Retrieve transaction history for an account during a verified customer-support interaction.</p></div>
          <div className="grid h-12 w-12 shrink-0 place-items-center rounded-2xl border border-white/15 bg-white/[0.07] text-[#e7ce9b]"><WalletCards size={22} /></div>
        </div>
        <form onSubmit={(event) => void search(event, 0)} className="relative mt-6 flex flex-col gap-2 sm:flex-row">
          <label className="min-w-0 flex-1"><span className="sr-only">Account number</span><input inputMode="numeric" autoComplete="off" value={accountNumber} onChange={(e) => setAccountNumber(e.target.value.replace(/\D/g, "").slice(0, 12))} placeholder="Enter 12-digit account number" className="w-full rounded-xl border border-white/15 bg-white/[0.09] px-4 py-3 text-sm text-white outline-none placeholder:text-white/40 focus:border-[#e7ce9b]/70 focus:bg-white/[0.13]" /></label>
          <button disabled={busy} className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#e7ce9b] px-5 py-3 text-xs font-bold text-[#142b4a] transition hover:bg-[#f2dfb8] disabled:opacity-60"><Search size={15} /> {busy ? "Searching…" : "Search account"}</button>
        </form>
      </section>

      {error && <EmployeeError message={error} />}
      <WorkspaceNotice kind="info">Use this lookup only for a legitimate support purpose after following your branch&apos;s customer identity-verification procedure. The screen displays only the transaction fields returned by the banking service.</WorkspaceNotice>

      {result && <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.2fr)_minmax(280px,.8fr)]">
        <StaffPanel title="Transaction history" description={`Account ending ${searchedAccount.slice(-4)} · newest records first`}>
          <div className="mb-4 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-surface-secondary px-4 py-3"><div><p className="text-[9px] font-bold uppercase tracking-wider text-muted">Records returned</p><p className="mt-1 text-lg font-semibold tabular-nums text-foreground">{result.totalElements}</p></div><div className="text-right"><p className="text-[9px] text-muted">Account reference</p><p className="mt-1 font-mono text-xs font-semibold text-foreground">•••• {searchedAccount.slice(-4)}</p></div></div>
          {result.content.length === 0 ? <EmptyState title="No transaction history found" description="The banking service returned no transaction records for this account." /> : <div className="space-y-2">
            {result.content.map((item) => {
              const Icon = transactionIcon(item.transactionType);
              const active = selected?.transactionId === item.transactionId;
              return <button key={item.transactionId} type="button" onClick={() => setSelected(item)} className={`flex w-full items-center gap-3 rounded-xl border p-3 text-left transition sm:p-4 ${active ? "border-accent bg-accent-soft/40" : "border-default hover:border-accent/60 hover:bg-surface-secondary/60"}`}>
                <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-surface-secondary text-accent"><Icon size={17} /></span>
                <span className="min-w-0 flex-1"><span className="block text-xs font-semibold text-foreground">{humanize(item.transactionType)}</span><span className="mt-1 block truncate font-mono text-[9px] text-muted">{item.transactionId}</span><span className="mt-1 block text-[10px] text-muted">{formatDate(item.createdAt)}</span></span>
                <span className="shrink-0 text-right"><span className="block text-sm font-semibold tabular-nums text-foreground">{formatMoney(item.amount)}</span><span className="mt-1 inline-block"><StatusPill value={item.status} /></span></span>
              </button>;
            })}
          </div>}
          <div className="mt-4"><WorkspacePagination page={result} onPageChange={(next) => void search(undefined, next)} disabled={busy} /></div>
        </StaffPanel>

        <StaffPanel title="Transaction details" description={selected ? "Details returned for the selected transaction." : "Select a transaction to inspect its available details."}>
          {!selected ? <EmptyState title="No transaction selected" description="Choose a transaction from the history list." /> : <div className="space-y-4">
            <div className="rounded-xl bg-surface-secondary p-4"><p className="text-[9px] font-bold uppercase tracking-wider text-muted">Transaction amount</p><p className="mt-2 text-2xl font-semibold tracking-tight text-foreground">{formatMoney(selected.amount)}</p><p className="mt-1 text-[10px] text-muted">{humanize(selected.transactionType)}</p></div>
            <dl className="space-y-3">{[
              ["Transaction reference", selected.transactionId],
              ["Status", humanize(selected.status)],
              ["Created", formatDate(selected.createdAt)],
              ["From account", getSourceLabel(selected)],
              ["To account", maskAccountNumber(selected.toAccountNumber)],
            ].map(([label, value]) => <div key={label} className="flex flex-col gap-1 border-b border-default pb-3 last:border-0"><dt className="text-[9px] font-semibold uppercase tracking-wider text-muted">{label}</dt><dd className={`break-all text-xs text-foreground ${label.includes("reference") || label.includes("account") ? "font-mono" : "font-medium"}`}>{value}</dd></div>)}</dl>
          </div>}
        </StaffPanel>
      </div>}
    </div>
  );
}
