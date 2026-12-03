"use client";

import { useEffect, useRef, useState } from "react";
import {
  CheckCircle2,
  LockKeyhole,
  Search,
  ShieldCheck,
  UserRound,
  UnlockKeyhole,
} from "lucide-react";
import {
  employeeRequest,
  formatDate,
  formatMoney,
  getErrorMessage,
  humanize,
  type ApiPage,
} from "@/lib/employee-api";
import {
  EmployeeConfirmDialog,
  EmployeeError,
  EmptyState,
  StatusPill,
} from "@/components/employees/shared/employee-ui";
import {
  StaffPanel,
  WorkspaceNotice,
  WorkspacePagination,
} from "./bank-staff-workspace-ui";

type CustomerSummary = {
  customerId: string;
  firstName: string;
  lastName: string;
  email: string;
  phone?: string | null;
  userStatus: string;
  accountCount: number;
};

type CustomerAccount = {
  accountId: string;
  accountNumber: string;
  accountType: string;
  balance: number | string;
  status: string;
  currency: string;
  createdAt: string;
};

type AccountLookup = {
  customerId: string;
  accountNumber: string;
};

type CustomerDetails = Omit<CustomerSummary, "accountCount"> & {
  transactionPinConfigured: boolean;
  transactionPinLocked: boolean;
  transactionPinLockedUntil?: string | null;
  transactionPinResetRequired: boolean;
  accounts: CustomerAccount[];
};

type PinAction = "reset" | "unlock";

function getCustomerName(customer: Pick<CustomerSummary, "firstName" | "lastName">) {
  return [customer.firstName, customer.lastName].filter(Boolean).join(" ") || "Customer";
}

function maskAccountNumber(value: string) {
  return `•••• ${value.slice(-4)}`;
}

