"use client";

import { useCallback, useEffect, useState } from "react";
import { ArrowLeft, ArrowRight, Eye, RefreshCw, Search } from "lucide-react";
import {
  formatAmlDate,
  formatAmlMoney,
  humanizeAml,
  type AmlCaseSummary,
  type AmlInvestigationCase,
  type ApiPage,
} from "@/lib/aml-case-types";

const PAGE_SIZE = 15;

async function adminRequest<T>(path: string): Promise<T> {
  const response = await fetch(`/api/admin/${path}`, { cache: "no-store" });
  const payload: unknown = await response.json().catch(() => null);
  if (!response.ok) {
    const message =
      payload &&
      typeof payload === "object" &&
      "message" in payload &&
      typeof payload.message === "string"
        ? payload.message
        : `Request failed (${response.status}).`;
    throw new Error(message);
  }
  return payload as T;
}

function Status({ value }: { value: string }) {
  const positive = ["CLOSED", "STR_SUBMITTED"].includes(value);
  const warning = ["ESCALATED", "REPORTING"].includes(value);
  const tone = positive
    ? "border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950/30 dark:text-emerald-300"
    : warning
      ? "border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-900 dark:bg-amber-950/30 dark:text-amber-300"
      : "border-default bg-surface-secondary text-muted";
  return (
    <span
      className={`inline-flex rounded-full border px-2.5 py-1 text-[10px] font-semibold ${tone}`}
    >
      {humanizeAml(value)}
    </span>
  );
}

