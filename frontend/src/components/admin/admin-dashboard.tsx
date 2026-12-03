"use client";

import { useCallback, useEffect, useState } from "react";
import {
  ChevronRight,
  FileClock,
  Fingerprint,
  LayoutDashboard,
  ShieldAlert,
  Users,
} from "lucide-react";

import { AdminOverview } from "@/components/admin/overview/admin-overview";
import { EmployeeManagement } from "@/components/admin/employee-management";
import { RiskComplianceManagement } from "@/components/admin/risk-compliance-management";
import { AuditTrail } from "@/components/admin/audit-trail";
import { SignOutButton } from "@/components/layout/sign-out-button";
import { ThemeToggle } from "@/components/layout/theme-toggle";

type MetricValue = number | string | null;
type Section = "overview" | "team" | "risk" | "audit";

type MonthlyMetric = {
  month: string;
  volume: number;
  transactionCount: number;
};

type DashboardData = {
  totalCustomers: MetricValue;
  totalEmployees: MetricValue;
  totalAccounts: MetricValue;
  activeAccounts: MetricValue;
  totalTransactions: MetricValue;
  totalTransactionVolume: MetricValue;
  completedTransactions: MetricValue;
  pendingTransactions: MetricValue;
  failedTransactions: MetricValue;
  monthlyTransactionVolume: MetricValue;
  monthlyTransactionAnalytics: MonthlyMetric[];
  totalDepositAmount: MetricValue;
  totalWithdrawalAmount: MetricValue;
  totalTransferAmount: MetricValue;
  totalLoans: MetricValue;
  totalDisbursedLoanAmount: MetricValue;
  totalOutstandingLoanPrincipal: MetricValue;
  pendingKycSubmissions: MetricValue;
};

const emptyDashboard: DashboardData = {
  totalCustomers: 0,
  totalEmployees: 0,
  totalAccounts: 0,
  activeAccounts: 0,
  totalTransactions: 0,
  totalTransactionVolume: 0,
  completedTransactions: 0,
  pendingTransactions: 0,
  failedTransactions: 0,
  monthlyTransactionVolume: 0,
  monthlyTransactionAnalytics: [],
  totalDepositAmount: 0,
  totalWithdrawalAmount: 0,
  totalTransferAmount: 0,
  totalLoans: 0,
  totalDisbursedLoanAmount: 0,
  totalOutstandingLoanPrincipal: 0,
  pendingKycSubmissions: 0,
};

async function apiRequest<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, {
    ...init,
    cache: "no-store",
    headers: {
      ...(init?.headers || {}),
      ...(init?.body ? { "Content-Type": "application/json" } : {}),
    },
  });

  const body = await response.json().catch(() => null);

  if (!response.ok) {
    const message =
      body && typeof body.message === "string"
        ? body.message
        : `Request failed (${response.status}).`;
    throw new Error(message);
  }

  return body as T;
}

function BrandMark() {
  return (
    <div className="flex items-center gap-3">
      <div className="flex h-10 w-10 items-center justify-center rounded-xl border border-default bg-surface-secondary font-serif text-2xl italic text-accent">
        A
      </div>
      <div>
        <p className="font-serif text-[19px] tracking-[0.12em] text-foreground">AUREUS</p>
        <p className="mt-0.5 text-[9px] font-semibold tracking-[0.24em] text-accent">
          BANKING ADMINISTRATION
        </p>
      </div>
    </div>
  );
}

function SidebarItem({
  active,
  icon: Icon,
  label,
  detail,
  onClick,
}: {
  active: boolean;
  icon: typeof LayoutDashboard;
  label: string;
  detail: string;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-current={active ? "page" : undefined}
      className={`portal-sidebar-nav-item group flex min-h-[54px] w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left ${active ? "shadow-sm" : ""}`}
    >
      <span
        className="portal-sidebar-nav-icon flex h-9 w-9 shrink-0 items-center justify-center rounded-lg"
      >
        <Icon size={18} />
      </span>
      <span className="min-w-0 flex-1">
        <span className="block text-xs font-semibold">{label}</span>
        <span className="portal-sidebar-nav-detail mt-0.5 block text-[10px]">
          {detail}
        </span>
      </span>
      {active && <ChevronRight size={15} />}
    </button>
  );
}

