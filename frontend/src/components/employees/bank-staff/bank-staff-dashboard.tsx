"use client";

import { useCallback, useEffect, useState } from "react";
import {
  Activity,
  ArrowRight,
  ArrowUpRight,
  BadgeCheck,
  CalendarClock,
  Building2,
  Banknote,
  Headset,
  ClipboardList,
  CheckCircle2,
  Clock3,
  Fingerprint,
  FileCheck2,
  RefreshCw,
  ShieldAlert,
  Users,
  WalletCards,
  type LucideIcon,
} from "lucide-react";
import { employeeRequest, getErrorMessage, type ApiPage } from "@/lib/employee-api";
import { EmployeeError } from "@/components/employees/shared/employee-ui";
import { AccountActivityWorkspace } from "./account-activity-workspace";
import { FraudReviewWorkspace } from "./fraud-review-workspace";
import { LoanRecoveryWorkspace } from "./loan-recovery-workspace";
import { LoanApplicationsWorkspace } from "./loan-applications-workspace";
import { AccountOperationsWorkspace } from "./account-operations-workspace";
import { TellerOperationsWorkspace } from "./teller-operations-workspace";
import { CustomerSupportWorkspace } from "./customer-support-workspace";
import { BankStaffPortalShell, type BankStaffNavItem, type BankStaffSection } from "./bank-staff-portal-shell";

type QueueSummary = {
  fraudReviews: number | null;
  delinquentLoans: number | null;
  loanApplications: number | null;
  awaitingDisbursement: number | null;
};

type CountPage = Pick<ApiPage<unknown>, "totalElements">;

const navItems: BankStaffNavItem[] = [
  { id: "overview", label: "Overview", detail: "Branch operations", icon: WalletCards },
  { id: "applications", label: "Loan applications", detail: "Review & disbursement", icon: FileCheck2 },
  { id: "accountApplications", label: "Account applications", detail: "Approve new accounts", icon: ClipboardList },
  { id: "accountManagement", label: "Account management", detail: "Freeze, unfreeze & close", icon: Building2 },
  { id: "teller", label: "Teller operations", detail: "Cash deposits & withdrawals", icon: Banknote },
  { id: "support", label: "Customer support", detail: "Customer & PIN assistance", icon: Headset },
  { id: "fraud", label: "Fraud review", detail: "Held transactions", icon: ShieldAlert },
  { id: "recovery", label: "Loan recovery", detail: "Delinquency follow-up", icon: CalendarClock },
  { id: "accounts", label: "Account activity", detail: "Customer transaction lookup", icon: Activity },
];

const initialSummary: QueueSummary = {
  fraudReviews: null,
  delinquentLoans: null,
  loanApplications: null,
  awaitingDisbursement: null,
};

function SectionLabel({ eyebrow, title, detail }: { eyebrow: string; title: string; detail: string }) {
  return (
    <div>
      <p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#a88443]">{eyebrow}</p>
      <h2 className="mt-1.5 text-lg font-semibold tracking-tight text-[#17283d] dark:text-[#edf1f7]">{title}</h2>
      <p className="mt-1 text-xs leading-5 text-slate-500 dark:text-slate-400">{detail}</p>
    </div>
  );
}

function QueueCard({
  label,
  value,
  description,
  icon: Icon,
  tone,
  loading,
  onClick,
}: {
  label: string;
  value: number | null;
  description: string;
  icon: LucideIcon;
  tone: "gold" | "rose" | "blue";
  loading: boolean;
  onClick: () => void;
}) {
  const styles = {
    gold: { icon: "bg-[#f6f0e4] text-[#9b742d] dark:bg-[#40351f] dark:text-[#e5c477]", bar: "bg-[#c6a15b]" },
    rose: { icon: "bg-rose-50 text-rose-700 dark:bg-rose-950/40 dark:text-rose-300", bar: "bg-rose-500" },
    blue: { icon: "bg-sky-50 text-sky-700 dark:bg-sky-950/40 dark:text-sky-300", bar: "bg-sky-600" },
  }[tone];

  return (
    <button type="button" onClick={onClick} className="group relative overflow-hidden rounded-2xl border border-[#e2e7ed] bg-white p-5 text-left shadow-[0_5px_22px_rgba(18,35,57,0.035)] transition duration-200 hover:-translate-y-0.5 hover:border-[#c6a15b]/70 hover:shadow-[0_14px_32px_rgba(18,35,57,0.09)] dark:border-[#29384c] dark:bg-[#101d2d]">
      <span className={`absolute inset-x-0 top-0 h-[3px] ${styles.bar}`} />
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-[10px] font-bold uppercase tracking-[0.14em] text-slate-500 dark:text-slate-400">{label}</p>
          <p className="mt-3 text-[30px] font-semibold tracking-tight tabular-nums text-[#17283d] dark:text-white">{loading ? <span className="inline-block h-9 w-12 animate-pulse rounded-lg bg-slate-100 dark:bg-slate-700" /> : value ?? "—"}</p>
        </div>
        <span className={`grid h-11 w-11 shrink-0 place-items-center rounded-xl ${styles.icon}`}><Icon size={19} strokeWidth={1.8} /></span>
      </div>
      <div className="mt-4 flex items-center justify-between gap-2">
        <p className="text-[10px] leading-5 text-slate-500 dark:text-slate-400">{value === null && !loading ? "Queue unavailable" : description}</p>
        <ArrowUpRight size={15} className="shrink-0 text-slate-400 transition group-hover:-translate-y-0.5 group-hover:translate-x-0.5 group-hover:text-[#a88443]" />
      </div>
    </button>
  );
}

