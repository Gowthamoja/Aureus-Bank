"use client";

import {
  useCallback,
  useEffect,
  useMemo,
  useState,
  type FormEvent,
} from "react";
import {
  ArrowLeft,
  ArrowRight,
  FileCheck2,
  FilePlus2,
  FileText,
  RefreshCw,
  Search,
  Scale,
  Send,
  ShieldCheck,
  ChevronDown,
} from "lucide-react";
import {
  employeeRequest,
  getErrorMessage,
  type ApiPage,
} from "@/lib/employee-api";
import {
  EmployeeConfirmDialog,
  EmployeeError,
  EmployeeLoading,
  EmployeeMetric,
  EmployeeNotice,
  EmployeePanel,
  EmptyState,
  StatusPill,
} from "@/components/employees/shared/employee-ui";
import {
  formatAmlDate,
  formatAmlMoney,
  getAmlTransactionEndpoints,
  humanizeAml,
  type AmlInvestigationCase,
  type AmlCasePrincipalReview,
  type AmlStrReport,
} from "@/lib/aml-case-types";

const PAGE_SIZE = 15;
type Decision = "STR_REQUIRED" | "NO_STR_REQUIRED";

function CaseStatus({ value }: { value: string }) {
  const positive = ["CLOSED", "STR_SUBMITTED"].includes(value);
  const warning = ["ESCALATED", "REPORTING"].includes(value);
  const style = positive
    ? "border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-300"
    : warning
      ? "border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-900 dark:bg-amber-950/30 dark:text-amber-300"
      : "border-default bg-surface-secondary text-muted";
  return (
    <span
      className={`inline-flex rounded-full border px-2.5 py-1 text-[10px] font-semibold ${style}`}
    >
      {humanizeAml(value)}
    </span>
  );
}