export function CustomerSupportWorkspace() {
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<ApiPage<CustomerSummary> | null>(null);
  const [selected, setSelected] = useState<CustomerDetails | null>(null);
  const [busy, setBusy] = useState(false);
  const [detailsLoading, setDetailsLoading] = useState(false);
  const [actionBusy, setActionBusy] = useState<PinAction | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [resetReason, setResetReason] = useState("");
  const [showResetForm, setShowResetForm] = useState(false);
  const [pendingPinAction, setPendingPinAction] = useState<PinAction | null>(null);
  const [pinDialogError, setPinDialogError] = useState("");
  const detailsController = useRef<AbortController | null>(null);

  async function searchCustomers(targetPage = 0) {
    if (actionBusy !== null) return;
    const term = query.trim();
    if (term.length < 2) {
      setError("Enter at least 2 characters to search for a customer.");
      return;
    }

    detailsController.current?.abort();
    detailsController.current = null;
    setDetailsLoading(false);
    setBusy(true);
    setError("");
    setNotice("");
    setSelected(null);
    setShowResetForm(false);

    try {
      const params = new URLSearchParams({
        query: term,
        page: String(targetPage),
        size: "10",
      });

      // Bank account numbers are 12 digits; route these searches to the account directory.
      if (/^\d{12}$/.test(term)) {
        const accountResponse = await employeeRequest<ApiPage<AccountLookup>>(
          `accounts/staff/accounts?${params.toString()}`,
        );
        const account = accountResponse.content.find(
          (item) => item.accountNumber === term,
        );

        if (!account) {
          setResults({
            content: [],
            totalElements: 0,
            totalPages: 0,
            number: 0,
            size: 10,
            first: true,
            last: true,
          });
          return;
        }

        setResults(null);
        await openCustomer(account.customerId);
        return;
      }

      const response = await employeeRequest<ApiPage<CustomerSummary>>(
        `customers/staff/lookup?${params.toString()}`,
      );
      setResults(response);
    } catch (requestError) {
      setResults(null);
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  async function openCustomer(customerId: string) {
    detailsController.current?.abort();
    const controller = new AbortController();
    detailsController.current = controller;
    setDetailsLoading(true);
    setSelected(null);
    setError("");
    setNotice("");
    setShowResetForm(false);
    setResetReason("");

    try {
      const details = await employeeRequest<CustomerDetails>(
        `customers/staff/${customerId}`,
        { signal: controller.signal },
      );
      if (detailsController.current === controller) setSelected(details);
    } catch (requestError) {
      if (!(requestError instanceof Error && requestError.name === "AbortError") &&
          detailsController.current === controller) {
        setError(getErrorMessage(requestError));
      }
    } finally {
      if (detailsController.current === controller) {
        detailsController.current = null;
        setDetailsLoading(false);
      }
    }
  }

  useEffect(() => () => detailsController.current?.abort(), []);

  function performPinAction(action: PinAction, reason?: string) {
    if (!selected || actionBusy !== null) return;

    if (action === "reset" && !reason?.trim()) {
      setError("A reason is required to authorize a Transaction PIN reset.");
      return;
    }
    if (action === "unlock" && !selected.transactionPinLocked) {
      setError("This customer's Transaction PIN is not currently locked.");
      return;
    }

    setError("");
    setNotice("");
    setPinDialogError("");
    setPendingPinAction(action);
  }

  async function confirmPinAction() {
    if (!selected || !pendingPinAction || actionBusy !== null) return;

    const action = pendingPinAction;
    const reason = resetReason.trim();
    setActionBusy(action);
    setError("");
    setNotice("");

    try {
      const response = await employeeRequest<{ message?: string }>(
        `customers/${selected.customerId}/pin/${action}`,
        {
          method: "POST",
          ...(action === "reset"
            ? { body: JSON.stringify({ reason }) }
            : {}),
        },
      );

      setNotice(response?.message || (
        action === "reset"
          ? "Transaction PIN reset authorized. The customer must set up a new PIN."
          : "Transaction PIN unlocked successfully."
      ));
      setShowResetForm(false);
      setResetReason("");
      setPendingPinAction(null);
      setPinDialogError("");

      try {
        const refreshed = await employeeRequest<CustomerDetails>(
          `customers/staff/${selected.customerId}`,
        );
        setSelected(refreshed);
      } catch (refreshError) {
        setError(
          `The PIN operation succeeded, but customer details could not be refreshed: ${getErrorMessage(refreshError)}`,
        );
      }
    } catch (requestError) {
      setPinDialogError(getErrorMessage(requestError));
    } finally {
      setActionBusy(null);
    }
  }

  const pinStatus = !selected
    ? "Unknown"
    : selected.transactionPinResetRequired
      ? "Reset required"
      : selected.transactionPinLocked
        ? "Locked"
        : selected.transactionPinConfigured
          ? "Configured"
          : "Not configured";

  return (
    <div className="space-y-5">
      <section className="rounded-[22px] bg-[linear-gradient(112deg,#10243d_0%,#183858_58%,#31516b_100%)] p-6 text-white shadow-lg sm:p-7">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#e7ce9b]">Customer care · secure servicing</p>
            <h2 className="mt-2 font-serif text-2xl sm:text-3xl">Customer support desk</h2>
            <p className="mt-2 max-w-xl text-xs leading-5 text-white/65">
              Locate a customer record, inspect their account summary and assist with authorized Transaction PIN support.
            </p>
          </div>
          <span className="grid h-12 w-12 place-items-center rounded-2xl border border-white/15 bg-white/[0.07] text-[#e7ce9b]">
            <UserRound size={22} />
          </span>
        </div>
      </section>

      <WorkspaceNotice kind="info">
        Verify the customer&apos;s identity and the legitimacy of the support request using approved branch procedures before viewing customer details or changing PIN security status. Never ask the customer to disclose their PIN, password or OTP.
      </WorkspaceNotice>

      {error && <EmployeeError message={error} />}
      {notice && (
        <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-200">
          <CheckCircle2 size={14} className="mr-2 inline" />
          {notice}
        </div>
      )}

      <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.05fr)_minmax(300px,.95fr)]">
        <StaffPanel
          title="Find a customer"
          description="Search by customer name, email, registered phone number or account number."
        >
          <form
            onSubmit={(event) => { event.preventDefault(); void searchCustomers(0); }}
            className="flex flex-col gap-2 sm:flex-row"
          >
            <input
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="Name, email, phone or 12-digit account number"
              className="min-h-11 min-w-0 flex-1 rounded-xl border border-default bg-surface px-4 text-xs text-foreground outline-none focus:border-accent"
            />
            <button
              disabled={busy || actionBusy !== null}
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-5 text-xs font-bold text-white hover:bg-[#1d3c60] disabled:opacity-50"
            >
              <Search size={14} />
              {busy ? "Searching…" : "Search customers"}
            </button>
          </form>

          <div className="mt-4 space-y-2">
            {busy && !results ? (
              <p className="py-8 text-center text-xs text-muted">Searching customer records…</p>
            ) : !results ? (
              <EmptyState
                title="Search for a customer"
                description="Matching customer records will appear here."
              />
            ) : results.content.length === 0 ? (
              <EmptyState
                title="No customer results"
                description="No customer or account matched this search. Check the details and try again."
              />
            ) : (
              results.content.map((customer) => (
                <button
                  key={customer.customerId}
                  type="button"
                  disabled={actionBusy !== null || detailsLoading}
                  onClick={() => void openCustomer(customer.customerId)}
                  className="w-full disabled:cursor-not-allowed disabled:opacity-50 rounded-xl border border-default p-3 text-left transition hover:border-accent/60 hover:bg-surface-secondary/50"
                >
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-xs font-semibold text-foreground">{getCustomerName(customer)}</p>
                      <p className="mt-1 truncate text-[10px] text-muted">{customer.email || "No email recorded"}</p>
                      <p className="mt-1 text-[10px] text-muted">{customer.phone || "No phone recorded"}</p>
                    </div>
                    <StatusPill value={customer.userStatus} />
                  </div>
                  <p className="mt-2 text-[9px] text-muted">
                    {customer.accountCount} linked account{customer.accountCount === 1 ? "" : "s"}
                  </p>
                </button>
              ))
            )}
          </div>

          {results && (
            <div className="mt-4">
              <WorkspacePagination
                page={results}
                onPageChange={(nextPage) => void searchCustomers(nextPage)}
                disabled={busy || actionBusy !== null}
              />
            </div>
          )}
        </StaffPanel>

        <StaffPanel
          title="Customer assistance"
          description="Customer contact, linked accounts and Transaction PIN security status."
        >
          {detailsLoading ? (
            <p className="py-10 text-center text-xs text-muted">Loading audited customer details…</p>
          ) : !selected ? (
            <EmptyState
              title="No customer selected"
              description="Choose a customer from the search results to view their support details."
            />
          ) : (
            <div className="space-y-4">
              <div className="rounded-xl bg-surface-secondary p-4">
                <div className="flex items-center gap-3">
                  <span className="grid h-11 w-11 place-items-center rounded-xl bg-[#f6f0e4] text-[#9b742d] dark:bg-[#40351f] dark:text-[#e5c477]">
                    <UserRound size={19} />
                  </span>
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-foreground">{getCustomerName(selected)}</p>
                    <p className="mt-0.5 truncate text-[10px] text-muted">{selected.email || "No email recorded"}</p>
                  </div>
                </div>
              </div>

              <dl className="grid grid-cols-2 gap-3">
                {[
                  ["Customer reference", selected.customerId],
                  ["Phone", selected.phone || "Not recorded"],
                  ["Email", selected.email || "Not recorded"],
                  ["User status", humanize(selected.userStatus)],
                  ["Linked accounts", String(selected.accounts.length)],
                  ["Transaction PIN", pinStatus],
                ].map(([label, value]) => (
                  <div key={label} className="min-w-0 rounded-xl border border-default p-3">
                    <dt className="text-[9px] font-semibold uppercase tracking-wider text-muted">{label}</dt>
                    <dd className="mt-1 break-all text-xs text-foreground">{value}</dd>
                  </div>
                ))}
              </dl>

              {selected.transactionPinLocked && selected.transactionPinLockedUntil && (
                <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-[10px] leading-5 text-amber-800 dark:border-amber-900 dark:bg-amber-950/30 dark:text-amber-200">
                  PIN lock expires: {formatDate(selected.transactionPinLockedUntil)}
                </p>
              )}
              {selected.transactionPinResetRequired && (
                <WorkspaceNotice kind="info">
                  A reset has already been authorized. The customer must configure a new Transaction PIN; another reset authorization is not available.
                </WorkspaceNotice>
              )}

              <div className="space-y-3 border-t border-default pt-4">
                <div className="flex items-center justify-between gap-3">
                  <p className="text-[9px] font-bold uppercase tracking-wider text-muted">Linked accounts</p>
                  <span className="text-[9px] text-muted">{selected.accounts.length} found</span>
                </div>
                {selected.accounts.length === 0 ? (
                  <p className="rounded-xl border border-dashed border-default p-3 text-xs text-muted">No linked accounts were returned for this customer.</p>
                ) : (
                  <div className="space-y-2">
                    {selected.accounts.map((account) => (
                      <div key={account.accountId} className="rounded-xl border border-default p-3">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <p className="font-mono text-xs font-semibold text-foreground">{maskAccountNumber(account.accountNumber)}</p>
                          <StatusPill value={account.status} />
                        </div>
                        <p className="mt-1 text-[10px] text-muted">
                          {humanize(account.accountType)} · {account.currency}
                        </p>
                        <p className="mt-1 text-xs font-semibold text-foreground">
                          {formatMoney(account.balance)}
                        </p>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              <div className="space-y-2 border-t border-default pt-4">
                <p className="text-[9px] font-bold uppercase tracking-wider text-muted">Transaction PIN assistance</p>

                {!selected.transactionPinResetRequired && (
                  <button
                    type="button"
                    disabled={actionBusy !== null || (!selected.transactionPinConfigured && !selected.transactionPinLocked)}
                    onClick={() => {
                      setShowResetForm((current) => !current);
                      setResetReason("");
                    }}
                    className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 text-xs font-bold text-white hover:bg-[#1d3c60] disabled:opacity-40"
                  >
                    <LockKeyhole size={14} />
                    Authorize PIN reset
                  </button>
                )}

                {showResetForm && !selected.transactionPinResetRequired && (
                  <form
                    onSubmit={(event) => {
                      event.preventDefault();
                      void performPinAction("reset", resetReason);
                    }}
                    className="space-y-2 rounded-xl border border-default bg-surface-secondary/60 p-3"
                  >
                    <label className="block text-[10px] font-semibold text-foreground">
                      Reset reason (required)
                      <textarea
                        required
                        minLength={3}
                        maxLength={500}
                        value={resetReason}
                        onChange={(event) => setResetReason(event.target.value)}
                        rows={3}
                        placeholder="Record why the customer requires a PIN reset…"
                        className="mt-1.5 w-full rounded-lg border border-default bg-background px-3 py-2 text-xs outline-none focus:border-accent"
                      />
                    </label>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={actionBusy !== null}
                        onClick={() => {
                          setShowResetForm(false);
                          setResetReason("");
                        }}
                        className="secondary-button flex-1 justify-center !py-2"
                      >
                        Cancel
                      </button>
                      <button
                        type="submit"
                        disabled={actionBusy !== null || resetReason.trim().length < 3}
                        className="primary-button flex-1 justify-center !py-2 disabled:opacity-50"
                      >
                        {actionBusy === "reset" ? "Authorizing…" : "Confirm reset"}
                      </button>
                    </div>
                  </form>
                )}

                <button
                  type="button"
                  disabled={actionBusy !== null || !selected.transactionPinLocked}
                  onClick={() => void performPinAction("unlock")}
                  className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl border border-default px-4 text-xs font-semibold text-foreground hover:border-accent disabled:opacity-40"
                >
                  <UnlockKeyhole size={14} />
                  {actionBusy === "unlock" ? "Unlocking…" : "Unlock Transaction PIN"}
                </button>
                {!selected.transactionPinLocked && (
                  <p className="text-[10px] text-muted">Unlock is available only while the PIN is locked.</p>
                )}
              </div>

              <div className="flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-[10px] text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-200">
                <ShieldCheck size={13} />
                Customer details are retrieved through an authenticated, audited staff endpoint.
              </div>
            </div>
          )}
        </StaffPanel>
      </div>

      <EmployeeConfirmDialog
        open={pendingPinAction !== null}
        title={pendingPinAction === "reset" ? "Authorize Transaction PIN reset" : "Unlock Transaction PIN"}
        description={
          pendingPinAction === "reset"
            ? `Authorize a PIN reset for ${selected ? getCustomerName(selected) : "this customer"}. The customer will be required to configure a new PIN.`
            : `Unlock the Transaction PIN for ${selected ? getCustomerName(selected) : "this customer"}.`
        }
        confirmLabel={pendingPinAction === "reset" ? "Authorize reset" : "Unlock PIN"}
        tone={pendingPinAction === "reset" ? "warning" : "primary"}
        busy={actionBusy !== null}
        onConfirm={() => void confirmPinAction()}
        onCancel={() => {
          if (actionBusy !== null) return;
          setPendingPinAction(null);
          setPinDialogError("");
        }}
      >
        {pinDialogError ? (
          <p role="alert" className="rounded-lg bg-rose-50 px-3 py-2 text-[11px] text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{pinDialogError}</p>
        ) : null}
        {pendingPinAction === "reset" ? (
          <div className="rounded-xl border border-default bg-surface-secondary p-3">
            <p className="text-[9px] font-bold uppercase tracking-wider text-muted">Recorded reset reason</p>
            <p className="mt-1.5 whitespace-pre-wrap text-xs leading-5 text-foreground">{resetReason.trim()}</p>
          </div>
        ) : null}
        <p className="text-[10px] leading-5 text-muted">
          Confirm that the customer&apos;s identity and support request have been verified through approved branch procedures. Never ask for or record the customer&apos;s existing PIN.
        </p>
      </EmployeeConfirmDialog>
    </div>
  );
}