function WorkspaceCard({
  number,
  eyebrow,
  title,
  description,
  icon: Icon,
  tone,
  onClick,
}: {
  number: string;
  eyebrow: string;
  title: string;
  description: string;
  icon: LucideIcon;
  tone: "gold" | "rose" | "blue";
  onClick: () => void;
}) {
  const iconStyle = {
    gold: "bg-[#f6f0e4] text-[#9b742d] dark:bg-[#40351f] dark:text-[#e5c477]",
    rose: "bg-rose-50 text-rose-700 dark:bg-rose-950/40 dark:text-rose-300",
    blue: "bg-sky-50 text-sky-700 dark:bg-sky-950/40 dark:text-sky-300",
  }[tone];

  return (
    <button type="button" onClick={onClick} className="group flex min-h-[220px] flex-col rounded-2xl border border-[#e2e7ed] bg-white p-5 text-left shadow-[0_5px_22px_rgba(18,35,57,0.035)] transition duration-200 hover:-translate-y-1 hover:border-[#c6a15b]/70 hover:shadow-[0_16px_36px_rgba(18,35,57,0.09)] dark:border-[#29384c] dark:bg-[#101d2d] sm:p-6">
      <div className="flex items-start justify-between gap-3">
        <span className={`grid h-11 w-11 place-items-center rounded-xl ${iconStyle}`}><Icon size={19} strokeWidth={1.8} /></span>
        <span className="font-serif text-2xl text-slate-200 transition group-hover:portal-hero-eyebrow text-[#d4b878] dark:text-slate-700">{number}</span>
      </div>
      <p className="mt-5 text-[9px] font-bold uppercase tracking-[0.18em] text-[#a88443]">{eyebrow}</p>
      <h3 className="mt-1.5 text-sm font-semibold tracking-tight text-[#17283d] dark:text-[#edf1f7]">{title}</h3>
      <p className="mt-2 flex-1 text-[11px] leading-5 text-slate-500 dark:text-slate-400">{description}</p>
      <span className="mt-5 inline-flex items-center gap-2 text-[10px] font-bold uppercase tracking-[0.12em] text-[#9a783e]">Open workspace <ArrowRight size={13} className="transition group-hover:translate-x-1" /></span>
    </button>
  );
}

