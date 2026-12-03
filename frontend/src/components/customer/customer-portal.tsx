"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Activity,
  ArrowLeftRight,
  Bell,
  ChevronRight,
  CircleUserRound,
  FileCheck2,
  LayoutDashboard,
  Landmark,
  Menu,
  RefreshCw,
  ShieldCheck,
  Wallet,
  X,
} from "lucide-react";
import { ThemeToggle } from "@/components/layout/theme-toggle";
import { SignOutButton } from "@/components/layout/sign-out-button";
import { CustomerOverview, type CustomerAccountSummary, type CustomerLoanSummary, type CustomerTransactionSummary } from "@/components/customer/customer-overview";
import { CustomerAccountsWorkspace, CustomerKycWorkspace, CustomerLoansWorkspace, CustomerMoneyMovementWorkspace, CustomerNotificationsWorkspace } from "@/components/customer/customer-workspaces";
import { CustomerTransactionsWorkspace } from "@/components/customer/customer-transactions-workspace";
import { CustomerProfileWorkspace } from "@/components/customer/customer-profile-workspace";
import { CustomerSecurityWorkspace } from "@/components/customer/customer-security-workspace";

type Section = "overview" | "accounts" | "transfers" | "transactions" | "loans" | "kyc" | "notifications" | "profile" | "security";
type KycSubmission = { id: string; status: string; submittedAt: string };
type TransactionPage = { content?: CustomerTransactionSummary[] };

const sections: {
  id: Section;
  label: string;
  description: string;
  icon: typeof LayoutDashboard;
  requiresActiveAccount?: boolean;
}[] = [
  { id: "overview", label: "Overview", description: "Your banking at a glance", icon: LayoutDashboard },
  { id: "accounts", label: "My accounts", description: "Accounts & applications", icon: Wallet },
  { id: "transfers", label: "Money movement", description: "Transfer, deposit & withdraw", icon: ArrowLeftRight, requiresActiveAccount: true },
  { id: "transactions", label: "Transactions", description: "Your account activity", icon: Activity },
  { id: "loans", label: "Loans", description: "Applications & repayments", icon: Landmark },
  { id: "kyc", label: "Identity verification", description: "KYC documents & status", icon: FileCheck2 },
  { id: "notifications", label: "Notifications", description: "Important banking updates", icon: Bell },
  { id: "profile", label: "My profile", description: "Personal information", icon: CircleUserRound },
  { id: "security", label: "Security", description: "Transaction PIN & safety", icon: ShieldCheck },
];

const validSections = new Set<Section>(sections.map((section) => section.id));

function isSection(value: string | undefined): value is Section {
  return !!value && validSections.has(value as Section);
}

function getInitials(firstName: string, lastName: string) {
  return `${firstName.trim().charAt(0)}${lastName.trim().charAt(0)}`.toUpperCase() || "A";
}

async function getJson<T>(url: string, signal?: AbortSignal): Promise<T> {
  const response = await fetch(url, { cache: "no-store", signal });
  const body = await response.json().catch(() => null);
  if (!response.ok) {
    throw new Error(typeof body?.message === "string" ? body.message : `Request failed (${response.status}).`);
  }
  return body as T;
}

