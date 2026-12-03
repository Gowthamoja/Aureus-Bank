"use client";

import { useEffect, useMemo, useState } from "react";
import { ArrowDownLeft, ArrowUpRight, ChevronLeft, ChevronRight, Filter, RefreshCw, Search, Wallet } from "lucide-react";
import { CustomerError, CustomerLoading, CustomerPageHeading, CustomerPanel, CustomerStatusPill, formatCustomerDate, formatCustomerMoney } from "@/components/customer/customer-ui";

type Transaction = {
  transactionId: string;
  transactionType: string;
  fromAccountNumber: string | null;
  toAccountNumber: string | null;
  amount: number | string;
  status: string;
  fraudStatus?: string | null;
  createdAt: string;
};

type TransactionPage = {
  content: Transaction[];
  number: number;
  size: number;
  totalPages: number;
  totalElements: number;
};

const PAGE_SIZE = 10;

async function readPage(response: Response): Promise<TransactionPage> {
  const body = await response.json().catch(() => null);
  if (!response.ok) {
    throw new Error(typeof body?.message === "string" ? body.message : "Unable to load transaction history.");
  }
  if (!body || !Array.isArray(body.content)) {
    throw new Error("The transaction service returned an unexpected response.");
  }
  return {
    content: body.content,
    number: Number(body.number ?? 0),
    size: Number(body.size ?? PAGE_SIZE),
    totalPages: Number(body.totalPages ?? 0),
    totalElements: Number(body.totalElements ?? body.content.length),
  };
}