export function AmlCaseOversight() {
  const [page, setPage] = useState<ApiPage<AmlCaseSummary> | null>(null);
  const [pageNumber, setPageNumber] = useState(0);
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("ALL");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [detail, setDetail] = useState<AmlInvestigationCase | null>(null);
  const [loading, setLoading] = useState(true);
  const [detailLoading, setDetailLoading] = useState(false);
  const [error, setError] = useState("");
  const [detailError, setDetailError] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const params = new URLSearchParams({
        page: String(pageNumber),
        size: String(PAGE_SIZE),
        sort: "updatedAt,desc",
      });
      if (search.trim()) params.set("search", search.trim());
      if (status !== "ALL") params.set("status", status);
      const result = await adminRequest<ApiPage<AmlCaseSummary>>(
        `compliance/cases?${params.toString()}`,
      );
      setPage(result);
      if (
        selectedId &&
        !result.content.some((item) => item.id === selectedId)
      ) {
        setSelectedId(null);
        setDetail(null);
      }
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Unable to load AML cases.",
      );
    } finally {
      setLoading(false);
    }
  }, [pageNumber, search, selectedId, status]);

  useEffect(() => {
    const timer = window.setTimeout(() => void load(), 250);
    return () => window.clearTimeout(timer);
  }, [load]);

  const openDetail = async (id: string) => {
    setSelectedId(id);
    setDetail(null);
    setDetailError("");
    setDetailLoading(true);
    try {
      setDetail(
        await adminRequest<AmlInvestigationCase>(`compliance/cases/${id}`),
      );
    } catch (cause) {
      setDetailError(
        cause instanceof Error ? cause.message : "Unable to load case details.",
      );
    } finally {
      setDetailLoading(false);
    }
  };

  const escalationActivity = detail?.activities.find(
    (activity) => activity.activityType === "ESCALATED",
  );
  const decisionActivity = detail?.activities.find(
    (activity) => activity.activityType === "DECISION_RECORDED",
  );

  return (
    <div className="space-y-5">
      <div className="grid gap-3 sm:grid-cols-3">
        <article className="rounded-2xl border border-default bg-surface p-4">
          <p className="text-[10px] text-muted">Cases in current page</p>
          <p className="mt-2 text-2xl font-semibold">
            {page?.content.length ?? "—"}
          </p>
          <p className="mt-1 text-[10px] text-muted">Filtered register</p>
        </article>
        <article className="rounded-2xl border border-default bg-surface p-4">
          <p className="text-[10px] text-muted">Total matching cases</p>
          <p className="mt-2 text-2xl font-semibold">
            {page?.totalElements ?? "—"}
          </p>
          <p className="mt-1 text-[10px] text-muted">Across all pages</p>
        </article>
        <article className="rounded-2xl border border-default bg-surface p-4">
          <p className="text-[10px] text-muted">Escalated in current page</p>
          <p className="mt-2 text-2xl font-semibold">
            {page?.content.filter((item) => item.status === "ESCALATED")
              .length ?? "—"}
          </p>
          <p className="mt-1 text-[10px] text-muted">
            Awaiting Principal Officer review
          </p>
        </article>
      </div>

      <section className="rounded-2xl border border-default bg-surface p-5 shadow-[0_8px_28px_rgba(18,35,57,0.04)] sm:p-6">
        <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
          <div>
            <h2 className="text-[15px] font-semibold">
              AML investigation case oversight
            </h2>
            <p className="mt-1 text-xs leading-5 text-muted">
              Read-only visibility into case status, linked alerts, customer
              transaction history and investigation activity. Administrative
              users cannot change investigation or decision records.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void load()}
            disabled={loading}
            className="secondary-button !px-3 !py-2"
          >
            <RefreshCw size={13} className={loading ? "animate-spin" : ""} />{" "}
            Refresh
          </button>
        </div>

        <div className="mb-4 grid gap-3 md:grid-cols-[minmax(0,1fr)_210px]">
          <label className="relative block">
            <Search
              size={14}
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted"
            />
            <input
              value={search}
              onChange={(event) => {
                setSearch(event.target.value);
                setPageNumber(0);
              }}
              placeholder="Search case reference, customer or email…"
              className="h-10 w-full rounded-xl border border-default bg-background pl-9 pr-3 text-xs outline-none focus:border-accent"
            />
          </label>
          <select
            value={status}
            onChange={(event) => {
              setStatus(event.target.value);
              setPageNumber(0);
            }}
            className="h-10 rounded-xl border border-default bg-background px-3 text-xs"
          >
            <option value="ALL">All statuses</option>
            {[
              "OPEN",
              "UNDER_INVESTIGATION",
              "ESCALATED",
              "REPORTING",
              "STR_SUBMITTED",
              "CLOSED",
              "DISMISSED",
            ].map((value) => (
              <option key={value} value={value}>
                {humanizeAml(value)}
              </option>
            ))}
          </select>
        </div>

        {error && (
          <div
            role="alert"
            className="mb-4 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/30 dark:text-rose-200"
          >
            {error}
            <button
              type="button"
              onClick={() => void load()}
              className="ml-2 underline"
            >
              Retry
            </button>
          </div>
        )}

        <div className="grid gap-5 xl:grid-cols-[minmax(300px,.85fr)_minmax(0,1.15fr)]">
          <div className="space-y-2">
            {loading ? (
              <div className="space-y-3">
                {[1, 2, 3].map((item) => (
                  <div
                    key={item}
                    className="h-20 animate-pulse rounded-xl bg-surface-secondary"
                  />
                ))}
              </div>
            ) : !page?.content.length ? (
              <div className="rounded-xl border border-dashed border-default p-8 text-center">
                <p className="text-xs font-semibold">
                  No AML investigation cases
                </p>
                <p className="mt-1 text-[10px] text-muted">
                  No records match the selected filters.
                </p>
              </div>
            ) : (
              page.content.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => void openDetail(item.id)}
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
                    <Status value={item.status} />
                  </div>
                  <p className="mt-3 text-[10px] text-muted">
                    {item.alertCount} linked alerts ·{" "}
                    {humanizeAml(item.priority)} priority
                  </p>
                </button>
              ))
            )}
            {page && page.totalPages > 1 && (
              <div className="flex items-center justify-between border-t border-default pt-4">
                <p className="text-[10px] text-muted">
                  Page {page.number + 1} of {page.totalPages}
                </p>
                <div className="flex gap-2">
                  <button
                    type="button"
                    disabled={page.first || loading}
                    onClick={() =>
                      setPageNumber((value) => Math.max(0, value - 1))
                    }
                    className="secondary-button !px-3 !py-2"
                  >
                    <ArrowLeft size={13} /> Previous
                  </button>
                  <button
                    type="button"
                    disabled={page.last || loading}
                    onClick={() => setPageNumber((value) => value + 1)}
                    className="secondary-button !px-3 !py-2"
                  >
                    Next <ArrowRight size={13} />
                  </button>
                </div>
              </div>
            )}
          </div>

          <div className="min-w-0 rounded-2xl border border-default bg-surface-secondary/40 p-4 sm:p-5">
            {!selectedId ? (
              <div className="flex min-h-48 flex-col items-center justify-center text-center">
                <Eye size={22} className="text-muted" />
                <p className="mt-3 text-xs font-semibold">
                  Select a case to inspect
                </p>
                <p className="mt-1 max-w-sm text-[10px] leading-5 text-muted">
                  The dossier is read-only and includes customer context, linked
                  AML alerts, transactions and recorded activity.
                </p>
              </div>
            ) : detailLoading ? (
              <div className="py-12 text-center text-xs text-muted">
                Loading case dossier…
              </div>
            ) : detailError ? (
              <div
                role="alert"
                className="rounded-xl bg-rose-50 p-3 text-xs text-rose-800"
              >
                {detailError}
                <button
                  type="button"
                  onClick={() => void openDetail(selectedId)}
                  className="ml-2 underline"
                >
                  Retry
                </button>
              </div>
            ) : detail ? (
              <div className="space-y-5">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <p className="text-[9px] font-bold tracking-[0.18em] text-accent">
                      READ-ONLY CASE DOSSIER
                    </p>
                    <h3 className="mt-1 text-lg font-semibold">
                      {detail.caseReference}
                    </h3>
                    <p className="mt-1 text-xs text-muted">
                      {detail.customerName} · {detail.customerEmail}
                    </p>
                  </div>
                  <Status value={detail.status} />
                </div>
                <div className="grid gap-3 sm:grid-cols-2">
                  <div className="rounded-xl border border-default bg-surface p-3">
                    <p className="text-[9px] font-bold uppercase text-muted">
                      Customer
                    </p>
                    <p className="mt-2 text-xs font-semibold">
                      {detail.customerName}
                    </p>
                    <p className="mt-1 text-[10px] text-muted">
                      {detail.customerPhone || "Phone unavailable"}
                    </p>
                  </div>
                  <div className="rounded-xl border border-default bg-surface p-3">
                    <p className="text-[9px] font-bold uppercase text-muted">
                      Case ownership & accountability
                    </p>
                    <p className="mt-2 text-xs">
                      Investigator: {detail.assignedToEmail || "Unassigned"}
                    </p>
                    <p className="mt-1 text-[10px] text-muted">
                      Priority: {humanizeAml(detail.priority)} · Opened{" "}
                      {formatAmlDate(detail.createdAt)}
                    </p>
                    <p className="mt-2 text-[10px] text-muted">
                      Escalated by:{" "}
                      <span className="font-semibold text-foreground">
                        {escalationActivity?.actorName || "Not escalated"}
                      </span>
                      {escalationActivity?.actorRole
                        ? ` · ${humanizeAml(escalationActivity.actorRole)}`
                        : ""}
                    </p>
                    {escalationActivity?.actorEmail && (
                      <p className="mt-1 break-all text-[10px] text-muted">
                        {escalationActivity.actorEmail}
                      </p>
                    )}
                    <p className="mt-2 text-[10px] text-muted">
                      Final decision by:{" "}
                      <span className="font-semibold text-foreground">
                        {decisionActivity?.actorName || "Pending"}
                      </span>
                      {decisionActivity?.actorRole
                        ? ` · ${humanizeAml(decisionActivity.actorRole)}`
                        : ""}
                    </p>
                    {decisionActivity?.actorEmail && (
                      <p className="mt-1 break-all text-[10px] text-muted">
                        {decisionActivity.actorEmail}
                      </p>
                    )}
                  </div>
                </div>
                <section>
                  <p className="mb-3 text-[9px] font-bold uppercase tracking-[0.16em] text-muted">
                    Linked alerts · {detail.alerts.length}
                  </p>
                  <div className="space-y-2">
                    {detail.alerts.map((alert) => (
                      <article
                        key={alert.id}
                        className="rounded-xl border border-default bg-surface p-3"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <p className="text-xs font-semibold">
                            {humanizeAml(alert.alertType)}
                          </p>
                          <Status value={alert.status} />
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
                    Customer transaction history · {detail.transactions.length}
                  </p>
                  <div className="max-h-64 space-y-2 overflow-y-auto pr-1">
                    {detail.transactions.map((transaction) => (
                      <article
                        key={transaction.transactionId}
                        className="rounded-xl border border-default bg-surface p-3"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <p className="text-xs font-semibold">
                            {humanizeAml(transaction.transactionType)}
                          </p>
                          <p className="text-xs font-semibold">
                            {formatAmlMoney(transaction.amount)}
                          </p>
                        </div>
                        <p className="mt-1 text-[10px] text-muted">
                          {humanizeAml(transaction.status)} · Fraud{" "}
                          {transaction.fraudStatus
                            ? humanizeAml(transaction.fraudStatus)
                            : "not scored"}{" "}
                          · Score {transaction.fraudScore ?? "—"}
                        </p>
                        <p className="mt-1 text-[9px] text-muted">
                          {formatAmlDate(transaction.createdAt)}
                        </p>
                      </article>
                    ))}
                  </div>
                </section>
                <section>
                  <div className="mb-3 flex flex-wrap items-end justify-between gap-2">
                    <div>
                      <p className="text-[9px] font-bold uppercase tracking-[0.16em] text-muted">
                        Case activity & accountability
                      </p>
                      <p className="mt-1 text-[10px] text-muted">
                        Every recorded investigation, decision and report update
                        is attributed to its actor.
                      </p>
                    </div>
                    <span className="rounded-full border border-default px-2.5 py-1 text-[9px] text-muted">
                      {detail.activities.length} events
                    </span>
                  </div>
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
                          <span className="font-semibold text-foreground">
                            {activity.actorName || "System"}
                          </span>
                          {activity.actorRole
                            ? ` · ${humanizeAml(activity.actorRole)}`
                            : ""}
                          {activity.actorEmail
                            ? ` · ${activity.actorEmail}`
                            : ""}{" "}
                          · {formatAmlDate(activity.createdAt)}
                        </p>
                      </li>
                    ))}
                  </ol>
                </section>
              </div>
            ) : null}
          </div>
        </div>
      </section>
      <p className="text-[10px] leading-5 text-muted">
        Administrative case oversight is read-only. Investigation notes,
        assignments, escalation and Principal Officer decisions remain
        restricted to their respective roles.
      </p>
    </div>
  );
}