export function PrincipalCaseWorkspace() {
  const [cases, setCases] = useState<ApiPage<AmlInvestigationCase> | null>(
    null,
  );
  const [decidedCases, setDecidedCases] =
    useState<ApiPage<AmlInvestigationCase> | null>(null);
  const [reports, setReports] = useState<ApiPage<AmlStrReport> | null>(null);
  const [reportCounts, setReportCounts] = useState({ draft: 0, prepared: 0, submitted: 0 });
  const [pageNumber, setPageNumber] = useState(0);
  const [reportPageNumber, setReportPageNumber] = useState(0);
  const [reportStatus, setReportStatus] = useState("ALL");
  const [search, setSearch] = useState("");
  const [reportSearch, setReportSearch] = useState("");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [detail, setDetail] = useState<AmlInvestigationCase | null>(null);
  const [decision, setDecision] = useState<Decision>("STR_REQUIRED");
  const [decisionNotes, setDecisionNotes] = useState("");
  const [reportDetails, setReportDetails] = useState("");
  const [activeTab, setActiveTab] = useState<"cases" | "decisions" | "reports">(
    "cases",
  );
  const [review, setReview] = useState<AmlCasePrincipalReview | null>(null);
  const [draftTarget, setDraftTarget] = useState<AmlInvestigationCase | null>(
    null,
  );
  const [confirmDecision, setConfirmDecision] = useState(false);
  const [confirmSubmit, setConfirmSubmit] = useState<AmlStrReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [detailLoading, setDetailLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [detailError, setDetailError] = useState("");
  const [notice, setNotice] = useState("");

  const loadCases = useCallback(async () => {
    const result = await employeeRequest<ApiPage<AmlInvestigationCase>>(
      `compliance/principal-officer/cases/escalated?page=${pageNumber}&size=${PAGE_SIZE}&sort=updatedAt,desc`,
    );
    setCases(result);
  }, [pageNumber]);

  const loadDecidedCases = useCallback(async () => {
    const result = await employeeRequest<ApiPage<AmlInvestigationCase>>(
      `compliance/principal-officer/cases/decided?page=${pageNumber}&size=${PAGE_SIZE}&sort=updatedAt,desc`,
    );
    setDecidedCases(result);
  }, [pageNumber]);

  const loadReports = useCallback(async () => {
    const statusQuery = reportStatus === "ALL" ? "" : `&status=${reportStatus}`;
    const result = await employeeRequest<ApiPage<AmlStrReport>>(
      `compliance/principal-officer/str-reports?page=${reportPageNumber}&size=${PAGE_SIZE}&sort=createdAt,desc${statusQuery}`,
    );
    setReports(result);
  }, [reportPageNumber, reportStatus]);

  const loadReportCounts = useCallback(async () => {
    const [drafts, prepared, submitted] = await Promise.all([
      employeeRequest<ApiPage<AmlStrReport>>("compliance/principal-officer/str-reports?status=DRAFT&page=0&size=1&sort=createdAt,desc"),
      employeeRequest<ApiPage<AmlStrReport>>("compliance/principal-officer/str-reports?status=PREPARED&page=0&size=1&sort=createdAt,desc"),
      employeeRequest<ApiPage<AmlStrReport>>("compliance/principal-officer/str-reports?status=SUBMITTED&page=0&size=1&sort=createdAt,desc"),
    ]);
    setReportCounts({
      draft: drafts.totalElements,
      prepared: prepared.totalElements,
      submitted: submitted.totalElements,
    });
  }, []);

  const refresh = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      await Promise.all([loadCases(), loadDecidedCases(), loadReports(), loadReportCounts()]);
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setLoading(false);
    }
  }, [loadCases, loadDecidedCases, loadReports, loadReportCounts]);

  useEffect(() => {
    let cancelled = false;

    const loadInitialData = async () => {
      try {
        await Promise.all([loadCases(), loadDecidedCases(), loadReports(), loadReportCounts()]);
      } catch (cause) {
        if (!cancelled) {
          setError(getErrorMessage(cause));
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    void loadInitialData();

    return () => {
      cancelled = true;
    };
  }, [loadCases, loadDecidedCases, loadReports, loadReportCounts]);

  const loadDetail = useCallback(async (caseId: string) => {
    setDetailLoading(true);
    setDetailError("");
    try {
      const result = await employeeRequest<AmlInvestigationCase>(
        `compliance/principal-officer/cases/${caseId}`,
      );
      setDetail(result);
      setReview(null);
      setDecisionNotes("");
      setDecision("STR_REQUIRED");
      setDraftTarget(null);
      setReportDetails("");
    } catch (cause) {
      setDetailError(getErrorMessage(cause));
    } finally {
      setDetailLoading(false);
    }
  }, []);

  function selectCase(item: AmlInvestigationCase) {
    setSelectedId(item.id);
    setDetail(item);
    void loadDetail(item.id);
    setNotice("");
    setError("");
  }

  async function recordDecision() {
    if (!detail || !decisionNotes.trim()) return;
    setBusy(true);
    setDetailError("");
    setNotice("");
    try {
      const result = await employeeRequest<AmlCasePrincipalReview>(
        `compliance/principal-officer/cases/${detail.id}/decision`,
        {
          method: "POST",
          body: JSON.stringify({
            decision,
            decisionNotes: decisionNotes.trim(),
          }),
        },
      );
      setReview(result);
      setNotice(
        `Final case decision recorded: ${humanizeAml(result.decision)}.`,
      );
      setConfirmDecision(false);
      const refreshed = await employeeRequest<AmlInvestigationCase>(
        `compliance/principal-officer/cases/${detail.id}`,
      );
      setDetail(refreshed);
      await Promise.all([loadCases(), loadDecidedCases()]);
      if (result.decision === "STR_REQUIRED") {
        setDraftTarget(refreshed);
        setActiveTab("cases");
      } else {
        setActiveTab("decisions");
      }
    } catch (cause) {
      setDetailError(getErrorMessage(cause));
      setConfirmDecision(false);
    } finally {
      setBusy(false);
    }
  }

  async function createDraft(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!draftTarget || !reportDetails.trim()) return;
    setBusy(true);
    setDetailError("");
    setNotice("");
    try {
      await employeeRequest<AmlStrReport>(
        `compliance/principal-officer/cases/${draftTarget.id}/str-reports`,
        {
          method: "POST",
          body: JSON.stringify({ reportDetails: reportDetails.trim() }),
        },
      );
      setDraftTarget(null);
      setReportDetails("");
      setNotice(
        "Case-level STR draft created. It is now available in the report register.",
      );
      setActiveTab("reports");
      setReportStatus("ALL");
      setReportPageNumber(0);
      await loadReportCounts();
      // The report-register effect reloads after the status and page state update.
    } catch (cause) {
      setDetailError(getErrorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function updateReport(
    report: AmlStrReport,
    action: "prepare" | "submit",
  ) {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await employeeRequest<AmlStrReport>(
        `compliance/principal-officer/cases/str-reports/${report.id}/${action}`,
        { method: "PATCH" },
      );
      setNotice(
        action === "prepare"
          ? `${report.reportReference} marked as prepared.`
          : `${report.reportReference} simulated submission status recorded.`,
      );
      setConfirmSubmit(null);
      await Promise.all([loadReports(), loadCases(), loadDecidedCases(), loadReportCounts()]);
    } catch (cause) {
      setError(getErrorMessage(cause));
      setConfirmSubmit(null);
    } finally {
      setBusy(false);
    }
  }

  const displayedCasePage = activeTab === "decisions" ? decidedCases : cases;
  const visibleCases = useMemo(() => {
    const query = search.trim().toLowerCase();
    return (displayedCasePage?.content ?? []).filter(
      (item) =>
        !query ||
        [
          item.caseReference,
          item.customerName,
          item.customerEmail,
          item.customerId,
          item.id,
        ].some((value) => value?.toLowerCase().includes(query)),
    );
  }, [displayedCasePage, search]);

  const visibleReports = useMemo(() => {
    const query = reportSearch.trim().toLowerCase();
    return (reports?.content ?? []).filter((report) =>
      !query || [
        report.reportReference,
        report.reportDetails,
        report.id,
        report.investigationCaseId,
        report.complianceAlertId,
        report.preparedByName,
        report.preparedByEmail,
      ].some((value) => value?.toLowerCase().includes(query)),
    );
  }, [reports, reportSearch]);

  const metrics = useMemo(
    () => ({
      escalated: cases?.totalElements ?? 0,
      draft: reportCounts.draft,
      prepared: reportCounts.prepared,
      submitted: reportCounts.submitted,
    }),
    [cases, reportCounts],
  );

  if (loading && !cases && !decidedCases && !reports)
    return <EmployeeLoading label="Loading Principal Officer case desk…" />;

  return (
    <div className="space-y-5">
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
        <EmployeeMetric
          label="Escalated cases"
          value={metrics.escalated}
          hint="Awaiting independent decision"
          icon={Scale}
        />
        <EmployeeMetric
          label="Draft reports"
          value={metrics.draft}
          hint="Across your report register"
          icon={FileText}
        />
        <EmployeeMetric
          label="Prepared reports"
          value={metrics.prepared}
          hint="Across your report register"
          icon={FileCheck2}
        />
        <EmployeeMetric
          label="Submitted records"
          value={metrics.submitted}
          hint="Simulated submission only"
          icon={ShieldCheck}
        />
        <EmployeeMetric
          label="My decisions"
          value={decidedCases?.totalElements ?? 0}
          hint="Final decisions recorded by you"
          icon={Scale}
        />
      </div>

      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          onClick={() => {
            setActiveTab("cases");
            setPageNumber(0);
            setSelectedId(null);
            setDetail(null);
          }}
          className={`rounded-full border px-4 py-2 text-[10px] font-bold ${activeTab === "cases" ? "border-accent bg-accent-soft text-foreground" : "border-default text-muted hover:border-accent"}`}
        >
          Escalated cases
        </button>
        <button
          type="button"
          onClick={() => {
            setActiveTab("decisions");
            setPageNumber(0);
            setSelectedId(null);
            setDetail(null);
          }}
          className={`rounded-full border px-4 py-2 text-[10px] font-bold ${activeTab === "decisions" ? "border-accent bg-accent-soft text-foreground" : "border-default text-muted hover:border-accent"}`}
        >
          My decisions
        </button>
        <button
          type="button"
          onClick={() => setActiveTab("reports")}
          className={`rounded-full border px-4 py-2 text-[10px] font-bold ${activeTab === "reports" ? "border-accent bg-accent-soft text-foreground" : "border-default text-muted hover:border-accent"}`}
        >
          STR report register
        </button>
        <button
          type="button"
          onClick={() => void refresh()}
          disabled={loading}
          className="secondary-button ml-auto !px-3 !py-2"
        >
          <RefreshCw size={13} className={loading ? "animate-spin" : ""} />{" "}
          Refresh
        </button>
      </div>

      {error && (
        <EmployeeError message={error} onRetry={() => void refresh()} />
      )}
      {notice && <EmployeeNotice>{notice}</EmployeeNotice>}

      {(activeTab === "cases" || activeTab === "decisions") && (
        <div className="grid gap-5 xl:grid-cols-[minmax(320px,.9fr)_minmax(0,1.1fr)]">
          <EmployeePanel
            title={
              activeTab === "decisions"
                ? "My final decisions"
                : "Escalated investigation cases"
            }
            description={
              activeTab === "decisions"
                ? "A permanent, personal register of cases for which you recorded the final Principal Officer decision, including STR-required and no-STR-required outcomes."
                : "Only cases awaiting an independent Principal Officer decision appear in this queue."
            }
          >
            <label className="relative mb-4 block">
              <Search
                size={14}
                className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted"
              />
              <input
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Search this page…"
                className="h-10 w-full rounded-xl border border-default bg-background pl-9 pr-3 text-xs outline-none focus:border-accent"
              />
            </label>
            {!visibleCases.length ? (
              <EmptyState
                title={
                  activeTab === "decisions"
                    ? "No decisions recorded yet"
                    : "No escalated cases"
                }
                description={
                  activeTab === "decisions"
                    ? "Cases will appear here after you record a final decision, regardless of whether an STR is required."
                    : "There are currently no investigation cases awaiting a Principal Officer decision."
                }
              />
            ) : (
              <div className="space-y-2">
                {visibleCases.map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => selectCase(item)}
                    className={`w-full rounded-xl border p-4 text-left transition ${selectedId === item.id ? "border-accent bg-accent-soft/30" : "border-default hover:border-accent/60 hover:bg-surface-secondary/50"}`}
                  >
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div>
                        <p className="text-xs font-semibold">
                          {item.caseReference}
                        </p>
                        <p className="mt-1 text-[10px] text-muted">
                          {item.customerName} · {item.customerEmail}
                        </p>
                      </div>
                      <CaseStatus value={item.status} />
                    </div>
                    <p className="mt-3 text-[10px] text-muted">
                      {item.alerts?.length ?? 0} linked alerts · {humanizeAml(item.priority)} priority · Updated {formatAmlDate(item.updatedAt)}
                    </p>
                  </button>
                ))}
              </div>
            )}
            {displayedCasePage && displayedCasePage.totalPages > 1 && (
              <div className="mt-4 flex items-center justify-between border-t border-default pt-4">
                <p className="text-[10px] text-muted">
                  Page {displayedCasePage.number + 1} of{" "}
                  {displayedCasePage.totalPages}
                </p>
                <div className="flex gap-2">
                  <button
                    type="button"
                    disabled={displayedCasePage.first || loading}
                    onClick={() =>
                      setPageNumber((value) => Math.max(0, value - 1))
                    }
                    className="secondary-button !px-3 !py-2 disabled:opacity-40"
                  >
                    <ArrowLeft size={13} /> Previous
                  </button>
                  <button
                    type="button"
                    disabled={displayedCasePage.last || loading}
                    onClick={() => setPageNumber((value) => value + 1)}
                    className="secondary-button !px-3 !py-2 disabled:opacity-40"
                  >
                    Next <ArrowRight size={13} />
                  </button>
                </div>
              </div>
            )}
          </EmployeePanel>

          <EmployeePanel
            title={
              activeTab === "decisions"
                ? "Decision record"
                : "Independent case assessment"
            }
            description={
              detail
                ? detail.caseReference
                : activeTab === "decisions"
                  ? "Select a previously decided case to inspect the final rationale and audit history."
                  : "Select an escalated case to review its complete investigation record."
            }
          >
            {!selectedId ? (
              <EmptyState
                title={
                  activeTab === "decisions"
                    ? "Select a decided case"
                    : "Select an escalated case"
                }
                description="The customer dossier, linked alerts, transactions and investigation journal will appear here."
              />
            ) : detailLoading ? (
              <EmployeeLoading label="Loading case dossier…" />
            ) : detailError ? (
              <EmployeeError
                message={detailError}
                onRetry={() => selectedId && void loadDetail(selectedId)}
              />
            ) : detail ? (
              <div className="space-y-5">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <p className="text-[9px] font-bold tracking-[0.18em] text-accent">
                      PRINCIPAL OFFICER REVIEW
                    </p>
                    <h3 className="mt-1 text-lg font-semibold">
                      {detail.caseReference}
                    </h3>
                    <p className="mt-1 text-xs text-muted">
                      {detail.customerName} · {detail.customerEmail}
                    </p>
                  </div>
                  <CaseStatus value={detail.status} />
                </div>
                <div className="grid gap-3 sm:grid-cols-2">
                  <div className="rounded-xl border border-default bg-surface-secondary/50 p-3">
                    <p className="text-[9px] font-bold uppercase tracking-wider text-muted">
                      Customer
                    </p>
                    <p className="mt-2 text-xs font-semibold">
                      {detail.customerName}
                    </p>
                    <p className="mt-1 text-[10px] text-muted">
                      {detail.customerPhone || "Phone not available"}
                    </p>
                    <p className="mt-1 break-all text-[10px] text-muted">
                      {detail.customerEmail}
                    </p>
                  </div>
                  <div className="rounded-xl border border-default bg-surface-secondary/50 p-3">
                    <p className="text-[9px] font-bold uppercase tracking-wider text-muted">
                      Case context
                    </p>
                    <p className="mt-2 text-xs">
                      Priority: {humanizeAml(detail.priority)}
                    </p>
                    <p className="mt-1 text-[10px] text-muted">
                      Assigned: {detail.assignedToEmail || "Unassigned"}
                    </p>
                    <p className="mt-1 text-[10px] text-muted">
                      Opened: {formatAmlDate(detail.createdAt)}
                    </p>
                  </div>
                </div>

                <section>
                  <p className="mb-3 text-[9px] font-bold uppercase tracking-[0.16em] text-muted">
                    Linked alerts ({detail.alerts.length})
                  </p>
                  <div className="space-y-2">
                    {detail.alerts.map((alert) => (
                      <article
                        key={alert.id}
                        className="rounded-xl border border-default p-3"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <p className="text-xs font-semibold">
                            {humanizeAml(alert.alertType)}
                          </p>
                          <StatusPill value={alert.status} />
                        </div>
                        <p className="mt-2 text-[11px] leading-5 text-muted">
                          {alert.description}
                        </p>
                        <p className="mt-2 break-all font-mono text-[9px] text-muted">
                          Trigger {alert.triggeringTransactionId}
                        </p>
                      </article>
                    ))}
                  </div>
                </section>

                <section>
                  <p className="mb-3 text-[9px] font-bold uppercase tracking-[0.16em] text-muted">
                    Transaction review · {detail.transactions.length} records
                  </p>
                  <div className="max-h-96 space-y-2 overflow-y-auto pr-1">
                    {detail.transactions.map((transaction) => {
                      const endpoints = getAmlTransactionEndpoints(transaction);
                      return (
                        <details
                          key={transaction.transactionId}
                          className="group rounded-xl border border-default bg-surface p-3"
                        >
                          <summary className="flex cursor-pointer list-none items-center justify-between gap-3 [&::-webkit-details-marker]:hidden">
                            <div className="min-w-0">
                              <p className="text-xs font-semibold">
                                {humanizeAml(transaction.transactionType)}
                              </p>
                              <p className="mt-1 text-xs font-semibold tabular-nums">
                                {formatAmlMoney(transaction.amount)}
                              </p>
                              <p className="mt-1 text-[10px] text-muted">
                                {humanizeAml(transaction.status)} ·{" "}
                                {formatAmlDate(transaction.createdAt)}
                              </p>
                            </div>
                            <ChevronDown
                              size={16}
                              className="shrink-0 text-muted transition-transform group-open:rotate-180"
                            />
                          </summary>
                          <div className="mt-3 border-t border-default pt-3">
                            <div className="grid gap-3 sm:grid-cols-2">
                              <div>
                                <p className="text-[9px] font-bold uppercase tracking-wider text-muted">
                                  Source account
                                </p>
                                <p className="mt-1 break-all text-xs">
                                  {endpoints.source}
                                </p>
                              </div>
                              <div>
                                <p className="text-[9px] font-bold uppercase tracking-wider text-muted">
                                  Destination account
                                </p>
                                <p className="mt-1 break-all text-xs">
                                  {endpoints.destination}
                                </p>
                              </div>
                            </div>
                            <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-[10px] text-muted">
                              <span>
                                Fraud status:{" "}
                                {transaction.fraudStatus
                                  ? humanizeAml(transaction.fraudStatus)
                                  : "Not scored"}
                              </span>
                              <span>
                                Risk score: {transaction.fraudScore ?? "—"}
                              </span>
                            </div>
                            <p className="mt-2 break-all font-mono text-[9px] text-muted">
                              Transaction ID: {transaction.transactionId}
                            </p>
                            {transaction.completedAt && (
                              <p className="mt-1 text-[9px] text-muted">
                                Completed:{" "}
                                {formatAmlDate(transaction.completedAt)}
                              </p>
                            )}
                          </div>
                        </details>
                      );
                    })}
                  </div>
                </section>

                <section>
                  <div className="mb-3 flex flex-wrap items-end justify-between gap-2"><div><p className="text-[9px] font-bold uppercase tracking-[0.16em] text-muted">Investigation & decision history</p><p className="mt-1 text-[10px] text-muted">Escalation, review decisions and STR report updates are recorded in this shared case journal.</p></div><span className="rounded-full border border-default px-2.5 py-1 text-[9px] text-muted">{detail.activities.length} events</span></div>
                  <ol className="space-y-3">
                    {detail.activities.map((activity) => (
                      <li
                        key={activity.id}
                        className="border-l border-default pl-4"
                      >
                        <p className="text-[10px] font-semibold">
                          {humanizeAml(activity.activityType)}
                        </p>
                        <p className="mt-1 whitespace-pre-wrap text-xs leading-5 text-muted">
                          {activity.message}
                        </p>
                        <p className="mt-1 text-[9px] text-muted">
                          <span className="font-semibold text-foreground">{activity.actorName || "System"}</span>
                          {activity.actorRole ? ` · ${humanizeAml(activity.actorRole)}` : ""}
                          {activity.actorEmail ? ` · ${activity.actorEmail}` : ""}
                          {" · "}{formatAmlDate(activity.createdAt)}
                        </p>
                      </li>
                    ))}
                  </ol>
                </section>

                {detail.status === "ESCALATED" &&
                  !detail.hasPriorDecision &&
                  !review && (
                    <form
                      onSubmit={(event) => {
                        event.preventDefault();
                        if (decisionNotes.trim()) setConfirmDecision(true);
                      }}
                      className="space-y-3 rounded-xl border border-default p-4"
                    >
                      <div>
                        <p className="text-[9px] font-bold tracking-[0.16em] text-accent">
                          FINAL CASE DECISION
                        </p>
                        <p className="mt-1 text-sm font-semibold">
                          Determine the reporting outcome
                        </p>
                        <p className="mt-1 text-[10px] leading-5 text-muted">
                          This decision is recorded once for the entire
                          investigation case, not individually for each linked
                          alert.
                        </p>
                      </div>
                      <label className="block text-xs font-semibold">
                        Decision
                        <select
                          value={decision}
                          onChange={(event) =>
                            setDecision(event.target.value as Decision)
                          }
                          className="mt-1.5 h-10 w-full rounded-xl border border-default bg-background px-3 text-xs"
                        >
                          <option value="STR_REQUIRED">STR required</option>
                          <option value="NO_STR_REQUIRED">
                            No STR required
                          </option>
                        </select>
                      </label>
                      <label className="block text-xs font-semibold">
                        Decision rationale
                        <textarea
                          value={decisionNotes}
                          onChange={(event) =>
                            setDecisionNotes(event.target.value)
                          }
                          maxLength={2000}
                          rows={4}
                          required
                          className="mt-1.5 w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs leading-5 outline-none focus:border-accent"
                          placeholder="Document the reasoning and evidence considered…"
                        />
                      </label>
                      <div className="flex justify-between text-[9px] text-muted">
                        <span>Required · Maximum 2,000 characters</span>
                        <span>{decisionNotes.length}/2000</span>
                      </div>
                      <button
                        type="submit"
                        disabled={busy || !decisionNotes.trim()}
                        className="primary-button w-full justify-center disabled:opacity-50"
                      >
                        Review and confirm decision
                      </button>
                    </form>
                  )}

                {review?.decision === "NO_STR_REQUIRED" && (
                  <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-xs text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-200">
                    <p className="font-semibold">No-STR decision recorded</p>
                    <p className="mt-1">
                      The case is closed. The decision and rationale remain in
                      the case activity history.
                    </p>
                    <p className="mt-2">{formatAmlDate(review.reviewedAt)}</p>
                  </div>
                )}
              </div>
            ) : null}
          </EmployeePanel>
        </div>
      )}

      {draftTarget && (
        <EmployeePanel
          title="Prepare case-level STR draft"
          description={`A final STR-required decision was recorded for ${draftTarget.caseReference}.`}
        >
          <form
            onSubmit={createDraft}
            className="space-y-3 rounded-xl border border-amber-200 bg-amber-50/60 p-4 dark:border-amber-900/60 dark:bg-amber-950/20"
          >
            <label className="block text-xs font-semibold">
              STR report narrative
              <textarea
                value={reportDetails}
                onChange={(event) => setReportDetails(event.target.value)}
                maxLength={10000}
                rows={7}
                required
                className="mt-1.5 w-full rounded-xl border border-default bg-background px-3 py-2.5 text-xs leading-5"
                placeholder="Prepare the internal STR report narrative and supporting facts…"
              />
            </label>
            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="text-[9px] text-muted">
                Maximum 10,000 characters · Internal draft only
              </p>
              <button
                type="submit"
                disabled={busy || !reportDetails.trim()}
                className="primary-button !px-4 !py-2.5"
              >
                <FilePlus2 size={13} />{" "}
                {busy ? "Creating draft…" : "Create STR draft"}
              </button>
            </div>
          </form>
        </EmployeePanel>
      )}

      {activeTab === "reports" && (
        <EmployeePanel
          title="My STR report register"
          description="This register is scoped by the backend to reports belonging to your Principal Officer decisions. Follow each report from draft through preparation to its simulated submission record."
        >
          <div className="mb-4 grid gap-3 md:grid-cols-[minmax(0,1fr)_auto]">
            <label className="relative block"><Search size={14} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" /><input value={reportSearch} onChange={(event) => setReportSearch(event.target.value)} placeholder="Search report reference, case or report text…" className="h-10 w-full rounded-xl border border-default bg-background pl-9 pr-3 text-xs outline-none focus:border-accent" /></label>
            <div className="flex flex-wrap gap-2">
            {["ALL", "DRAFT", "PREPARED", "SUBMITTED"].map((value) => (
              <button
                key={value}
                type="button"
                onClick={() => {
                  setReportStatus(value);
                  setReportPageNumber(0);
                }}
                className={`rounded-full border px-3 py-1.5 text-[9px] font-bold ${reportStatus === value ? "border-accent bg-accent-soft text-foreground" : "border-default text-muted"}`}
              >
                {value === "ALL" ? "All reports" : humanizeAml(value)}
              </button>
            ))}
            </div>
          </div>
          {visibleReports.length ? (
            <div className="space-y-3">
              {visibleReports.map((report) => (
                <article
                  key={report.id}
                  className="rounded-xl border border-default p-4"
                >
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div>
                      <p className="text-xs font-semibold">
                        {report.reportReference}
                      </p>
                    </div>
                    <StatusPill value={report.status} />
                  </div>
                  <div className="mt-3 grid gap-2 rounded-lg bg-surface-secondary p-3 sm:grid-cols-2">
                    <div>
                      <p className="text-[9px] font-bold uppercase text-muted">
                        Owner record
                      </p>
                      <p className="mt-1 break-all text-[10px]">
                        {report.investigationCaseReference
                          ? `Case ${report.investigationCaseReference}`
                          : report.investigationCaseId
                            ? "Case reference unavailable"
                            : "Historical alert-linked record"}
                      </p>
                    </div>
                    <div>
                      <p className="text-[9px] font-bold uppercase text-muted">
                        Report owner
                      </p>
                      <p className="mt-1 break-all text-[10px]">
                        {report.preparedByName || report.preparedByEmail || "Not recorded"}
                      </p>
                    </div>
                    <div>
                      <p className="text-[9px] font-bold uppercase text-muted">
                        Preparer email
                      </p>
                      <p className="mt-1 break-all text-[10px]">
                        {report.preparedByEmail || "Email not present in employee profile"}
                      </p>
                    </div>
                    <div>
                      <p className="text-[9px] font-bold uppercase text-muted">Created</p>
                      <p className="mt-1 text-[10px]">{formatAmlDate(report.createdAt)}</p>
                    </div>
                    {report.preparedAt && <div><p className="text-[9px] font-bold uppercase text-muted">Prepared at</p><p className="mt-1 text-[10px]">{formatAmlDate(report.preparedAt)}</p></div>}
                    {report.submittedAt && <div><p className="text-[9px] font-bold uppercase text-muted">Submission recorded</p><p className="mt-1 text-[10px]">{formatAmlDate(report.submittedAt)}</p></div>}
                  </div>
                  <div className="mt-3 grid grid-cols-3 gap-1.5" aria-label={`Report workflow status: ${humanizeAml(report.status)}`}>
                    {["DRAFT", "PREPARED", "SUBMITTED"].map((stage) => {
                      const currentIndex = ["DRAFT", "PREPARED", "SUBMITTED"].indexOf(report.status);
                      const reached = ["DRAFT", "PREPARED", "SUBMITTED"].indexOf(stage) <= currentIndex;
                      return <div key={stage} className={`rounded-lg px-2 py-2 text-center text-[9px] font-semibold ${reached ? "bg-[#f3ead7] text-[#87662f] dark:bg-[#49391e] dark:text-[#e8d2a1]" : "bg-surface-secondary text-muted"}`}>{humanizeAml(stage)}</div>;
                    })}
                  </div>
                  <details className="mt-3">
                    <summary className="cursor-pointer text-[10px] font-semibold text-accent">
                      View report narrative
                    </summary>
                    <p className="mt-2 whitespace-pre-wrap rounded-lg border border-default p-3 text-xs leading-5 text-muted">
                      {report.reportDetails}
                    </p>
                    <p className="mt-2 text-[10px] leading-5 text-muted">
                      The narrative is preserved as authored. The workflow status above records preparation and simulated submission separately; this application does not transmit reports to FIU-IND or another regulator.
                    </p>
                  </details>
                  <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
                    <p className="text-[9px] text-muted">
                      {report.status === "DRAFT"
                        ? "Requires preparation"
                        : report.status === "PREPARED"
                          ? "Ready for simulated submission record"
                          : "Submission status recorded"}
                    </p>
                    <div className="flex gap-2">
                      {report.investigationCaseId &&
                        report.status === "DRAFT" && (
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => void updateReport(report, "prepare")}
                            className="secondary-button !px-3 !py-2"
                          >
                            Mark prepared
                          </button>
                        )}
                      {report.investigationCaseId &&
                        report.status === "PREPARED" && (
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => setConfirmSubmit(report)}
                            className="primary-button !px-3 !py-2"
                          >
                            <Send size={13} /> Record submission
                          </button>
                        )}
                    </div>
                  </div>
                </article>
              ))}
            </div>
          ) : (
            <EmptyState
              title={reportSearch ? "No matching STR reports" : "No STR reports yet"}
              description={reportSearch ? "Try another search term or clear the search field." : "Reports created from your STR-required case decisions will appear here."}
            />
          )}
          {reports && reports.totalPages > 1 && (
            <div className="mt-4 flex items-center justify-between border-t border-default pt-4">
              <p className="text-[10px] text-muted">
                Page {reports.number + 1} of {reports.totalPages} ·{" "}
                {reports.totalElements} reports
              </p>
              <div className="flex gap-2">
                <button
                  type="button"
                  disabled={reports.first || loading}
                  onClick={() =>
                    setReportPageNumber((value) => Math.max(0, value - 1))
                  }
                  className="secondary-button !px-3 !py-2"
                >
                  <ArrowLeft size={13} /> Previous
                </button>
                <button
                  type="button"
                  disabled={reports.last || loading}
                  onClick={() => setReportPageNumber((value) => value + 1)}
                  className="secondary-button !px-3 !py-2"
                >
                  Next <ArrowRight size={13} />
                </button>
              </div>
            </div>
          )}
          <p className="mt-4 text-[10px] leading-5 text-muted">
            This project records report preparation and simulated submission
            only. It does not transmit an STR to FIU-IND or another regulator.
            Previously created alert-linked reports remain viewable as
            historical records; the former alert-level action workflow is not
            exposed here.
          </p>
        </EmployeePanel>
      )}

      <EmployeeConfirmDialog
        open={confirmDecision}
        title={
          decision === "STR_REQUIRED"
            ? "Record STR-required case decision?"
            : "Record no-STR case decision?"
        }
        description="This is a final, case-level decision. It applies to the entire investigation case and its linked alerts."
        confirmLabel={
          decision === "STR_REQUIRED"
            ? "Confirm STR required"
            : "Confirm no STR required"
        }
        tone={decision === "NO_STR_REQUIRED" ? "warning" : "primary"}
        busy={busy}
        onConfirm={() => void recordDecision()}
        onCancel={() => setConfirmDecision(false)}
      >
        <div className="rounded-lg bg-surface-secondary p-3 text-xs">
          <p className="font-semibold">{humanizeAml(decision)}</p>
          <p className="mt-1 whitespace-pre-wrap text-muted">
            {decisionNotes.trim()}
          </p>
        </div>
      </EmployeeConfirmDialog>
      <EmployeeConfirmDialog
        open={confirmSubmit !== null}
        title="Record simulated STR submission?"
        description="This changes the internal report and case status only. No report is transmitted to a regulator."
        confirmLabel="Record simulated submission"
        tone="warning"
        busy={busy}
        onConfirm={() => {
          if (confirmSubmit) void updateReport(confirmSubmit, "submit");
        }}
        onCancel={() => setConfirmSubmit(null)}
      >
        {confirmSubmit && (
          <p className="rounded-lg bg-surface-secondary p-3 text-xs font-semibold">
            {confirmSubmit.reportReference}
          </p>
        )}
      </EmployeeConfirmDialog>
    </div>
  );
}
