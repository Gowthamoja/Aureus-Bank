"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import {
  CheckCircle2,
  ClipboardList,
  RefreshCw,
  Search,
  WalletCards,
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

type AccountRecord = {
  accountId: string;
  customerId: string;
  customerName: string;
  email: string;
  phone?: string | null;
  accountNumber: string;
  accountType: string;
  balance: number | string;
  status: string;
  currency: string;
  createdAt: string;
};

type Mode = "applications" | "accounts";

type PendingAction =
  | { type: "REVIEW"; decision: "APPROVE" | "REJECT" }
  | { type: "STATUS"; action: "FREEZE" | "UNFREEZE" | "CLOSE" };

export function AccountOperationsWorkspace({
  initialMode = "applications",
}: {
  initialMode?: Mode;
}) {
  const [mode, setMode] = useState<Mode>(initialMode);
  const [query, setQuery] = useState("");
  const [submittedQuery, setSubmittedQuery] = useState("");
  const [page, setPage] = useState<ApiPage<AccountRecord> | null>(null);
  const [selected, setSelected] = useState<AccountRecord | null>(null);
  const [busy, setBusy] = useState(true);
  const [actionBusy, setActionBusy] = useState(false);
  const [detailsLoading, setDetailsLoading] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(null);
  const [actionReason, setActionReason] = useState("");
  const [closureConfirmation, setClosureConfirmation] = useState("");
  const [dialogError, setDialogError] = useState("");
  const detailsController = useRef<AbortController | null>(null);
  const listController = useRef<AbortController | null>(null);

  const load = useCallback(async (
    targetMode: Mode,
    term: string,
    targetPage = 0,
  ): Promise<boolean> => {
    listController.current?.abort();
    const controller = new AbortController();
    listController.current = controller;

    detailsController.current?.abort();
    detailsController.current = null;
    setDetailsLoading(false);
    setBusy(true);
    setError("");
    setNotice("");
    setSelected(null);

    try {
      const params = new URLSearchParams({
        page: String(targetPage),
        size: "10",
      });
      if (term) params.set("query", term);

      const endpoint = targetMode === "applications"
        ? "accounts/staff/applications"
        : "accounts/staff/accounts";

      const records = await employeeRequest<ApiPage<AccountRecord>>(
        `${endpoint}?${params.toString()}`,
        { signal: controller.signal },
      );

      if (listController.current !== controller) return false;
      setPage(records);
      return true;
    } catch (requestError) {
      if (
        !(requestError instanceof Error && requestError.name === "AbortError") &&
        listController.current === controller
      ) {
        setPage(null);
        setError(getErrorMessage(requestError));
      }
      return false;
    } finally {
      if (listController.current === controller) {
        listController.current = null;
        setBusy(false);
      }
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    listController.current?.abort();
    listController.current = controller;

    async function loadInitialRecords() {
      try {
        const params = new URLSearchParams({ page: "0", size: "10" });
        const endpoint = initialMode === "applications"
          ? "accounts/staff/applications"
          : "accounts/staff/accounts";
        const records = await employeeRequest<ApiPage<AccountRecord>>(
          `${endpoint}?${params.toString()}`,
          { signal: controller.signal },
        );
        if (active && listController.current === controller) setPage(records);
      } catch (requestError) {
        if (
          active &&
          listController.current === controller &&
          !(requestError instanceof Error && requestError.name === "AbortError")
        ) {
          setPage(null);
          setError(getErrorMessage(requestError));
        }
      } finally {
        if (active && listController.current === controller) {
          listController.current = null;
          setBusy(false);
        }
      }
    }

    void loadInitialRecords();
    return () => {
      active = false;
      controller.abort();
      if (listController.current === controller) listController.current = null;
    };
  }, [initialMode]);

  useEffect(() => () => {
    listController.current?.abort();
    detailsController.current?.abort();
  }, []);

  async function openDetails(item: AccountRecord) {
    detailsController.current?.abort();
    const controller = new AbortController();
    detailsController.current = controller;
    setSelected(null);
    setDetailsLoading(true);
    setError("");
    setNotice("");

    try {
      const details = await employeeRequest<AccountRecord>(
        `accounts/staff/accounts/${item.accountId}`,
        { signal: controller.signal },
      );
      if (detailsController.current === controller) setSelected(details);
    } catch (requestError) {
      if (
        !(requestError instanceof Error && requestError.name === "AbortError") &&
        detailsController.current === controller
      ) {
        setError(getErrorMessage(requestError));
      }
    } finally {
      if (detailsController.current === controller) {
        detailsController.current = null;
        setDetailsLoading(false);
      }
    }
  }

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const term = query.trim();

    if (mode === "accounts" && term.length > 0 && term.length < 2) {
      setError("Enter at least 2 characters to search customer accounts.");
      return;
    }

    setSubmittedQuery(term);
    void load(mode, term, 0);
  }

  function changeMode(nextMode: Mode) {
    if (actionBusy) return;
    setMode(nextMode);
    setQuery("");
    setSubmittedQuery("");
    setSelected(null);
    setPage(null);
    void load(nextMode, "", 0);
  }

  function requestReview(decision: "APPROVE" | "REJECT") {
    if (!selected || selected.status !== "PENDING" || actionBusy) return;
    setActionReason("");
    setClosureConfirmation("");
    setDialogError("");
    setPendingAction({ type: "REVIEW", decision });
  }

  function requestStatus(action: "FREEZE" | "UNFREEZE" | "CLOSE") {
    if (!selected || detailsLoading || actionBusy) return;

    const balance = Number(selected.balance);
    const allowed =
      (action === "FREEZE" && selected.status === "ACTIVE") ||
      (action === "UNFREEZE" && selected.status === "FROZEN") ||
      (action === "CLOSE" &&
        ["ACTIVE", "FROZEN"].includes(selected.status) &&
        Number.isFinite(balance) &&
        balance === 0);

    if (!allowed) {
      setError(action === "CLOSE"
        ? "An account can only be closed when it is active or frozen and its balance is exactly zero."
        : "This status action is not available for the account's current status.");
      return;
    }

    setActionReason("");
    setClosureConfirmation("");
    setDialogError("");
    setPendingAction({ type: "STATUS", action });
  }

  const reasonRequired = pendingAction?.type === "STATUS" ||
    (pendingAction?.type === "REVIEW" && pendingAction.decision === "REJECT");

  const dialogTitle = !pendingAction
    ? ""
    : pendingAction.type === "REVIEW"
      ? pendingAction.decision === "APPROVE"
        ? "Approve account application"
        : "Reject account application"
      : pendingAction.action === "FREEZE"
        ? "Freeze customer account"
        : pendingAction.action === "UNFREEZE"
          ? "Unfreeze customer account"
          : "Close customer account";

  const dialogDescription = !pendingAction
    ? ""
    : pendingAction.type === "REVIEW"
      ? pendingAction.decision === "APPROVE"
        ? `You are about to approve the application for account ending ${selected?.accountNumber.slice(-4) ?? "—"}. The account will become active.`
        : `You are about to reject the application for account ending ${selected?.accountNumber.slice(-4) ?? "—"}. This decision will be recorded in the audit trail.`
      : pendingAction.action === "FREEZE"
        ? `Account ending ${selected?.accountNumber.slice(-4) ?? "—"} will be frozen. Transactions requiring an active account will no longer be allowed.`
        : pendingAction.action === "UNFREEZE"
          ? `Account ending ${selected?.accountNumber.slice(-4) ?? "—"} will become active again.`
          : `Account ending ${selected?.accountNumber.slice(-4) ?? "—"} will be permanently closed. The backend will also verify that no pending or held transactions remain.`;

  async function confirmAction() {
    if (!pendingAction || !selected || actionBusy) return;

    const trimmedReason = actionReason.trim();
    if (
      pendingAction.type === "STATUS" &&
      pendingAction.action === "CLOSE" &&
      closureConfirmation.trim() !== selected.accountNumber.slice(-4)
    ) {
      setDialogError("Enter the last four digits of the account number to confirm permanent closure.");
      return;
    }
    if (reasonRequired && trimmedReason.length < 3) {
      setDialogError("Enter a reason containing at least 3 characters.");
      return;
    }
    if (trimmedReason.length > 500) {
      setDialogError("The reason cannot exceed 500 characters.");
      return;
    }

    setActionBusy(true);
    setDialogError("");
    setError("");
    setNotice("");

    try {
      if (pendingAction.type === "REVIEW") {
        await employeeRequest(`accounts/${selected.accountId}/review`, {
          method: "POST",
          body: JSON.stringify({
            decision: pendingAction.decision,
            ...(trimmedReason ? { reason: trimmedReason } : {}),
          }),
        });
      } else {
        await employeeRequest(`accounts/${selected.accountId}/status`, {
          method: "POST",
          body: JSON.stringify({
            action: pendingAction.action,
            reason: trimmedReason,
          }),
        });
      }

      const completedMessage = pendingAction.type === "REVIEW"
        ? `Account application ${pendingAction.decision === "APPROVE" ? "approved" : "rejected"}.`
        : `Account ${pendingAction.action.toLowerCase()} operation completed.`;

      setPendingAction(null);
      setActionReason("");
      const refreshed = await load(mode, submittedQuery, page?.number ?? 0);
      setNotice(refreshed
        ? completedMessage
        : `${completedMessage} The list could not be refreshed; use Refresh to retrieve the latest records.`);
    } catch (requestError) {
      setDialogError(getErrorMessage(requestError));
    } finally {
      setActionBusy(false);
    }
  }

  const confirmLabel = pendingAction?.type === "REVIEW"
    ? pendingAction.decision === "APPROVE" ? "Approve application" : "Reject application"
    : pendingAction?.type === "STATUS"
      ? pendingAction.action === "CLOSE" ? "Close account"
        : pendingAction.action === "FREEZE" ? "Freeze account" : "Unfreeze account"
      : "Confirm";

  const dialogTone = pendingAction?.type === "REVIEW"
    ? pendingAction.decision === "REJECT" ? "danger" : "primary"
    : pendingAction?.type === "STATUS"
      ? pendingAction.action === "CLOSE" ? "danger"
        : pendingAction.action === "FREEZE" ? "warning" : "primary"
      : "primary";

  return (
    <div className="space-y-5">
      <section className="rounded-[22px] border border-[#e2e7ed] bg-white p-5 dark:border-[#29384c] dark:bg-[#101d2d] sm:p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#a88443]">Customer accounts · branch servicing</p>
            <h2 className="mt-1.5 font-serif text-2xl text-[#17283d] dark:text-[#edf1f7]">Account operations</h2>
            <p className="mt-2 max-w-2xl text-xs leading-5 text-slate-500 dark:text-slate-400">
              Review new account applications and manage existing accounts through controlled, reason-recorded staff operations.
            </p>
          </div>
          <span className="grid h-11 w-11 place-items-center rounded-xl bg-[#f6f0e4] text-[#9b742d] dark:bg-[#40351f] dark:text-[#e5c477]">
            <WalletCards size={20} />
          </span>
        </div>

        <div className="mt-5 inline-flex rounded-xl border border-[#e2e7ed] bg-slate-50 p-1 dark:border-[#34445a] dark:bg-[#0c1726]">
          <button
            type="button"
            onClick={() => changeMode("applications")}
            className={`rounded-lg px-4 py-2 text-[10px] font-semibold ${mode === "applications" ? "bg-[#d4b878] text-[#142b4a] shadow" : "text-slate-500 dark:text-slate-300"}`}
          >
            <ClipboardList size={13} className="mr-1.5 inline" /> Applications
          </button>
          <button
            type="button"
            onClick={() => changeMode("accounts")}
            className={`rounded-lg px-4 py-2 text-[10px] font-semibold ${mode === "accounts" ? "bg-[#d4b878] text-[#142b4a] shadow" : "text-slate-500 dark:text-slate-300"}`}
          >
            <Search size={13} className="mr-1.5 inline" /> Account directory
          </button>
        </div>

        <form onSubmit={submitSearch} className="mt-4 flex flex-col gap-2 sm:flex-row">
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder={mode === "applications"
              ? "Search pending applications (name, email, phone, account)…"
              : "Search by customer, email, phone or account number…"}
            className="min-h-11 min-w-0 flex-1 rounded-xl border border-[#dce2e9] bg-white px-4 text-xs text-[#17283d] outline-none focus:border-[#c6a15b] dark:border-[#34445a] dark:bg-[#0c1726] dark:text-white"
          />
          <button
            disabled={busy || actionBusy}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-5 text-xs font-bold text-white hover:bg-[#1d3c60] disabled:opacity-50"
          >
            <Search size={14} /> {busy ? "Loading…" : "Search"}
          </button>
          <button
            type="button"
            onClick={() => void load(mode, submittedQuery, 0)}
            disabled={busy || actionBusy}
            aria-label="Refresh account records"
            title="Refresh"
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-[#dce2e9] px-4 text-xs font-semibold text-slate-600 hover:border-[#c6a15b] disabled:opacity-50 dark:border-[#34445a] dark:text-slate-300"
          >
            <RefreshCw size={13} />
          </button>
        </form>
      </section>

      {error && <EmployeeError message={error} />}
      {notice && (
        <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-200">
          <CheckCircle2 size={14} className="mr-2 inline" /> {notice}
        </div>
      )}

      <WorkspaceNotice kind="info">
        Verify the customer&apos;s identity and supporting documents through approved branch procedures before approving an application or changing an account&apos;s status. All status changes require a recorded reason.
      </WorkspaceNotice>

      <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.15fr)_minmax(300px,.85fr)]">
        <StaffPanel
          title={mode === "applications" ? "Pending applications" : "Customer account directory"}
          description={page ? `${page.totalElements} matching records` : "Search the authorized account records."}
        >
          {!page ? (
            <EmptyState title="No account records loaded" description="Search or refresh to retrieve account records." />
          ) : page.content.length === 0 ? (
            <EmptyState title="No matching accounts" description="Try another search term or check back later." />
          ) : (
            <div className="space-y-2">
              {page.content.map((item) => (
                <button
                  key={item.accountId}
                  type="button"
                  onClick={() => void openDetails(item)}
                  disabled={busy || actionBusy}
                  className={`w-full rounded-xl border p-3 text-left transition sm:p-4 disabled:cursor-not-allowed disabled:opacity-60 ${selected?.accountId === item.accountId ? "border-[#c6a15b] bg-[#fbf8f1] dark:bg-[#292519]/40" : "border-default hover:border-accent/60 hover:bg-surface-secondary/50"}`}
                >
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-xs font-semibold text-foreground">{item.customerName}</p>
                      <p className="mt-1 truncate text-[10px] text-muted">{item.email} · {item.phone || "No phone recorded"}</p>
                      <p className="mt-1 font-mono text-[10px] text-muted">{item.accountNumber}</p>
                    </div>
                    <div className="text-right">
                      <StatusPill value={item.status} />
                      <p className="mt-2 text-xs font-semibold text-foreground">{formatMoney(item.balance)}</p>
                    </div>
                  </div>
                  <div className="mt-3 flex flex-wrap justify-between gap-2 border-t border-default pt-2 text-[9px] text-muted">
                    <span>{humanize(item.accountType)} · {item.currency}</span>
                    <span>{formatDate(item.createdAt)}</span>
                  </div>
                </button>
              ))}
            </div>
          )}
          {page && (
            <div className="mt-4">
              <WorkspacePagination
                page={page}
                onPageChange={(nextPage) => void load(mode, submittedQuery, nextPage)}
                disabled={busy || actionBusy}
              />
            </div>
          )}
        </StaffPanel>

        <StaffPanel
          title="Account dossier"
          description={selected ? "Selected customer account details and available actions." : "Select an account to review its details and actions."}
        >
          {detailsLoading ? (
            <p className="py-10 text-center text-xs text-muted">Loading the audited account dossier…</p>
          ) : !selected ? (
            <EmptyState title="No account selected" description="Choose an application or account from the list to load its audited details." />
          ) : (
            <div className="space-y-4">
              <div className="rounded-xl bg-surface-secondary p-4">
                <p className="text-[9px] font-bold uppercase tracking-wider text-muted">Account number</p>
                <p className="mt-2 font-mono text-lg font-semibold text-foreground">{selected.accountNumber}</p>
                <p className="mt-1 text-[10px] text-muted">{humanize(selected.accountType)} · Opened {formatDate(selected.createdAt)}</p>
              </div>

              <dl className="space-y-3">
                {[
                  ["Customer", selected.customerName],
                  ["Email", selected.email],
                  ["Phone", selected.phone || "Not recorded"],
                  ["Balance", formatMoney(selected.balance)],
                  ["Status", humanize(selected.status)],
                  ["Account reference", selected.accountId],
                ].map(([label, value]) => (
                  <div key={label} className="border-b border-default pb-2 last:border-0">
                    <dt className="text-[9px] font-semibold uppercase tracking-wider text-muted">{label}</dt>
                    <dd className="mt-1 break-all text-xs text-foreground">{value}</dd>
                  </div>
                ))}
              </dl>

              {mode === "applications" && selected.status === "PENDING" && (
                <div className="grid grid-cols-2 gap-2 border-t border-default pt-4">
                  <button
                    type="button"
                    disabled={actionBusy || detailsLoading}
                    onClick={() => requestReview("APPROVE")}
                    className="rounded-xl bg-emerald-600 px-3 py-3 text-xs font-bold text-white hover:bg-emerald-700 disabled:opacity-50"
                  >
                    Approve account
                  </button>
                  <button
                    type="button"
                    disabled={actionBusy || detailsLoading}
                    onClick={() => requestReview("REJECT")}
                    className="rounded-xl border border-rose-200 px-3 py-3 text-xs font-bold text-rose-700 hover:bg-rose-50 dark:border-rose-900 dark:text-rose-300 disabled:opacity-50"
                  >
                    Reject application
                  </button>
                </div>
              )}

              {mode === "accounts" && (
                <div className="space-y-2 border-t border-default pt-4">
                  <p className="text-[9px] font-bold uppercase tracking-wider text-muted">Account status controls</p>
                  <div className="grid grid-cols-2 gap-2">
                    {selected.status === "ACTIVE" && (
                      <button
                        type="button"
                        disabled={actionBusy || detailsLoading}
                        onClick={() => requestStatus("FREEZE")}
                        className="rounded-xl border border-amber-300 px-3 py-3 text-xs font-bold text-amber-700 hover:bg-amber-50 disabled:opacity-50"
                      >
                        Freeze account
                      </button>
                    )}
                    {selected.status === "FROZEN" && (
                      <button
                        type="button"
                        disabled={actionBusy || detailsLoading}
                        onClick={() => requestStatus("UNFREEZE")}
                        className="rounded-xl border border-emerald-300 px-3 py-3 text-xs font-bold text-emerald-700 hover:bg-emerald-50 disabled:opacity-50"
                      >
                        Unfreeze account
                      </button>
                    )}
                    {["ACTIVE", "FROZEN"].includes(selected.status) && (
                      <button
                        type="button"
                        disabled={actionBusy || detailsLoading || !Number.isFinite(Number(selected.balance)) || Number(selected.balance) !== 0}
                        title={Number(selected.balance) !== 0 ? "Account must have zero balance before closure" : "Close account"}
                        onClick={() => requestStatus("CLOSE")}
                        className="rounded-xl border border-rose-200 px-3 py-3 text-xs font-bold text-rose-700 hover:bg-rose-50 disabled:opacity-50"
                      >
                        Close account
                      </button>
                    )}
                  </div>

                  {["ACTIVE", "FROZEN"].includes(selected.status) && Number(selected.balance) !== 0 ? (
                    <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-[10px] leading-5 text-amber-800 dark:border-amber-900 dark:bg-amber-950/30 dark:text-amber-200">
                      Closure is unavailable while the account has a balance of {formatMoney(selected.balance)}. The balance must be exactly INR 0.00.
                    </p>
                  ) : null}

                  {["ACTIVE", "FROZEN"].includes(selected.status) && Number(selected.balance) === 0 ? (
                    <p className="rounded-lg border border-sky-200 bg-sky-50 px-3 py-2 text-[10px] leading-5 text-sky-800 dark:border-sky-900 dark:bg-sky-950/30 dark:text-sky-200">
                      The server performs an additional check for pending or fraud-held transactions before allowing closure.
                    </p>
                  ) : null}

                  {!["ACTIVE", "FROZEN"].includes(selected.status) ? (
                    <p className="text-[10px] text-muted">
                      No status actions are available for an account in {humanize(selected.status)} status. Pending applications must be handled in Account Applications.
                    </p>
                  ) : null}
                </div>
              )}
            </div>
          )}
        </StaffPanel>
      </div>

      <EmployeeConfirmDialog
        open={pendingAction !== null}
        title={dialogTitle}
        description={dialogDescription}
        confirmLabel={confirmLabel}
        tone={dialogTone}
        busy={actionBusy}
        confirmDisabled={
          pendingAction?.type === "STATUS" &&
          pendingAction.action === "CLOSE" &&
          closureConfirmation.trim() !== selected?.accountNumber.slice(-4)
        }
        onConfirm={() => void confirmAction()}
        onCancel={() => {
          if (actionBusy) return;
          setPendingAction(null);
          setActionReason("");
          setClosureConfirmation("");
          setDialogError("");
        }}
      >
        {pendingAction?.type === "STATUS" && pendingAction.action === "CLOSE" ? (
          <div className="rounded-xl border border-rose-200 bg-rose-50 px-3 py-3 text-[11px] leading-5 text-rose-800 dark:border-rose-900 dark:bg-rose-950/30 dark:text-rose-200">
            This is a permanent account status change. Closure is rejected by the server if the account has a non-zero balance or unresolved pending/held transactions.
          </div>
        ) : null}

        {pendingAction?.type === "STATUS" && pendingAction.action === "CLOSE" ? (
          <label className="block text-xs font-semibold text-foreground">
            Type the account&apos;s last four digits to confirm
            <input
              value={closureConfirmation}
              onChange={(event) => {
                setClosureConfirmation(event.target.value.replace(/\D/g, "").slice(0, 4));
                setDialogError("");
              }}
              inputMode="numeric"
              autoComplete="off"
              maxLength={4}
              placeholder="Last 4 digits"
              className="mt-1.5 min-h-11 w-full rounded-xl border border-default bg-background px-3 py-2 text-sm font-mono text-foreground outline-none focus:border-accent"
            />
          </label>
        ) : null}

        {reasonRequired ? (
          <label className="block text-xs font-semibold text-foreground">
            {pendingAction?.type === "REVIEW" ? "Rejection reason" : "Reason for status change"}
            <span className="ml-1 text-rose-600">*</span>
            <textarea
              value={actionReason}
              onChange={(event) => {
                setActionReason(event.target.value);
                setDialogError("");
              }}
              minLength={3}
              maxLength={500}
              rows={4}
              required
              placeholder={pendingAction?.type === "REVIEW"
                ? "Explain why this application cannot be approved…"
                : "Record the customer request, risk concern or operational reason…"}
              className="mt-1.5 w-full resize-y rounded-xl border border-default bg-background px-3 py-2.5 text-xs font-normal text-foreground outline-none focus:border-accent"
            />
            <span className="mt-1 block text-right text-[9px] font-normal text-muted">{actionReason.length}/500</span>
          </label>
        ) : null}

        {dialogError ? <p role="alert" className="rounded-lg bg-rose-50 px-3 py-2 text-[11px] text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{dialogError}</p> : null}
      </EmployeeConfirmDialog>
    </div>
  );
}
