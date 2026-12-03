"use client";

import { useState, type ReactNode } from "react";
import {
  Activity, BadgeCheck, BriefcaseBusiness, ChevronRight, CircleUserRound,
  FileCheck2, Landmark, Menu, Scale, ShieldCheck, X,
} from "lucide-react";
import { ThemeToggle } from "@/components/layout/theme-toggle";
import { SignOutButton } from "@/components/layout/sign-out-button";
import { EmployeeNotificationCenter } from "@/components/employees/shared/employee-notification-center";

export type EmployeeRole = "BANK_STAFF" | "KYC_REVIEWER" | "COMPLIANCE_OFFICER" | "PRINCIPAL_OFFICER";
export type EmployeeNavItem = { id: string; label: string; description?: string };

const roleMeta: Record<EmployeeRole, { label: string; eyebrow: string; icon: typeof Landmark }> = {
  BANK_STAFF: { label: "Bank Staff", eyebrow: "BRANCH OPERATIONS", icon: Landmark },
  KYC_REVIEWER: { label: "KYC Reviewer", eyebrow: "CUSTOMER VERIFICATION", icon: FileCheck2 },
  COMPLIANCE_OFFICER: { label: "Compliance Officer", eyebrow: "FINANCIAL CRIME COMPLIANCE", icon: ShieldCheck },
  PRINCIPAL_OFFICER: { label: "Principal Officer", eyebrow: "REGULATORY OVERSIGHT", icon: Scale },
};

export function EmployeeShell({
  role,
  firstName,
  lastName,
  active,
  onNavigate,
  navItems,
  children,
}: {
  role: EmployeeRole;
  firstName: string;
  lastName: string;
  active: string;
  onNavigate: (id: string) => void;
  navItems: EmployeeNavItem[];
  children: ReactNode;
}) {
  const [mobileOpen, setMobileOpen] = useState(false);
  const meta = roleMeta[role];
  const RoleIcon = meta.icon;
  const initials = `${firstName.charAt(0)}${lastName.charAt(0)}`.toUpperCase() || "E";

  const navigation = (
    <>
      <div className="mb-8 flex items-center gap-3 px-2">
        <div className="grid h-11 w-11 place-items-center rounded-full border border-[#c6a15b]/60 bg-[#142b4a] text-[#e7ce9b]"><Landmark size={21} /></div>
        <div><p className="font-serif text-lg tracking-[0.16em]">AUREUS<span className="text-[#c6a15b]">.</span></p><p className="mt-0.5 text-[9px] tracking-[0.22em] text-muted">EMPLOYEE PORTAL</p></div>
      </div>
      <div className="mb-3 px-3 text-[9px] font-bold tracking-[0.2em] text-muted">WORKSPACE</div>
      <nav className="grid gap-1.5">
        {navItems.map((item, index) => {
          const activeItem = active === item.id;
          const ItemIcon = index === 0 ? BriefcaseBusiness : index === 1 ? Activity : index === 2 ? BadgeCheck : CircleUserRound;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => { onNavigate(item.id); setMobileOpen(false); }}
              aria-current={activeItem ? "page" : undefined}
              className={`portal-sidebar-nav-item group flex min-h-[54px] w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left ${activeItem ? "shadow-sm" : ""}`}
            >
              <span className="portal-sidebar-nav-icon grid h-9 w-9 shrink-0 place-items-center rounded-lg"><ItemIcon size={16} /></span>
              <span className="min-w-0 flex-1">
                <span className="block text-xs font-semibold">{item.label}</span>
                {item.description && <span className="portal-sidebar-nav-detail mt-0.5 block text-[10px]">{item.description}</span>}
              </span>
              {activeItem && <ChevronRight className="shrink-0" size={14} />}
            </button>
          );
        })}
      </nav>
      <div className="mt-auto">
        <div className="portal-sidebar-card rounded-xl p-3">
          <div className="flex items-center gap-2 text-accent"><ShieldCheck size={16} /><span className="text-[10px] font-bold tracking-wide">SECURE WORKSPACE</span></div>
          <p className="mt-2 text-[10px] leading-5 text-muted">Your access is controlled by your assigned employee role and verified by the banking server.</p>
        </div>
      </div>
    </>
  );

  return (
    <div className="min-h-screen bg-background text-foreground">
      <aside className="portal-sidebar portal-sidebar-scroll fixed inset-y-0 left-0 z-30 hidden w-[258px] flex-col overflow-y-auto overscroll-contain px-5 py-7 lg:flex">{navigation}</aside>
      {mobileOpen && <button type="button" aria-label="Close navigation overlay" className="fixed inset-0 z-40 bg-black/40 lg:hidden" onClick={() => setMobileOpen(false)} />}
      <aside className={`portal-sidebar portal-sidebar-scroll fixed inset-y-0 left-0 z-50 flex w-[280px] flex-col overflow-y-auto overscroll-contain px-5 py-7 transition-transform lg:hidden ${mobileOpen ? "translate-x-0" : "-translate-x-full"}`}>
        <button type="button" aria-label="Close navigation" onClick={() => setMobileOpen(false)} className="absolute right-4 top-4 rounded-lg p-2 hover:bg-surface-secondary"><X size={18} /></button>
        {navigation}
      </aside>
      <div className="lg:pl-[258px]">
        <header className="sticky top-0 z-20 flex h-[72px] items-center justify-between border-b border-default bg-surface/90 px-5 backdrop-blur-xl sm:px-8">
          <div className="flex min-w-0 items-center gap-3">
            <button type="button" aria-label="Open navigation" onClick={() => setMobileOpen(true)} className="rounded-lg border border-default p-2 lg:hidden"><Menu size={18} /></button>
            <div className="hidden h-9 w-9 place-items-center rounded-xl bg-accent-soft text-accent sm:grid"><RoleIcon size={18} /></div>
            <div className="min-w-0"><p className="text-[9px] font-bold tracking-[0.2em] text-accent">{meta.eyebrow}</p><p className="mt-1 truncate text-xs font-semibold">{meta.label} workspace</p></div>
          </div>
          <div className="flex shrink-0 items-center gap-2 sm:gap-3">
            <EmployeeNotificationCenter />
            <ThemeToggle />
            <SignOutButton compact className="inline-flex min-h-9 items-center justify-center gap-2 rounded-xl border border-default px-3 text-xs font-semibold text-muted transition hover:bg-surface-secondary hover:text-foreground" />
            <div className="hidden items-center gap-2.5 border-l border-default pl-4 sm:flex">
              <span className="grid h-9 w-9 place-items-center rounded-full bg-[#efe7d7] text-xs font-bold text-[#6d552d]">{initials}</span>
              <div><p className="text-xs font-semibold">{firstName} {lastName}</p><p className="mt-0.5 text-[9px] text-muted">{meta.label}</p></div>
            </div>
          </div>
        </header>
        <main className="mx-auto w-full max-w-[1500px] px-5 py-7 sm:px-8 sm:py-9">
          {children}
          <footer className="mt-12 flex flex-wrap items-center justify-between gap-2 border-t border-default pt-5 text-[10px] text-muted">
            <span>© {new Date().getFullYear()} Aureus Bank · Internal operations</span>
            <span className="flex items-center gap-1.5"><ShieldCheck size={12} /> Authorized employee access only</span>
          </footer>
        </main>
      </div>
    </div>
  );
}