export function CustomerPortal({
  firstName,
  lastName,
  email,
  initialSection,
  initialOperation,
  initialLoanId,
}: {
  firstName: string;
  lastName: string;
  email: string;
  initialSection?: string;
  initialOperation?: string;
  initialLoanId?: string;
}) {
  const [activeSection, setActiveSection] = useState<Section>(() => isSection(initialSection) ? initialSection : "overview");
  const [moneyOperation, setMoneyOperation] = useState<string | undefined>(initialOperation);
  const [loanSelection, setLoanSelection] = useState<string | undefined>(initialLoanId);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [accounts, setAccounts] = useState<CustomerAccountSummary[]>([]);
  const [transactions, setTransactions] = useState<CustomerTransactionSummary[]>([]);
  const [loans, setLoans] = useState<CustomerLoanSummary[]>([]);
  const [kycStatus, setKycStatus] = useState("");
  const [pinConfigured, setPinConfigured] = useState<boolean | null>(null);
  const [pinError, setPinError] = useState("");
  const [unreadCount, setUnreadCount] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [accountError, setAccountError] = useState("");
  const [transactionError, setTransactionError] = useState("");
  const [loanError, setLoanError] = useState("");
  const [kycError, setKycError] = useState("");
  const [loanRefreshToken, setLoanRefreshToken] = useState(0);
  const [sectionRefreshToken, setSectionRefreshToken] = useState(0);

  const loadSummary = useCallback(async (signal?: AbortSignal) => {
    const results = await Promise.allSettled([
      getJson<CustomerAccountSummary[]>("/api/customer/accounts", signal),
      getJson<TransactionPage>("/api/customer/transactions?page=0&size=5", signal),
      getJson<CustomerLoanSummary[]>("/api/customer/loans", signal),
      getJson<KycSubmission[]>("/api/customer/kyc", signal),
      getJson<unknown[]>("/api/customer/notifications/unread", signal),
      getJson<{ configured: boolean }>("/api/pin/status", signal),
    ] as const);

    if (signal?.aborted) return;

    const [accountResult, transactionResult, loanResult, kycResult, notificationResult, pinResult] = results;

    if (accountResult.status === "fulfilled") {
      if (Array.isArray(accountResult.value)) {
        setAccounts(accountResult.value);
        setAccountError("");
      } else {
        setAccounts([]);
        setAccountError("The account service returned an unexpected response.");
      }
    } else {
      setAccounts([]);
      setAccountError(accountResult.reason instanceof Error ? accountResult.reason.message : "Unable to load your accounts.");
    }

    if (transactionResult.status === "fulfilled") {
      if (Array.isArray(transactionResult.value?.content)) {
        setTransactions(transactionResult.value.content);
        setTransactionError("");
      } else {
        setTransactions([]);
        setTransactionError("The transaction service returned an unexpected response.");
      }
    } else {
      setTransactions([]);
      setTransactionError(transactionResult.reason instanceof Error ? transactionResult.reason.message : "Unable to load recent transactions.");
    }

    if (loanResult.status === "fulfilled") {
      if (Array.isArray(loanResult.value)) {
        setLoans(loanResult.value);
        setLoanError("");
      } else {
        setLoans([]);
        setLoanError("The loan service returned an unexpected response.");
      }
    } else {
      setLoans([]);
      setLoanError(loanResult.reason instanceof Error ? loanResult.reason.message : "Unable to load your loans.");
    }

    if (kycResult.status === "fulfilled") {
      if (Array.isArray(kycResult.value)) {
        const latest = [...kycResult.value].sort((a, b) => new Date(b.submittedAt || 0).getTime() - new Date(a.submittedAt || 0).getTime())[0];
        setKycStatus(latest?.status ?? "");
        setKycError("");
      } else {
        setKycStatus("");
        setKycError("The KYC service returned an unexpected response.");
      }
    } else {
      setKycStatus("");
      setKycError(kycResult.reason instanceof Error ? kycResult.reason.message : "Unable to load KYC status.");
    }

    if (notificationResult.status === "fulfilled") {
      setUnreadCount(Array.isArray(notificationResult.value) ? notificationResult.value.length : null);
    } else {
      setUnreadCount(null);
    }

    if (pinResult.status === "fulfilled" && typeof pinResult.value?.configured === "boolean") {
      setPinConfigured(pinResult.value.configured);
      setPinError("");
    } else {
      setPinConfigured(null);
      setPinError(pinResult.status === "rejected" && pinResult.reason instanceof Error ? pinResult.reason.message : "Transaction PIN status is unavailable.");
    }

    setLoading(false);
    setRefreshing(false);
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    let isCurrent = true;

    Promise.allSettled([
      getJson<CustomerAccountSummary[]>("/api/customer/accounts", controller.signal),
      getJson<TransactionPage>("/api/customer/transactions?page=0&size=5", controller.signal),
      getJson<CustomerLoanSummary[]>("/api/customer/loans", controller.signal),
      getJson<KycSubmission[]>("/api/customer/kyc", controller.signal),
      getJson<unknown[]>("/api/customer/notifications/unread", controller.signal),
      getJson<{ configured: boolean }>("/api/pin/status", controller.signal),
    ] as const).then((results) => {
      if (!isCurrent || controller.signal.aborted) return;

      const [accountResult, transactionResult, loanResult, kycResult, notificationResult] = results;

      if (accountResult.status === "fulfilled" && Array.isArray(accountResult.value)) {
        setAccounts(accountResult.value);
        setAccountError("");
      } else {
        setAccounts([]);
        setAccountError(
          accountResult.status === "rejected"
            ? accountResult.reason instanceof Error ? accountResult.reason.message : "Unable to load your accounts."
            : "The account service returned an unexpected response.",
        );
      }

      if (transactionResult.status === "fulfilled" && Array.isArray(transactionResult.value?.content)) {
        setTransactions(transactionResult.value.content);
        setTransactionError("");
      } else {
        setTransactions([]);
        setTransactionError(
          transactionResult.status === "rejected"
            ? transactionResult.reason instanceof Error ? transactionResult.reason.message : "Unable to load recent transactions."
            : "The transaction service returned an unexpected response.",
        );
      }

      if (loanResult.status === "fulfilled" && Array.isArray(loanResult.value)) {
        setLoans(loanResult.value);
        setLoanError("");
      } else {
        setLoans([]);
        setLoanError(
          loanResult.status === "rejected"
            ? loanResult.reason instanceof Error ? loanResult.reason.message : "Unable to load your loans."
            : "The loan service returned an unexpected response.",
        );
      }

      if (kycResult.status === "fulfilled" && Array.isArray(kycResult.value)) {
        const latest = [...kycResult.value].sort(
          (a, b) => new Date(b.submittedAt || 0).getTime() - new Date(a.submittedAt || 0).getTime(),
        )[0];
        setKycStatus(latest?.status ?? "");
        setKycError("");
      } else {
        setKycStatus("");
        setKycError(
          kycResult.status === "rejected"
            ? kycResult.reason instanceof Error ? kycResult.reason.message : "Unable to load KYC status."
            : "The KYC service returned an unexpected response.",
        );
      }

      setUnreadCount(
        notificationResult.status === "fulfilled" && Array.isArray(notificationResult.value)
          ? notificationResult.value.length
          : null,
      );
      setLoading(false);
    }).catch(() => {
      if (!isCurrent || controller.signal.aborted) return;
      setLoading(false);
    });

    return () => {
      isCurrent = false;
      controller.abort();
    };
  }, []);

  const activeAccounts = useMemo(
    () => accounts.filter((account) => account.status.toUpperCase() === "ACTIVE"),
    [accounts],
  );
  const hasActiveAccount = activeAccounts.length > 0;
  const selectedMeta = sections.find((section) => section.id === activeSection) ?? sections[0];
  const displayedSection: Section =
    selectedMeta.requiresActiveAccount && !hasActiveAccount ? "overview" : activeSection;
  const currentMeta = sections.find((section) => section.id === displayedSection) ?? sections[0];

  const navigate = useCallback((section: string) => {
    if (!isSection(section)) return;
    const target = sections.find((item) => item.id === section);
    if (target?.requiresActiveAccount && !hasActiveAccount) return;
    setActiveSection(section);
    if (section !== "transfers") setMoneyOperation(undefined);
    if (section !== "loans") setLoanSelection(undefined);
    setMobileOpen(false);
    const nextUrl = section === "overview" ? "/" : `/?section=${encodeURIComponent(section)}`;
    window.history.replaceState(null, "", nextUrl);
    window.scrollTo({ top: 0, behavior: "smooth" });
  }, [hasActiveAccount]);

  function refreshSummary() {
    setRefreshing(true);
    void loadSummary();
  }

  function refreshCurrentSection() {
    setSectionRefreshToken((value) => value + 1);
    refreshSummary();
  }

  function onLoanApplicationSuccess() {
    setLoanRefreshToken((value) => value + 1);
    refreshSummary();
  }

  const fullName = [firstName, lastName].filter(Boolean).join(" ").trim() || "Aureus customer";
  const initials = getInitials(firstName || "A", lastName || "");

  const navigation = (
    <>
      <div className="flex items-center gap-3 px-2">
        <div className="grid h-10 w-10 shrink-0 place-items-center rounded-xl border border-default bg-surface-secondary font-serif text-2xl italic text-accent">A</div>
        <div className="min-w-0"><p className="font-serif text-[19px] tracking-[0.12em] text-foreground">AUREUS</p><p className="mt-0.5 text-[9px] font-semibold tracking-[0.24em] text-accent">PERSONAL BANKING</p></div>
      </div>

      <div className="portal-sidebar-card mx-2 mt-8 rounded-xl px-3 py-3">
        <p className="text-[9px] font-semibold tracking-[0.2em] text-accent">YOUR WORKSPACE</p>
        <p className="mt-1 truncate text-sm font-semibold text-foreground">{fullName}</p>
        <p className="mt-0.5 text-[11px] text-muted">Personal banking customer</p>
      </div>

      <nav className="mt-7 space-y-1.5" aria-label="Customer banking navigation">
        <p className="mb-3 px-3 text-[9px] font-bold tracking-[0.2em] text-muted">BANKING</p>
        {sections.slice(0, 6).map((item) => <CustomerNavItem key={item.id} item={item} active={displayedSection === item.id} disabled={!!item.requiresActiveAccount && !hasActiveAccount} onClick={() => navigate(item.id)} />)}
        <p className="mb-3 mt-6 px-3 text-[9px] font-bold tracking-[0.2em] text-muted">PERSONAL</p>
        {sections.slice(6).map((item) => <CustomerNavItem key={item.id} item={item} active={displayedSection === item.id} disabled={!!item.requiresActiveAccount && !hasActiveAccount} onClick={() => navigate(item.id)} />)}
      </nav>

      <div className="portal-sidebar-card mt-auto hidden rounded-xl p-3 lg:block">
        <div className="flex items-center gap-2"><span className="grid h-8 w-8 place-items-center rounded-lg bg-accent-soft text-accent"><ShieldCheck size={16} /></span><div><p className="text-[11px] font-semibold text-foreground">Protected banking</p><p className="mt-0.5 text-[10px] text-muted">Secure, role-based access</p></div></div>
        <p className="mt-2 text-[10px] leading-5 text-muted">Never share your sign-in password or transaction PIN with anyone.</p>
      </div>


    </>
  );

  return (
    <main className="min-h-screen bg-background text-foreground">
      <div className="min-h-screen lg:grid lg:grid-cols-[258px_minmax(0,1fr)]">
        <aside className="portal-sidebar portal-sidebar-scroll relative z-20 hidden min-h-0 flex-col overflow-y-auto overscroll-contain px-4 py-5 lg:sticky lg:top-0 lg:flex lg:h-dvh lg:px-5 lg:py-7">{navigation}</aside>

        {mobileOpen && <button type="button" aria-label="Close navigation overlay" className="fixed inset-0 z-40 bg-black/45 lg:hidden" onClick={() => setMobileOpen(false)} />}
        <aside className={`portal-sidebar portal-sidebar-scroll fixed inset-y-0 left-0 z-50 flex w-[286px] flex-col overflow-y-auto px-4 py-6 transition-transform lg:hidden ${mobileOpen ? "translate-x-0" : "-translate-x-full"}`}>
          <button type="button" aria-label="Close navigation" onClick={() => setMobileOpen(false)} className="absolute right-3 top-3 rounded-lg p-2 text-muted hover:bg-surface-secondary"><X size={17} /></button>
          {navigation}
        </aside>

        <div className="min-w-0">
          <header className="sticky top-0 z-30 flex min-h-[76px] items-center justify-between gap-4 border-b border-default bg-surface/90 px-4 backdrop-blur-xl sm:px-7 xl:px-10">
            <div className="flex min-w-0 items-center gap-3">
              <button type="button" aria-label="Open navigation" onClick={() => setMobileOpen(true)} className="rounded-lg border border-default p-2 lg:hidden"><Menu size={18} /></button>
              <div className="min-w-0"><p className="text-[9px] font-bold tracking-[0.2em] text-accent">AUREUS BANK / PERSONAL BANKING</p><h1 className="mt-1 truncate text-base font-semibold tracking-tight sm:text-lg">{currentMeta.label}</h1></div>
            </div>
            <div className="flex shrink-0 items-center gap-2 sm:gap-3">
              <button type="button" onClick={refreshCurrentSection} disabled={refreshing} aria-label={`Refresh ${currentMeta.label.toLowerCase()} data`} title={`Refresh ${currentMeta.label.toLowerCase()} data`} className="inline-flex h-9 items-center justify-center gap-2 rounded-xl border border-default bg-surface px-2.5 text-muted transition hover:border-accent hover:text-accent disabled:opacity-50 sm:px-3">
                <RefreshCw size={15} className={refreshing ? "animate-spin" : ""} />
                <span className="hidden text-[11px] font-semibold sm:inline">Refresh</span>
              </button>
              <button type="button" onClick={() => navigate("notifications")} aria-label={unreadCount === null ? "Notification status unavailable" : `${unreadCount} unread notifications`} className="relative grid h-9 w-9 place-items-center rounded-xl border border-default bg-surface text-muted hover:bg-surface-secondary"><Bell size={17} />{unreadCount !== null && unreadCount > 0 && <span className="absolute -right-1 -top-1 grid min-h-4 min-w-4 place-items-center rounded-full bg-[#c49b52] px-1 text-[9px] font-bold text-[#142b4a]">{unreadCount > 99 ? "99+" : unreadCount}</span>}</button>
              <ThemeToggle />
              <SignOutButton compact className="inline-flex min-h-9 items-center justify-center gap-2 rounded-xl border border-default px-3 text-xs font-semibold text-muted transition hover:bg-surface-secondary hover:text-foreground" />
              <div className="hidden items-center gap-2.5 border-l border-default pl-3 sm:flex"><span className="grid h-9 w-9 place-items-center rounded-full bg-[#efe7d7] text-xs font-bold text-[#6d552d]">{initials}</span><div className="max-w-[180px]"><p className="truncate text-xs font-semibold">{fullName}</p><p className="mt-0.5 text-[10px] text-muted">{email || "Personal customer"}</p></div></div>
            </div>
          </header>

          <div className="mx-auto w-full max-w-[1500px] px-4 py-6 sm:px-7 sm:py-8 xl:px-10">
            {displayedSection === "overview" && <CustomerOverview firstName={firstName} accounts={accounts} transactions={transactions} loans={loans} kycStatus={kycStatus} pinConfigured={pinConfigured} pinError={pinError} unreadCount={unreadCount} loading={loading} accountError={accountError} transactionError={transactionError} loanError={loanError} kycError={kycError} onNavigate={navigate} />}
            {displayedSection === "accounts" && <CustomerAccountsWorkspace key={`accounts-${sectionRefreshToken}`} onApplicationSuccess={refreshSummary} />}
            {displayedSection === "transfers" && <CustomerMoneyMovementWorkspace key={`transfers-${sectionRefreshToken}`} onSuccess={refreshSummary} initialOperation={moneyOperation} />}
            {displayedSection === "transactions" && <CustomerTransactionsWorkspace key={`transactions-${sectionRefreshToken}`} />}
            {displayedSection === "loans" && <CustomerLoansWorkspace key={`loans-${sectionRefreshToken}`} onApplicationSuccess={onLoanApplicationSuccess} onRepaymentSuccess={refreshSummary} refreshToken={loanRefreshToken} initialLoanId={loanSelection} />}
            {displayedSection === "kyc" && <CustomerKycWorkspace key={`kyc-${sectionRefreshToken}`} onSubmissionSuccess={refreshSummary} />}
            {displayedSection === "notifications" && <CustomerNotificationsWorkspace key={`notifications-${sectionRefreshToken}`} onNotificationsChanged={refreshSummary} />}
            {displayedSection === "profile" && <CustomerProfileWorkspace key={`profile-${sectionRefreshToken}`} email={email} firstName={firstName} lastName={lastName} />}
            {displayedSection === "security" && <CustomerSecurityWorkspace key={`security-${sectionRefreshToken}`} />}

            <footer className="mt-10 flex flex-col justify-between gap-2 border-t border-[#e1e6ec] py-5 text-[10px] text-muted dark:border-[#29384c] sm:flex-row sm:items-center">
              <span>© Aureus Bank · Personal banking</span>
              <span className="flex items-center gap-1.5"><ShieldCheck size={12} /> Your banking access is protected by the Aureus security platform.</span>
            </footer>
          </div>
        </div>
      </div>
    </main>
  );
}

function CustomerNavItem({
  item,
  active,
  disabled,
  onClick,
}: {
  item: (typeof sections)[number];
  active: boolean;
  disabled: boolean;
  onClick: () => void;
}) {
  const Icon = item.icon;
  return (
    <button type="button" onClick={onClick} disabled={disabled} title={disabled ? "Available after an account is activated" : item.description} aria-current={active ? "page" : undefined} className={`portal-sidebar-nav-item group flex min-h-[54px] w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left ${active ? "shadow-sm" : ""} disabled:cursor-not-allowed disabled:opacity-40 disabled:hover:bg-transparent`}>
      <span className="portal-sidebar-nav-icon grid h-9 w-9 shrink-0 place-items-center rounded-lg"><Icon size={17} /></span>
      <span className="min-w-0 flex-1"><span className="block text-xs font-semibold">{item.label}</span><span className="portal-sidebar-nav-detail mt-0.5 block text-[10px]">{disabled ? "Available after account activation" : item.description}</span></span>
      {active && <ChevronRight size={15} />}
    </button>
  );
}
