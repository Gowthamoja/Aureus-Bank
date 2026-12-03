"use client";

import { useState, type ReactNode } from "react";
import {
  Activity,
  BadgeCheck,
  BriefcaseBusiness,
  ChevronRight,
  Landmark,
  Menu,
//   ShieldAlert,
//   WalletCards,
  X,
  type LucideIcon,
} from "lucide-react";
import { ThemeToggle } from "@/components/layout/theme-toggle";
import { SignOutButton } from "@/components/layout/sign-out-button";
import { EmployeeNotificationCenter } from "@/components/employees/shared/employee-notification-center";

export type BankStaffSection = "overview" | "applications" | "accountApplications" | "accountManagement" | "teller" | "support" | "fraud" | "recovery" | "accounts";

export type BankStaffNavItem = {
  id: BankStaffSection;
  label: string;
  detail: string;
  icon: LucideIcon;
};

const sectionTitles: Record<BankStaffSection, string> = {
  overview: "Branch overview",
  applications: "Loan applications",
  accountApplications: "Account applications",
  accountManagement: "Account management",
  teller: "Teller operations",
  support: "Customer support",
  fraud: "Fraud review desk",
  recovery: "Loan recovery",
  accounts: "Account activity",
};

export function BankStaffPortalShell({
  firstName,
  lastName,
  active,
  onNavigate,
  navItems,
  children,
}: {
  firstName: string;
  lastName: string;
  active: BankStaffSection;
  onNavigate: (section: BankStaffSection) => void;
  navItems: BankStaffNavItem[];
  children: ReactNode;
}) {
  const [mobileOpen, setMobileOpen] = useState(false);
  const initials = `${firstName?.trim().charAt(0) ?? ""}${lastName?.trim().charAt(0) ?? ""}`.toUpperCase() || "BS";
  const displayName = [firstName, lastName].filter(Boolean).join(" ").trim() || "Bank staff";

  const navigation = (
    <>
      <div className="flex items-center gap-3 px-2">
        <div className="grid h-11 w-11 shrink-0 place-items-center rounded-xl border border-default bg-surface-secondary font-serif text-2xl italic text-accent">A</div>
        <div className="min-w-0">
          <p className="font-serif text-[19px] tracking-[0.12em] text-foreground">AUREUS<span className="text-accent">.</span></p>
          <p className="mt-0.5 text-[9px] font-semibold tracking-[0.22em] text-accent">BRANCH OPERATIONS</p>
        </div>
      </div>

      <div className="portal-sidebar-card mx-2 mt-8 rounded-2xl p-4">
        <div className="flex items-center gap-2 text-accent">
          <span className="grid h-8 w-8 place-items-center rounded-lg bg-accent-soft"><Landmark size={15} /></span>
          <span className="text-[9px] font-bold uppercase tracking-[0.18em]">Employee workspace</span>
        </div>
        <p className="mt-3 text-sm font-semibold text-foreground">Branch operations</p>
        <p className="mt-1 text-[11px] leading-5 text-muted">Customer service, transaction risk and lending follow-up.</p>
      </div>

      <div className="mb-3 mt-8 px-3 text-[9px] font-bold tracking-[0.2em] text-muted">WORKSPACE</div>
      <nav className="grid gap-1.5" aria-label="Bank staff navigation">
        {navItems.map((item) => {
          const activeItem = active === item.id;
          const Icon = item.icon;
          return (
            <button
              key={item.id}
              type="button"
              aria-current={activeItem ? "page" : undefined}
              onClick={() => {
                onNavigate(item.id);
                setMobileOpen(false);
              }}
              className={`portal-sidebar-nav-item group flex min-h-[54px] w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left ${activeItem ? "shadow-sm" : ""}`}
            >
              <span className="portal-sidebar-nav-icon grid h-9 w-9 shrink-0 place-items-center rounded-lg"><Icon size={17} /></span>
              <span className="min-w-0 flex-1">
                <span className="block text-xs font-semibold">{item.label}</span>
                <span className="portal-sidebar-nav-detail mt-0.5 block text-[10px]">{item.detail}</span>
              </span>
              {activeItem && <ChevronRight size={15} />}
            </button>
          );
        })}
      </nav>

      <div className="portal-sidebar-card mt-auto hidden rounded-xl p-3 lg:block">
        <div className="flex items-center gap-2">
          <span className="grid h-8 w-8 place-items-center rounded-lg bg-accent-soft text-accent"><BadgeCheck size={16} /></span>
          <div>
            <p className="text-[11px] font-semibold text-foreground">Protected workspace</p>
            <p className="mt-0.5 text-[10px] text-muted">Role-based access enforced</p>
          </div>
        </div>
      </div>

    </>
  );

  return (
    <div className="min-h-screen bg-background text-foreground">
      <div className="min-h-screen lg:grid lg:grid-cols-[258px_minmax(0,1fr)]">
        <aside className="portal-sidebar portal-sidebar-scroll relative z-20 hidden min-h-0 flex-col overflow-y-auto px-4 py-6 lg:sticky lg:top-0 lg:flex lg:h-screen lg:px-5 lg:py-7">
          {navigation}
        </aside>

        {mobileOpen && <button type="button" aria-label="Close navigation" className="fixed inset-0 z-40 bg-slate-950/55 backdrop-blur-[2px] lg:hidden" onClick={() => setMobileOpen(false)} />}
        <aside className={`portal-sidebar portal-sidebar-scroll fixed inset-y-0 left-0 z-50 flex w-[290px] flex-col overflow-y-auto px-5 py-7 shadow-2xl transition-transform duration-300 lg:hidden ${mobileOpen ? "translate-x-0" : "-translate-x-full"}`}>
          <button type="button" aria-label="Close navigation" onClick={() => setMobileOpen(false)} className="absolute right-4 top-4 rounded-lg p-2 text-muted transition hover:bg-surface-secondary hover:text-foreground"><X size={18} /></button>
          {navigation}
        </aside>

        <div className="min-w-0">
          <header className="sticky top-0 z-30 flex min-h-[76px] items-center justify-between gap-4 border-b border-default bg-surface/90 px-4 backdrop-blur-xl sm:px-7 xl:px-9">
            <div className="flex min-w-0 items-center gap-3">
              <button type="button" aria-label="Open navigation" onClick={() => setMobileOpen(true)} className="grid h-9 w-9 shrink-0 place-items-center rounded-lg border border-[#dce2e9] text-[#40536a] transition hover:border-[#c6a15b] dark:border-[#34445a] dark:text-slate-200 lg:hidden"><Menu size={17} /></button>
              <div className="min-w-0">
                <p className="truncate text-[9px] font-bold tracking-[0.2em] text-accent">AUREUS BANK / BRANCH OPERATIONS</p>
                <h1 className="mt-1 truncate text-base font-semibold tracking-tight text-foreground sm:text-lg">{sectionTitles[active]}</h1>
              </div>
            </div>
            <div className="flex shrink-0 items-center gap-3 sm:gap-4">
              <EmployeeNotificationCenter />
              <ThemeToggle />
              <SignOutButton compact className="inline-flex min-h-9 items-center justify-center gap-2 rounded-xl border border-[#dce2e9] px-3 text-xs font-semibold text-[#40536a] transition hover:bg-[#f2f4f7] dark:border-[#34445a] dark:text-slate-200 dark:hover:bg-white/[0.06]" />
              <div className="hidden items-center gap-2 border-l border-[#e2e7ed] pl-4 dark:border-[#34445a] sm:flex">
                <span className="grid h-9 w-9 place-items-center rounded-full bg-[#efe7d7] text-[11px] font-bold text-[#6d552d]">{initials}</span>
                <div className="max-w-[150px]">
                  <p className="truncate text-xs font-semibold text-[#17283d] dark:text-[#edf1f7]">{displayName}</p>
                  <p className="mt-0.5 text-[9px] text-slate-500 dark:text-slate-400">Bank Staff</p>
                </div>
              </div>
              <span className="hidden h-8 w-px bg-[#e2e7ed] dark:bg-[#34445a] sm:block" />
              <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-1.5 text-[9px] font-semibold text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-300"><Activity size={11} /> Secure session</span>
            </div>
          </header>

          <main className="mx-auto w-full max-w-[1540px] px-4 py-6 sm:px-7 sm:py-8 xl:px-9">
            {children}
            <footer className="mt-12 flex flex-wrap items-center justify-between gap-2 border-t border-[#e2e7ed] pt-5 text-[10px] text-slate-500 dark:border-[#29384c] dark:text-slate-400">
              <span>© {new Date().getFullYear()} Aureus Bank · Internal operations</span>
              <span className="inline-flex items-center gap-1.5"><BriefcaseBusiness size={12} /> Authorized Bank Staff access only</span>
            </footer>
          </main>
        </div>
      </div>
    </div>
  );
}