export function CustomerTransactionsWorkspace() {
  const [pageIndex, setPageIndex] = useState(0);
  const [pageData, setPageData] = useState<{ pageIndex: number; data: TransactionPage } | null>(null);
  const [error, setError] = useState("");
  const [refreshKey, setRefreshKey] = useState(0);
  const [query, setQuery] = useState("");
  const [typeFilter, setTypeFilter] = useState("ALL");
  const [statusFilter, setStatusFilter] = useState("ALL");

  useEffect(() => {
    let current = true;
    async function load() {
      try {
        const response = await fetch(`/api/customer/transactions?page=${pageIndex}&size=${PAGE_SIZE}`, { cache: "no-store" });
        const data = await readPage(response);
        if (!current) return;
        setPageData({ pageIndex, data });
        setError("");
      } catch (cause) {
        if (current) setError(cause instanceof Error ? cause.message : "Unable to load transaction history.");
      }
    }
    void load();
    return () => { current = false; };
  }, [pageIndex, refreshKey]);

  const page = pageData?.pageIndex === pageIndex ? pageData.data : null;
  const visibleTransactions = useMemo(() => {
    const rows = page?.content ?? [];
    const normalizedQuery = query.trim().toLowerCase();
    return rows.filter((row) => {
      const matchesType = typeFilter === "ALL" || row.transactionType === typeFilter;
      const customerStatus = row.status === "PENDING" && row.fraudStatus === "HOLD"
        ? "ON_HOLD"
        : row.status;
      const matchesStatus = statusFilter === "ALL" || customerStatus === statusFilter;
      const matchesQuery = !normalizedQuery || [
        row.transactionId,
        row.transactionType,
        row.fromAccountNumber,
        row.toAccountNumber,
      ].some((value) => String(value ?? "").toLowerCase().includes(normalizedQuery));
      return matchesType && matchesStatus && matchesQuery;
    });
  }, [page, query, typeFilter, statusFilter]);

  const isLoading = !page && !error;

  function resetFilters() {
    setQuery("");
    setTypeFilter("ALL");
    setStatusFilter("ALL");
  }

  return (
    <div>
      <CustomerPageHeading
        eyebrow="ACCOUNT ACTIVITY"
        title="Transaction history"
        description="Review money movement across your Aureus accounts. Transaction history is loaded securely from your banking records."
        action={<button type="button" onClick={() => { setError(""); setRefreshKey((value) => value + 1); }} className="inline-flex items-center gap-2 rounded-xl border border-default bg-surface px-3.5 py-2.5 text-xs font-semibold hover:bg-surface-secondary"><RefreshCw size={14} /> Refresh</button>}
      />

      <CustomerPanel className="mb-5" title="Find a transaction" description="Search and filter the transactions on the currently loaded page. Use the page controls below to browse older activity.">
        <div className="grid gap-3 md:grid-cols-[minmax(0,1fr)_190px_190px_auto]">
          <label className="relative block">
            <span className="sr-only">Search current page</span>
            <Search size={16} className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-muted" />
            <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Reference or account number" className="w-full rounded-xl border border-default bg-background py-3 pl-10 pr-3 text-xs outline-none focus:border-[#c6a15b]" />
          </label>
          <select value={typeFilter} onChange={(event) => setTypeFilter(event.target.value)} className="rounded-xl border border-default bg-background px-3 py-3 text-xs outline-none focus:border-[#c6a15b]">
            <option value="ALL">All transaction types</option>
            <option value="DEPOSIT">Deposits</option>
            <option value="WITHDRAWAL">Withdrawals</option>
            <option value="TRANSFER">Transfers</option>
            <option value="LOAN_DISBURSEMENT">Loan disbursements</option>
            <option value="LOAN_REPAYMENT">Loan repayments</option>
          </select>
          <select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)} className="rounded-xl border border-default bg-background px-3 py-3 text-xs outline-none focus:border-[#c6a15b]">
            <option value="ALL">All statuses</option>
            <option value="COMPLETED">Completed</option>
            <option value="ON_HOLD">On hold</option>
            <option value="PENDING">Pending</option>
            <option value="FAILED">Failed / rejected</option>
          </select>
          <button type="button" onClick={resetFilters} className="inline-flex items-center justify-center gap-2 rounded-xl border border-default px-3 py-3 text-xs font-semibold text-muted hover:bg-surface-secondary"><Filter size={14} /> Clear</button>
        </div>
      </CustomerPanel>

      {error ? <CustomerError message={error} onRetry={() => { setError(""); setRefreshKey((value) => value + 1); }} /> : isLoading ? <CustomerLoading label="Retrieving your transaction history…" /> : (
        <CustomerPanel title="Your transactions" description={page ? `${page.totalElements.toLocaleString("en-IN")} recorded transactions` : "Your account activity"}>
          {visibleTransactions.length === 0 ? (
            <div className="flex min-h-44 flex-col items-center justify-center rounded-xl border border-dashed border-default px-5 text-center">
              <Wallet size={23} className="text-muted" />
              <p className="mt-3 text-sm font-semibold">{page?.content.length ? "No matching transactions" : "No transactions recorded yet"}</p>
              <p className="mt-1 max-w-sm text-xs leading-5 text-muted">{page?.content.length ? "Try changing the search term or filters." : "Deposits, withdrawals, transfers and loan repayments will appear here when recorded."}</p>
              {page?.content.length ? <button type="button" onClick={resetFilters} className="mt-3 text-xs font-semibold text-[#9b742d]">Clear filters</button> : null}
            </div>
          ) : (
            <>
              <div className="space-y-2">
                {visibleTransactions.map((transaction) => {
                  const deposit = transaction.transactionType === "DEPOSIT";
                  const Icon = deposit ? ArrowDownLeft : ArrowUpRight;
                  return (
                    <article key={transaction.transactionId} className="grid gap-3 rounded-xl border border-default p-4 sm:grid-cols-[minmax(0,1.4fr)_minmax(0,1fr)_auto] sm:items-center">
                      <div className="flex min-w-0 items-center gap-3">
                        <span className={`grid h-10 w-10 shrink-0 place-items-center rounded-xl ${deposit ? "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/30 dark:text-emerald-300" : "bg-[#edf3fa] text-[#557ba7] dark:bg-[#20364f] dark:text-[#a7c5e7]"}`}><Icon size={18} /></span>
                        <div className="min-w-0">
                          <p className="truncate text-xs font-semibold">{transaction.transactionType.replaceAll("_", " ")}</p>
                          <p className="mt-1 truncate text-[10px] text-muted">Reference · {transaction.transactionId}</p>
                        </div>
                      </div>
                      <div className="min-w-0 text-[10px] leading-5 text-muted">
                        <p>{formatCustomerDate(transaction.createdAt)}</p>
                        <p className="truncate">{deposit ? `Bank Cash Account${transaction.status === "PENDING" ? " · pending posting" : transaction.status === "COMPLETED" ? " · posted" : " · not posted"}` : transaction.fromAccountNumber || "—"} <span className="px-1">→</span> {transaction.toAccountNumber || "—"}</p>
                      </div>
                      <div className="flex items-center justify-between gap-3 sm:justify-end">
                        <div className="text-right">
                          <p className="text-sm font-semibold">{formatCustomerMoney(transaction.amount)}</p>
                          <div className="mt-1">
                            <CustomerStatusPill
                              value={transaction.status === "PENDING" && transaction.fraudStatus === "HOLD" ? "ON_HOLD" : transaction.status}
                            />
                          </div>
                          {transaction.status === "PENDING" && transaction.fraudStatus === "HOLD" ? (
                            <p className="mt-1 max-w-44 text-[9px] leading-4 text-amber-700 dark:text-amber-300">
                              Awaiting bank security review. No money has been transferred yet.
                            </p>
                          ) : transaction.status === "FAILED" && transaction.fraudStatus === "HOLD" ? (
                            <p className="mt-1 max-w-44 text-[9px] leading-4 text-muted">
                              Rejected after review. No money was transferred.
                            </p>
                          ) : null}
                        </div>
                      </div>
                    </article>
                  );
                })}
              </div>

              <div className="mt-5 flex flex-col gap-3 border-t border-default pt-4 sm:flex-row sm:items-center sm:justify-between">
                <p className="text-[11px] text-muted">Page {page ? page.number + 1 : 1} of {Math.max(page?.totalPages ?? 1, 1)} · Showing {visibleTransactions.length} filtered records on this page</p>
                <div className="flex items-center gap-2">
                  <button type="button" onClick={() => { setError(""); setPageIndex((value) => Math.max(0, value - 1)); }} disabled={!page || page.number <= 0} className="inline-flex items-center gap-1 rounded-lg border border-default px-3 py-2 text-xs font-semibold disabled:opacity-40"><ChevronLeft size={14} /> Previous</button>
                  <button type="button" onClick={() => { setError(""); setPageIndex((value) => value + 1); }} disabled={!page || page.number + 1 >= page.totalPages} className="inline-flex items-center gap-1 rounded-lg border border-default px-3 py-2 text-xs font-semibold disabled:opacity-40">Next <ChevronRight size={14} /></button>
                </div>
              </div>
            </>
          )}
        </CustomerPanel>
      )}
    </div>
  );
}