export function AdminDashboard() {
  const [section, setSection] = useState<Section>("overview");
  const [dashboard, setDashboard] = useState<DashboardData>(emptyDashboard);
  const [dashboardLoading, setDashboardLoading] = useState(true);
  const [dashboardError, setDashboardError] = useState("");

  const loadDashboard = useCallback(async () => {
    setDashboardLoading(true);
    setDashboardError("");

    try {
      const result = await apiRequest<Partial<DashboardData>>("/api/admin/dashboard");
      setDashboard({ ...emptyDashboard, ...result });
    } catch (error) {
      setDashboardError(error instanceof Error ? error.message : "Unable to load analytics.");
    } finally {
      setDashboardLoading(false);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    void Promise.resolve().then(() => {
      if (!cancelled) void loadDashboard();
    });
    return () => {
      cancelled = true;
    };
  }, [loadDashboard]);

  const sectionTitle = {
    overview: "Overview",
    team: "People & access",
    risk: "Risk & compliance",
    audit: "Audit trail",
  }[section];

  return (
    <main className="min-h-screen bg-background text-foreground">
      <div className="min-h-screen lg:grid lg:grid-cols-[258px_minmax(0,1fr)]">
        <aside className="portal-sidebar portal-sidebar-scroll relative z-20 flex min-h-0 flex-col overflow-y-auto px-4 py-5 lg:sticky lg:top-0 lg:h-screen lg:px-5 lg:py-7">
          <div className="px-2">
            <BrandMark />
          </div>

          <div className="portal-sidebar-card mx-2 mt-9 rounded-xl px-3 py-3">
            <p className="text-[9px] font-semibold tracking-[0.2em] text-accent">WORKSPACE</p>
            <p className="mt-1 text-sm font-semibold text-foreground">Administrator</p>
            <p className="mt-0.5 text-[11px] text-muted">Full system oversight</p>
          </div>

          <nav className="mt-7 grid grid-cols-2 gap-1.5 lg:block lg:space-y-1.5" aria-label="Administrator navigation">
            <p className="col-span-2 mb-1 px-3 text-[9px] font-bold tracking-[0.2em] text-muted lg:mb-3">BANK OPERATIONS</p>
            <SidebarItem active={section === "overview"} icon={LayoutDashboard} label="Overview" detail="Performance & activity" onClick={() => setSection("overview")} />
            <SidebarItem active={section === "team"} icon={Users} label="People & access" detail="Employee administration" onClick={() => setSection("team")} />
            <SidebarItem active={section === "risk"} icon={ShieldAlert} label="Risk & compliance" detail="Fraud and AML visibility" onClick={() => setSection("risk")} />
            <SidebarItem active={section === "audit"} icon={FileClock} label="Audit trail" detail="System activity records" onClick={() => setSection("audit")} />
          </nav>

          <div className="portal-sidebar-card mt-auto hidden rounded-xl p-3 lg:block">
            <div className="flex items-center gap-2">
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-accent-soft text-accent">
                <Fingerprint size={16} />
              </span>
              <div>
                <p className="text-[11px] font-semibold text-foreground">Protected workspace</p>
                <p className="mt-0.5 text-[10px] text-muted">Role-based access enabled</p>
              </div>
            </div>
          </div>

        </aside>

        <div className="min-w-0">
          <header className="sticky top-0 z-10 flex min-h-[76px] items-center justify-between gap-4 border-b border-default bg-surface/90 px-5 backdrop-blur-xl sm:px-8 xl:px-10">
            <div className="min-w-0">
              <p className="text-[10px] font-bold tracking-[0.2em] text-accent">AUREUS BANK / ADMINISTRATION</p>
              <h1 className="mt-1 truncate text-lg font-semibold tracking-tight">{sectionTitle}</h1>
            </div>
            <div className="flex shrink-0 items-center gap-2">
              <ThemeToggle />
              <SignOutButton compact className="inline-flex min-h-9 items-center justify-center gap-2 rounded-xl border border-default px-3 text-xs font-semibold text-muted transition hover:bg-surface-secondary hover:text-foreground" />
            </div>
          </header>

          <div className="px-5 py-7 sm:px-8 xl:px-10">
            {section === "overview" && (
              <AdminOverview
                data={dashboard}
                loading={dashboardLoading}
                error={dashboardError}
                onRetry={() => void loadDashboard()}
                onNavigate={setSection}
              />
            )}

            {section === "team" && (
              <div className="space-y-6">
                <section className="portal-hero-card relative overflow-hidden rounded-[26px] px-6 py-7 sm:px-8">
                  <p className="portal-hero-eyebrow text-[10px] font-bold tracking-[0.22em] text-[#dfc78f]">PEOPLE & ACCESS</p>
                  <h2 className="mt-3 font-serif text-3xl tracking-tight">Manage the people behind the bank.</h2>
                  <p className="portal-hero-muted mt-2 max-w-2xl text-sm leading-6 text-slate-300">Create employee accounts, assign operational roles and manage access status from one place.</p>
                  <div className="mt-5 flex flex-wrap gap-2 text-[10px] text-slate-300">
                    {["Bank Staff", "KYC Reviewer", "Compliance Officer", "Principal Officer"].map((role) => <span key={role} className="rounded-full border border-white/15 bg-white/[0.06] px-3 py-1.5">{role}</span>)}
                  </div>
                </section>
                <EmployeeManagement />
                <div className="rounded-xl border border-[#e8d8b5] bg-[#fbf7ed] px-4 py-3 text-xs leading-5 text-[#755d32] dark:border-[#5c4b2b] dark:bg-[#292315] dark:text-[#e5d3a6]">
                  Employee creation and status changes are restricted by the backend to the ADMIN role. Employees receive access according to their assigned role; operational permissions remain enforced by Spring Security.
                </div>
              </div>
            )}

            {section === "risk" && <RiskComplianceManagement />}

            {section === "audit" && <AuditTrail />}

            <footer className="mt-9 flex flex-col justify-between gap-2 border-t border-[#e1e6ec] py-5 text-[10px] text-muted dark:border-[#29384c] sm:flex-row sm:items-center">
              <span>© Aureus Bank · Administrator workspace</span>
              <span>Access and actions are enforced by the banking backend.</span>
            </footer>
          </div>
        </div>
      </div>
    </main>
  );
}
