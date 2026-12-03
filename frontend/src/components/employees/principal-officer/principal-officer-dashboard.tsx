"use client";

import { useCallback, useEffect, useState } from "react";
import { ArrowUpRight, CheckCircle2, Clock3, FileCheck2, FileText, Scale, ShieldCheck } from "lucide-react";
import { EmployeeShell, type EmployeeNavItem } from "@/components/employees/shared/employee-shell";
import { EmployeeError, EmployeeLoading, EmployeeMetric, EmployeePanel } from "@/components/employees/shared/employee-ui";
import { employeeRequest, getErrorMessage, type ApiPage } from "@/lib/employee-api";
import { PrincipalCaseWorkspace } from "./principal-case-workspace";

const navItems: EmployeeNavItem[] = [
  { id: "overview", label: "Overview", description: "Oversight workload and reporting status" },
  { id: "cases", label: "Investigation cases", description: "Case-level final decisions and STR workflow" },
];

type EscalatedCase = { id: string; status: string };
type ReportCount = { totalElements: number };

export function PrincipalOfficerDashboard({ firstName, lastName }: { firstName: string; lastName: string }) {
  const [active, setActive] = useState("overview");
  const [escalatedCases, setEscalatedCases] = useState<ApiPage<EscalatedCase> | null>(null);
  const [draftCount, setDraftCount] = useState(0);
  const [preparedCount, setPreparedCount] = useState(0);
  const [submittedCount, setSubmittedCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const loadOverview = useCallback(async () => {
    try {
      const [casePage, drafts, prepared, submitted] = await Promise.all([
        employeeRequest<ApiPage<EscalatedCase>>("compliance/principal-officer/cases/escalated?page=0&size=1&sort=updatedAt,desc"),
        employeeRequest<ReportCount>("compliance/principal-officer/str-reports?status=DRAFT&page=0&size=1&sort=createdAt,desc"),
        employeeRequest<ReportCount>("compliance/principal-officer/str-reports?status=PREPARED&page=0&size=1&sort=createdAt,desc"),
        employeeRequest<ReportCount>("compliance/principal-officer/str-reports?status=SUBMITTED&page=0&size=1&sort=createdAt,desc"),
      ]);
      setEscalatedCases(casePage);
      setDraftCount(drafts.totalElements);
      setPreparedCount(prepared.totalElements);
      setSubmittedCount(submitted.totalElements);
      setError("");
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let isCurrent = true;

    Promise.all([
      employeeRequest<ApiPage<EscalatedCase>>("compliance/principal-officer/cases/escalated?page=0&size=1&sort=updatedAt,desc"),
      employeeRequest<ReportCount>("compliance/principal-officer/str-reports?status=DRAFT&page=0&size=1&sort=createdAt,desc"),
      employeeRequest<ReportCount>("compliance/principal-officer/str-reports?status=PREPARED&page=0&size=1&sort=createdAt,desc"),
      employeeRequest<ReportCount>("compliance/principal-officer/str-reports?status=SUBMITTED&page=0&size=1&sort=createdAt,desc"),
    ])
      .then(([casePage, drafts, prepared, submitted]) => {
        if (!isCurrent) return;
        setEscalatedCases(casePage);
        setDraftCount(drafts.totalElements);
        setPreparedCount(prepared.totalElements);
        setSubmittedCount(submitted.totalElements);
        setError("");
      })
      .catch((cause: unknown) => {
        if (isCurrent) setError(getErrorMessage(cause));
      })
      .finally(() => {
        if (isCurrent) setLoading(false);
      });

    return () => {
      isCurrent = false;
    };
  }, []);

  function refreshOverview() {
    setLoading(true);
    setError("");
    void loadOverview();
  }

  function navigate(id: string) {
    setActive(id);
    if (id === "overview") refreshOverview();
  }

  return (
    <EmployeeShell role="PRINCIPAL_OFFICER" firstName={firstName} lastName={lastName} active={active} onNavigate={navigate} navItems={navItems}>
      {active === "overview" && (
        <div className="space-y-7">
          <section className="portal-hero-card relative isolate overflow-hidden rounded-[28px] p-7 sm:p-9">
            <div className="absolute -right-16 -top-24 -z-10 h-80 w-80 rounded-full border border-white/10" />
            <div className="absolute -bottom-36 right-24 -z-10 h-72 w-72 rounded-full border border-white/10" />
            <div className="flex flex-wrap items-start justify-between gap-5">
              <div className="max-w-2xl">
                <p className="text-[9px] font-bold tracking-[0.24em] portal-hero-eyebrow portal-hero-eyebrow text-[#e7ce9b]">AUREUS · PRINCIPAL OFFICER DESK</p>
                <h1 className="mt-4 font-serif text-3xl font-normal leading-tight sm:text-4xl">Independent oversight starts here, {firstName}.</h1>
                <p className="mt-3 max-w-xl text-sm leading-6 text-white/70">Review escalated AML cases, record the final reporting decision with a rationale, and oversee the project&apos;s STR preparation workflow.</p>
              </div>
              <div className="rounded-2xl border border-white/15 bg-white/10 p-4 backdrop-blur-sm"><Scale size={25} className="portal-hero-eyebrow portal-hero-eyebrow text-[#e7ce9b]" /><p className="mt-3 text-[9px] font-bold tracking-[0.16em] text-white/60">ROLE RESPONSIBILITY</p><p className="mt-1 text-sm font-semibold">Independent final review</p></div>
            </div>
            <button type="button" onClick={() => navigate("cases")} className="mt-7 inline-flex items-center gap-2 rounded-xl bg-[#e7ce9b] px-4 py-3 text-xs font-bold text-[#142b4a] transition hover:bg-[#f3dfb2]">Open investigation cases <ArrowUpRight size={15} /></button>
          </section>

          <div className="flex flex-wrap items-end justify-between gap-3"><div><p className="text-[9px] font-bold tracking-[0.2em] text-accent">OVERSIGHT REGISTER</p><h2 className="mt-1 text-xl font-semibold tracking-tight">Current workload</h2><p className="mt-1 text-xs text-muted">Counts are derived from the existing escalated-case and STR report endpoints.</p></div><button type="button" onClick={refreshOverview} className="secondary-button !px-3 !py-2"><Clock3 size={14} /> Refresh figures</button></div>
          {loading && !escalatedCases ? <EmployeeLoading label="Loading Principal Officer workload…" /> : error ? <EmployeeError message={error} onRetry={refreshOverview} /> : escalatedCases ? <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <EmployeeMetric label="Escalated cases" value={escalatedCases.totalElements} hint="Awaiting final review" icon={ShieldCheck} />
            <EmployeeMetric label="STR drafts" value={draftCount} hint="Created, not yet prepared" icon={FileText} />
            <EmployeeMetric label="Prepared reports" value={preparedCount} hint="Awaiting submission record" icon={FileCheck2} />
            <EmployeeMetric label="Submitted reports" value={submittedCount} hint="Simulated submission recorded" icon={CheckCircle2} />
          </div> : null}

          <div className="grid gap-4 lg:grid-cols-3">
            <EmployeePanel title="Review escalations" description="Read the Compliance Officer&apos;s investigation record and case context before deciding."><button type="button" onClick={() => navigate("cases")} className="mt-1 inline-flex items-center gap-2 text-xs font-bold text-accent hover:underline">Open escalated cases <ArrowUpRight size={14} /></button></EmployeePanel>
            <EmployeePanel title="Record final decisions" description="Document whether an STR is required and why. A decision cannot be silently overwritten."><p className="mt-1 text-[10px] leading-5 text-muted">The backend records the decision, reviewer identity, timestamp and audit event.</p></EmployeePanel>
            <EmployeePanel title="Manage STR workflow" description="Create a report draft, mark it prepared, then record its simulated submission state."><p className="mt-1 text-[10px] leading-5 text-muted">Each report state is explicit and visible in the STR register.</p></EmployeePanel>
          </div>
          <EmployeePanel title="Regulatory and role boundary" description="This is an internal project workflow, not a live regulatory filing system.">
            <p className="text-xs leading-6 text-muted">The Principal Officer owns the final decision for escalated cases. The STR workflow records a draft, preparation and simulated submission state only; it does not transmit a report to FIU-IND or any other regulator. The Compliance Officer&apos;s investigation role remains separate.</p>
          </EmployeePanel>
        </div>
      )}
      {active === "cases" && <div className="space-y-5"><div><p className="text-[9px] font-bold tracking-[0.2em] text-accent">CASE-LEVEL FINAL REVIEW</p><h1 className="mt-1 font-serif text-3xl">Principal Officer case desk</h1><p className="mt-2 text-sm text-muted">Review the complete investigation dossier and record one independent decision for the case.</p></div><PrincipalCaseWorkspace /></div>}
    </EmployeeShell>
  );
}