export function BankStaffDashboard({
  firstName,
  lastName,
}: {
  firstName: string;
  lastName: string;
}) {
  const [active, setActive] = useState<BankStaffSection>("overview");
  const [summary, setSummary] = useState<QueueSummary>(initialSummary);
  const [summaryLoading, setSummaryLoading] = useState(true);
  const [summaryError, setSummaryError] = useState("");

  const loadSummary = useCallback(async () => {
    setSummaryLoading(true);
    setSummaryError("");
    const [
      fraudResult,
      delinquencyResult,
      newApplicationsResult,
      underReviewResult,
      disbursementResult,
    ] = await Promise.allSettled([
      employeeRequest<CountPage>("fraud/review-queue?page=0&size=1"),
      employeeRequest<CountPage>("loans/staff/delinquency?page=0&size=1"),
      employeeRequest<CountPage>("loans/staff/applications?status=APPLIED&page=0&size=1"),
      employeeRequest<CountPage>("loans/staff/applications?status=UNDER_REVIEW&page=0&size=1"),
      employeeRequest<CountPage>("loans/staff/applications?status=APPROVED&page=0&size=1"),
    ]);
    const applicationCountsAvailable =
      newApplicationsResult.status === "fulfilled" &&
      underReviewResult.status === "fulfilled";
    setSummary({
      fraudReviews: fraudResult.status === "fulfilled" ? fraudResult.value.totalElements : null,
      delinquentLoans: delinquencyResult.status === "fulfilled" ? delinquencyResult.value.totalElements : null,
      loanApplications: applicationCountsAvailable
        ? newApplicationsResult.value.totalElements + underReviewResult.value.totalElements
        : null,
      awaitingDisbursement: disbursementResult.status === "fulfilled" ? disbursementResult.value.totalElements : null,
    });
    if ([fraudResult, delinquencyResult, newApplicationsResult, underReviewResult, disbursementResult].every((result) => result.status === "rejected")) {
      setSummaryError(getErrorMessage(fraudResult.status === "rejected" ? fraudResult.reason : new Error("Unable to load branch queues.")));
    }
    setSummaryLoading(false);
  }, []);

  useEffect(() => {
    let cancelled = false;
    void Promise.resolve().then(() => {
      if (!cancelled) void loadSummary();
    });
    return () => { cancelled = true; };
  }, [loadSummary]);

  const greetingName = firstName?.trim() || "there";

  return (
    <BankStaffPortalShell
      firstName={firstName}
      lastName={lastName}
      active={active}
      onNavigate={setActive}
      navItems={navItems}
    >
      {active === "overview" && (
        <div className="space-y-8">
          <section className="portal-hero-card relative isolate overflow-hidden rounded-[26px] px-6 py-7 sm:px-8 sm:py-9">
            <div aria-hidden="true" className="pointer-events-none absolute -right-20 -top-32 -z-10 h-[390px] w-[390px] rounded-full border border-[#d4b878]/20" />
            <div aria-hidden="true" className="pointer-events-none absolute -right-2 -top-20 -z-10 h-[270px] w-[270px] rounded-full border border-[#d4b878]/15" />
            <div aria-hidden="true" className="pointer-events-none absolute bottom-[-170px] right-[22%] -z-10 h-[280px] w-[280px] rounded-full bg-[#d4b878]/[0.07] blur-3xl" />
            <div className="relative grid gap-8 lg:grid-cols-[minmax(0,1.15fr)_minmax(280px,.85fr)] lg:items-end">
              <div>
                <div className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/[0.07] px-3 py-1.5 text-[9px] font-semibold uppercase tracking-[0.18em] portal-hero-eyebrow portal-hero-eyebrow text-[#e5d2a5]"><span className="h-1.5 w-1.5 rounded-full bg-emerald-400" /> Branch operations centre</div>
                <p className="mt-6 text-xs font-medium tracking-wide portal-hero-muted text-slate-300">Your operations desk</p>
                <h2 className="mt-2 max-w-2xl font-serif text-[32px] font-normal leading-[1.12] tracking-tight sm:text-[42px]">Good to have you here, <span className="portal-hero-eyebrow text-[#ead6aa]">{greetingName}.</span></h2>
                <p className="mt-4 max-w-xl text-[13px] leading-6 portal-hero-muted text-slate-300">A focused workspace for assessing loan applications, reviewing held transactions, following up on overdue lending accounts and supporting customers with account records.</p>
                <div className="mt-6 flex flex-wrap gap-3">
                  <button type="button" onClick={() => setActive("applications")} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-[#e7ce9b] px-4 py-3 text-xs font-bold text-[#142b4a] shadow-lg shadow-black/10 transition hover:bg-[#f2dfb8]">Review loan applications <ArrowUpRight size={15} /></button>
                  <button type="button" onClick={() => setActive("fraud")} className="inline-flex min-h-11 items-center gap-2 rounded-xl portal-hero-action-secondary border border-white/20 bg-white/[0.04] px-4 py-3 text-xs font-semibold text-white transition hover:bg-white/10">Open fraud review <ArrowRight size={14} /></button>
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="rounded-2xl border border-white/10 bg-white/[0.075] p-4 backdrop-blur-sm sm:p-5">
                  <span className="grid h-9 w-9 place-items-center rounded-xl bg-[#d4b878]/15 portal-hero-eyebrow text-[#e8d2a1]"><ShieldAlert size={17} /></span>
                  <p className="mt-4 text-[9px] font-semibold uppercase tracking-[0.15em] portal-hero-muted text-slate-300">Held transactions</p>
                  <p className="mt-1.5 text-3xl font-semibold tracking-tight text-white">{summaryLoading ? "—" : summary.fraudReviews ?? "—"}</p>
                  <p className="mt-1 text-[10px] portal-hero-eyebrow text-[#dfc78f]">Awaiting staff review</p>
                </div>
                <div className="rounded-2xl border border-white/10 bg-white/[0.075] p-4 backdrop-blur-sm sm:p-5">
                  <span className="grid h-9 w-9 place-items-center rounded-xl bg-sky-400/10 text-sky-200"><CalendarClock size={17} /></span>
                  <p className="mt-4 text-[9px] font-semibold uppercase tracking-[0.15em] portal-hero-muted text-slate-300">Delinquent loans</p>
                  <p className="mt-1.5 text-3xl font-semibold tracking-tight text-white">{summaryLoading ? "—" : summary.delinquentLoans ?? "—"}</p>
                  <p className="mt-1 text-[10px] text-sky-200">Overdue schedules</p>
                </div>
                <div className="rounded-2xl border border-white/10 bg-white/[0.075] p-4 backdrop-blur-sm sm:p-5">
                  <span className="grid h-9 w-9 place-items-center rounded-xl bg-[#d4b878]/15 portal-hero-eyebrow text-[#e8d2a1]"><FileCheck2 size={17} /></span>
                  <p className="mt-4 text-[9px] font-semibold uppercase tracking-[0.15em] portal-hero-muted text-slate-300">Loan applications</p>
                  <p className="mt-1.5 text-3xl font-semibold tracking-tight text-white">{summaryLoading ? "—" : summary.loanApplications ?? "—"}</p>
                  <p className="mt-1 text-[10px] portal-hero-eyebrow text-[#dfc78f]">Awaiting a lending decision</p>
                </div>
                <div className="rounded-2xl border border-white/10 bg-white/[0.075] p-4 backdrop-blur-sm sm:p-5">
                  <span className="grid h-9 w-9 place-items-center rounded-xl bg-emerald-400/10 text-emerald-200"><BadgeCheck size={17} /></span>
                  <p className="mt-4 text-[9px] font-semibold uppercase tracking-[0.15em] portal-hero-muted text-slate-300">Ready to disburse</p>
                  <p className="mt-1.5 text-3xl font-semibold tracking-tight text-white">{summaryLoading ? "—" : summary.awaitingDisbursement ?? "—"}</p>
                  <p className="mt-1 text-[10px] text-emerald-200">Approved loans</p>
                </div>
                <div className="col-span-2 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-white/10 bg-black/10 px-4 py-3 text-[10px] portal-hero-muted text-slate-300">
                  <span className="inline-flex items-center gap-2"><Fingerprint size={13} className="portal-hero-eyebrow text-[#dfc78f]" /> Employee access verified by the banking service</span>
                  <span className="inline-flex items-center gap-1.5"><BadgeCheck size={13} className="text-emerald-300" /> Protected session</span>
                </div>
              </div>
            </div>
          </section>

          {summaryError && <EmployeeError message={summaryError} onRetry={() => void loadSummary()} />}

          <section className="space-y-4">
            <div className="flex flex-wrap items-end justify-between gap-3">
              <SectionLabel eyebrow="Live workload" title="Operational queues" detail="Counts are retrieved directly from the loan, fraud and delinquency services." />
              <button type="button" onClick={() => void loadSummary()} disabled={summaryLoading} className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-[#dce2e9] bg-white px-3 py-2 text-[10px] font-semibold text-slate-600 transition hover:border-[#c6a15b] hover:text-[#17283d] disabled:opacity-50 dark:border-[#34445a] dark:bg-[#101d2d] dark:portal-hero-muted text-slate-300 dark:hover:text-white"><RefreshCw size={13} className={summaryLoading ? "animate-spin" : ""} /> Refresh queues</button>
            </div>
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
              <QueueCard label="Loan applications awaiting decision" value={summary.loanApplications} description="New and under-review applications" icon={FileCheck2} tone="gold" loading={summaryLoading} onClick={() => setActive("applications")} />
              <QueueCard label="Approved loans awaiting disbursement" value={summary.awaitingDisbursement} description="Approved applications not yet disbursed" icon={BadgeCheck} tone="blue" loading={summaryLoading} onClick={() => setActive("applications")} />
              <QueueCard label="Fraud reviews awaiting action" value={summary.fraudReviews} description="Held transactions requiring a staff decision" icon={ShieldAlert} tone="rose" loading={summaryLoading} onClick={() => setActive("fraud")} />
              <QueueCard label="Delinquent loan accounts" value={summary.delinquentLoans} description="Loans with overdue repayment schedules" icon={CalendarClock} tone="blue" loading={summaryLoading} onClick={() => setActive("recovery")} />
            </div>
            {!summaryLoading && (summary.fraudReviews === null || summary.delinquentLoans === null || summary.loanApplications === null || summary.awaitingDisbursement === null) && !summaryError && <p className="text-[10px] text-slate-500 dark:text-slate-400">One queue could not be retrieved. Open its workspace to retry independently.</p>}
          </section>

          <section className="space-y-4">
            <SectionLabel eyebrow="Operational workspaces" title="Move work forward" detail="Each workspace is connected to its corresponding authorized banking operation." />
            <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
              <WorkspaceCard number="01" eyebrow="Credit operations" title="Loan applications" description="Review customer applications, set approved loan terms, decline with a recorded reason and disburse approved loans." icon={FileCheck2} tone="gold" onClick={() => setActive("applications")} />
              <WorkspaceCard number="02" eyebrow="Risk controls" title="Fraud review" description="Inspect risk indicators, review held transaction context and submit an approval or rejection decision." icon={ShieldAlert} tone="rose" onClick={() => setActive("fraud")} />
              <WorkspaceCard number="03" eyebrow="Credit operations" title="Loan recovery" description="Prioritize delinquent loans, record customer contact and promised payment dates, and review recovery history." icon={CalendarClock} tone="gold" onClick={() => setActive("recovery")} />
              <WorkspaceCard number="04" eyebrow="Customer service" title="Account activity" description="Retrieve transaction history for an account during a verified customer-support interaction." icon={WalletCards} tone="blue" onClick={() => setActive("accounts")} />
              <WorkspaceCard number="05" eyebrow="Account servicing" title="Account applications" description="Review customer account applications and approve or reject pending requests." icon={ClipboardList} tone="gold" onClick={() => setActive("accountApplications")} />
              <WorkspaceCard number="06" eyebrow="Account servicing" title="Account management" description="Search customer accounts and perform permitted freeze, unfreeze and closure actions." icon={Building2} tone="blue" onClick={() => setActive("accountManagement")} />
              <WorkspaceCard number="07" eyebrow="Branch cash desk" title="Teller operations" description="Record cash deposits and process customer withdrawals with duplicate-request protection." icon={Banknote} tone="gold" onClick={() => setActive("teller")} />
              <WorkspaceCard number="08" eyebrow="Customer care" title="Customer support" description="Find customer records and assist with authorized Transaction PIN reset and unlock requests." icon={Headset} tone="rose" onClick={() => setActive("support")} />
            </div>
          </section>

          <section className="grid gap-4 lg:grid-cols-[minmax(0,1.15fr)_minmax(260px,.85fr)]">
            <div className="rounded-2xl border border-[#e2e7ed] bg-white p-5 shadow-[0_5px_22px_rgba(18,35,57,0.035)] dark:border-[#29384c] dark:bg-[#101d2d] sm:p-6">
              <div className="flex items-center gap-2"><span className="grid h-9 w-9 place-items-center rounded-xl bg-[#f6f0e4] text-[#9b742d] dark:bg-[#40351f] dark:text-[#e5c477]"><Users size={17} /></span><div><p className="text-sm font-semibold text-[#17283d] dark:text-[#edf1f7]">Customer-first operations</p><p className="mt-0.5 text-[10px] text-slate-500 dark:text-slate-400">A consistent standard for every interaction</p></div></div>
              <div className="mt-5 grid gap-4 sm:grid-cols-3">
                <div><p className="text-xs font-semibold text-[#17283d] dark:text-[#edf1f7]">Verify identity</p><p className="mt-1 text-[10px] leading-5 text-slate-500 dark:text-slate-400">Follow branch verification procedures before accessing account information.</p></div>
                <div><p className="text-xs font-semibold text-[#17283d] dark:text-[#edf1f7]">Record accurately</p><p className="mt-1 text-[10px] leading-5 text-slate-500 dark:text-slate-400">Keep recovery notes factual, relevant and suitable for an audit trail.</p></div>
                <div><p className="text-xs font-semibold text-[#17283d] dark:text-[#edf1f7]">Use sound judgement</p><p className="mt-1 text-[10px] leading-5 text-slate-500 dark:text-slate-400">Do not approve held activity while material concerns remain unresolved.</p></div>
              </div>
            </div>
            <div className="rounded-2xl border border-[#e2e7ed] bg-[#edf2f7] p-5 dark:border-[#29384c] dark:bg-[#142337] sm:p-6">
              <div className="flex items-center gap-2 text-[#a88443]"><Clock3 size={16} /><p className="text-[9px] font-bold uppercase tracking-[0.17em]">Operational integrity</p></div>
              <h3 className="mt-3 text-sm font-semibold text-[#17283d] dark:text-[#edf1f7]">Decisions stay accountable.</h3>
              <p className="mt-2 text-[11px] leading-5 text-slate-600 dark:portal-hero-muted text-slate-300">Sensitive actions are submitted to the banking backend, where role authorization, transaction validation and audit recording are enforced.</p>
              <div className="mt-4 flex items-center gap-2 border-t border-[#d7e0e9] pt-4 text-[10px] font-medium text-slate-600 dark:border-[#34445a] dark:portal-hero-muted text-slate-300"><CheckCircle2 size={14} className="text-emerald-600 dark:text-emerald-400" /> No sample queue records are displayed</div>
            </div>
          </section>
        </div>
      )}

      {active === "applications" && <div className="space-y-5"><div className="rounded-2xl border border-[#e2e7ed] bg-white px-5 py-5 dark:border-[#29384c] dark:bg-[#101d2d] sm:px-6"><p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#a88443]">Credit operations / lending decisions</p><h2 className="mt-1.5 font-serif text-2xl text-[#17283d] dark:text-[#edf1f7] sm:text-3xl">Loan application desk</h2><p className="mt-2 max-w-2xl text-xs leading-5 text-slate-500 dark:text-slate-400">Review customer applications, inspect the linked account and applicant details, set approved terms or record a rejection. Approved loans move to a separate disbursement step.</p></div><LoanApplicationsWorkspace /></div>}
      {active === "accountApplications" && <div className="space-y-5"><AccountOperationsWorkspace initialMode="applications" /></div>}
      {active === "accountManagement" && <div className="space-y-5"><AccountOperationsWorkspace initialMode="accounts" /></div>}
      {active === "teller" && <TellerOperationsWorkspace />}
      {active === "support" && <CustomerSupportWorkspace />}
      {active === "fraud" && <div className="space-y-5"><div className="rounded-2xl border border-[#e2e7ed] bg-white px-5 py-5 dark:border-[#29384c] dark:bg-[#101d2d] sm:px-6"><p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#a88443]">Risk controls / branch operations</p><h2 className="mt-1.5 font-serif text-2xl text-[#17283d] dark:text-[#edf1f7] sm:text-3xl">Fraud review desk</h2><p className="mt-2 max-w-2xl text-xs leading-5 text-slate-500 dark:text-slate-400">Assess transactions placed on hold by automated fraud checks. Review the recorded indicators and available transaction context before making a decision.</p></div><FraudReviewWorkspace /></div>}
      {active === "recovery" && <div className="space-y-5"><div className="rounded-2xl border border-[#e2e7ed] bg-white px-5 py-5 dark:border-[#29384c] dark:bg-[#101d2d] sm:px-6"><p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#a88443]">Credit operations / collections</p><h2 className="mt-1.5 font-serif text-2xl text-[#17283d] dark:text-[#edf1f7] sm:text-3xl">Loan recovery desk</h2><p className="mt-2 max-w-2xl text-xs leading-5 text-slate-500 dark:text-slate-400">Work through overdue repayment cases, document customer follow-up and maintain the recovery history for each loan.</p></div><LoanRecoveryWorkspace /></div>}
      {active === "accounts" && <div className="space-y-5"><div className="rounded-2xl border border-[#e2e7ed] bg-white px-5 py-5 dark:border-[#29384c] dark:bg-[#101d2d] sm:px-6"><p className="text-[9px] font-bold uppercase tracking-[0.2em] text-[#a88443]">Customer service / account records</p><h2 className="mt-1.5 font-serif text-2xl text-[#17283d] dark:text-[#edf1f7] sm:text-3xl">Account activity</h2><p className="mt-2 max-w-2xl text-xs leading-5 text-slate-500 dark:text-slate-400">Retrieve transaction history for an account only when the customer-support purpose and identity-verification requirements have been satisfied.</p></div><AccountActivityWorkspace /></div>}
    </BankStaffPortalShell>
  );
}
