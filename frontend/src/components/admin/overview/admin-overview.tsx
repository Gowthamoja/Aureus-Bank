"use client";

import type { ReactNode } from "react";
import {
  Activity,
  Banknote,
  Building2,
  CheckCircle2,
  ChevronRight,
  CircleAlert,
  Clock3,
  Users,
  Wallet,
} from "lucide-react";
import {
  Area,
  AreaChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";

type MetricValue = number | string | null;

type MonthlyMetric = {
  month: string;
  volume: number;
  transactionCount: number;
};

export type AdminDashboardData = {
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

type Props = {
  data: AdminDashboardData;
  loading: boolean;
  error: string;
  onRetry: () => void;
  onNavigate: (section: "team" | "risk" | "audit") => void;
};

const numberFormat = new Intl.NumberFormat("en-IN");
const moneyFormat = new Intl.NumberFormat("en-IN", {
  style: "currency",
  currency: "INR",
  maximumFractionDigits: 0,
});
const compactFormat = new Intl.NumberFormat("en-IN", {
  notation: "compact",
  maximumFractionDigits: 1,
});
const chartColors = ["#b88d45", "#6485ad", "#4c9277"];

function numeric(value: MetricValue): number {
  const parsed = Number(value ?? 0);
  return Number.isFinite(parsed) ? parsed : 0;
}

function count(value: MetricValue): string {
  return numberFormat.format(numeric(value));
}

function currency(value: MetricValue): string {
  return moneyFormat.format(numeric(value));
}

function compactCurrency(value: number): string {
  return compactFormat.format(value);
}

function monthLabel(value: string): string {
  const [year, month] = value.split("-");
  if (!year || !month) return value;
  return new Date(Number(year), Number(month) - 1, 1).toLocaleDateString("en-IN", {
    month: "short",
  });
}

function SectionHeading({ eyebrow, title, detail }: { eyebrow: string; title: string; detail?: string }) {
  return (
    <div>
      <p className="text-[10px] font-bold uppercase tracking-[0.19em] text-[#a88443]">{eyebrow}</p>
      <h2 className="mt-1.5 text-lg font-semibold tracking-tight text-foreground">{title}</h2>
      {detail && <p className="mt-1 text-xs leading-5 text-muted">{detail}</p>}
    </div>
  );
}

function MetricCard({
  label,
  value,
  detail,
  icon: Icon,
  tone,
}: {
  label: string;
  value: string;
  detail: string;
  icon: typeof Users;
  tone: "blue" | "gold" | "green" | "violet";
}) {
  const tones = {
    blue: "bg-[#edf3fa] text-[#557ba7] dark:bg-[#20364f] dark:text-[#a7c5e7]",
    gold: "bg-[#f6f0e4] text-[#9b742d] dark:bg-[#40351f] dark:text-[#e5c477]",
    green: "bg-[#eaf3ee] text-[#43836b] dark:bg-[#1d3b32] dark:text-[#80c4a4]",
    violet: "bg-[#f0eef8] text-[#7766a5] dark:bg-[#302b46] dark:text-[#b8a9e5]",
  };

  return (
    <article className="group rounded-2xl border border-default bg-surface p-5 shadow-[0_5px_22px_rgba(18,35,57,0.035)] transition duration-200 hover:-translate-y-0.5 hover:shadow-[0_12px_30px_rgba(18,35,57,0.075)]">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-xs font-medium text-muted">{label}</p>
          <p className="mt-3 truncate text-[27px] font-semibold tracking-tight text-foreground">{value}</p>
        </div>
        <span className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${tones[tone]}`}>
          <Icon size={19} strokeWidth={1.8} />
        </span>
      </div>
      <p className="mt-3 text-[11px] leading-5 text-muted">{detail}</p>
    </article>
  );
}

function Panel({
  title,
  description,
  action,
  children,
  className = "",
}: {
  title: string;
  description: string;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
}) {
  return (
    <section className={`min-w-0 rounded-2xl border border-default bg-surface p-5 shadow-[0_5px_22px_rgba(18,35,57,0.035)] sm:p-6 ${className}`}>
      <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="text-sm font-semibold tracking-tight text-foreground">{title}</h3>
          <p className="mt-1 text-[11px] leading-5 text-muted">{description}</p>
        </div>
        {action}
      </div>
      {children}
    </section>
  );
}

function EmptyChart({ title, detail }: { title: string; detail: string }) {
  return (
    <div className="flex h-full min-h-[220px] flex-col items-center justify-center rounded-xl border border-dashed border-default px-5 text-center">
      <Activity size={22} className="text-muted" />
      <p className="mt-3 text-xs font-semibold text-foreground">{title}</p>
      <p className="mt-1 max-w-xs text-[11px] leading-5 text-muted">{detail}</p>
    </div>
  );
}

export function AdminOverview({ data, loading, error, onRetry, onNavigate }: Props) {
  const transactionTotal =
    numeric(data.completedTransactions) +
    numeric(data.pendingTransactions) +
    numeric(data.failedTransactions);

  const transactionMix = [
    { name: "Deposits", value: numeric(data.totalDepositAmount) },
    { name: "Withdrawals", value: numeric(data.totalWithdrawalAmount) },
    { name: "Transfers", value: numeric(data.totalTransferAmount) },
  ];
  const hasMix = transactionMix.some((item) => item.value > 0);
  const currentMonth = new Date().toLocaleDateString("en-IN", { month: "long", year: "numeric" });

  const statusItems = [
    { label: "Completed", value: numeric(data.completedTransactions), color: "bg-emerald-500" },
    { label: "Pending", value: numeric(data.pendingTransactions), color: "bg-amber-500" },
    { label: "Failed", value: numeric(data.failedTransactions), color: "bg-rose-500" },
  ];

  return (
    <div className="space-y-7">
      <section className="portal-hero-card relative isolate overflow-hidden rounded-[26px] px-6 py-7 sm:px-8 sm:py-8">
        <div aria-hidden="true" className="pointer-events-none absolute -right-20 -top-32 -z-10 h-[390px] w-[390px] rounded-full border border-[#d4b878]/20" />
        <div aria-hidden="true" className="pointer-events-none absolute -right-2 -top-20 -z-10 h-[270px] w-[270px] rounded-full border border-[#d4b878]/15" />
        <div aria-hidden="true" className="pointer-events-none absolute bottom-[-170px] right-[22%] -z-10 h-[280px] w-[280px] rounded-full bg-[#d4b878]/[0.06] blur-3xl" />
        <div className="relative grid gap-8 lg:grid-cols-[minmax(0,1.2fr)_minmax(300px,0.8fr)] lg:items-end">
          <div>
            <div className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/[0.07] px-3 py-1.5 text-[9px] font-semibold uppercase tracking-[0.18em] portal-hero-eyebrow portal-hero-eyebrow text-[#e5d2a5]">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" /> Executive overview
            </div>
            <h2 className="mt-5 max-w-2xl font-serif text-[32px] leading-[1.12] tracking-tight sm:text-[42px]">
              The bigger picture,<br className="hidden sm:block" /> at a glance.
            </h2>
            <p className="mt-4 max-w-xl text-[13px] leading-6 portal-hero-muted text-slate-300">
              A consolidated view of Aureus Bank&apos;s customer base, account activity, transaction movement and lending position.
            </p>
            <div className="mt-6 flex flex-wrap items-center gap-x-5 gap-y-2 text-[10px] portal-hero-muted text-slate-300">
              <span className="inline-flex items-center gap-2"><Building2 size={13} className="portal-hero-eyebrow text-[#dfc78f]" /> Core banking analytics</span>
              <span>Reporting currency · INR</span>
              <span>{currentMonth}</span>
            </div>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div className="rounded-2xl border border-white/10 bg-white/[0.075] p-4 backdrop-blur-sm sm:p-5">
              <p className="text-[9px] font-semibold uppercase tracking-[0.15em] portal-hero-muted text-slate-300">Active accounts</p>
              <p className="mt-2 text-3xl font-semibold tracking-tight text-white">{loading ? "—" : count(data.activeAccounts)}</p>
              <p className="mt-1 text-[10px] portal-hero-eyebrow text-[#dfc78f]">of {count(data.totalAccounts)} total accounts</p>
            </div>
            <div className="rounded-2xl border border-white/10 bg-white/[0.075] p-4 backdrop-blur-sm sm:p-5">
              <p className="text-[9px] font-semibold uppercase tracking-[0.15em] portal-hero-muted text-slate-300">Monthly volume</p>
              <p className="mt-2 text-[25px] font-semibold tracking-tight text-white">{loading ? "—" : currency(data.monthlyTransactionVolume)}</p>
              <p className="mt-1 text-[10px] portal-hero-eyebrow text-[#dfc78f]">Current calendar month</p>
            </div>
          </div>
        </div>
      </section>

      {error && (
        <div role="alert" className="flex flex-col gap-3 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-200 sm:flex-row sm:items-center sm:justify-between">
          <span className="inline-flex items-center gap-2"><CircleAlert size={16} />{error}</span>
          <button type="button" onClick={onRetry} className="font-semibold underline underline-offset-4">Try again</button>
        </div>
      )}

      <section className="space-y-4">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <SectionHeading eyebrow="Institution snapshot" title="Bank at a glance" detail="Core totals returned by the bank-wide analytics service." />
          {loading && <span className="inline-flex items-center gap-2 text-[11px] text-muted"><span className="h-1.5 w-1.5 animate-pulse rounded-full bg-[#b88d45]" /> Updating metrics</span>}
        </div>
        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <MetricCard label="Customers" value={count(data.totalCustomers)} detail="Registered customer profiles" icon={Users} tone="blue" />
          <MetricCard label="Active employees" value={count(data.totalEmployees)} detail="Employees with active status" icon={Users} tone="gold" />
          <MetricCard label="Bank accounts" value={count(data.totalAccounts)} detail={`${count(data.activeAccounts)} currently active`} icon={Building2} tone="green" />
          <MetricCard label="Transactions" value={count(data.totalTransactions)} detail={`${count(data.completedTransactions)} completed`} icon={Activity} tone="violet" />
        </div>
      </section>

      <section className="grid gap-5 xl:grid-cols-[minmax(0,1.55fr)_minmax(300px,0.75fr)]">
        <Panel title="Transaction performance" description="Monthly transaction value across the latest 12-month reporting window.">
          <div className="mb-3 flex flex-wrap items-center gap-x-5 gap-y-2 text-[10px] text-muted">
            <span className="inline-flex items-center gap-2"><span className="h-2 w-2 rounded-full bg-[#b88d45]" /> Transaction volume</span>
            <span>Latest month · {currency(data.monthlyTransactionVolume)}</span>
          </div>
          <div className="h-[270px] w-full">
            {data.monthlyTransactionAnalytics.length > 0 ? (
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={data.monthlyTransactionAnalytics} margin={{ top: 12, right: 8, left: -18, bottom: 0 }}>
                  <defs>
                    <linearGradient id="aureusOverviewVolume" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stopColor="#b88d45" stopOpacity={0.28} />
                      <stop offset="95%" stopColor="#b88d45" stopOpacity={0.015} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 5" vertical={false} stroke="currentColor" opacity={0.09} />
                  <XAxis dataKey="month" tickFormatter={monthLabel} tick={{ fontSize: 10, fill: "var(--muted)" }} axisLine={false} tickLine={false} />
                  <YAxis tickFormatter={compactCurrency} tick={{ fontSize: 10, fill: "var(--muted)" }} axisLine={false} tickLine={false} width={48} />
                  <Tooltip
                    formatter={(value) => [currency(Number(value)), "Transaction volume"]}
                    labelFormatter={(label) => `Month · ${String(label)}`}
                    contentStyle={{ borderRadius: 12, border: "1px solid var(--border)", background: "var(--surface)", color: "var(--foreground)", fontSize: 11 }}
                  />
                  <Area type="monotone" dataKey="volume" stroke="#b88d45" strokeWidth={2.5} fill="url(#aureusOverviewVolume)" activeDot={{ r: 5, strokeWidth: 0 }} />
                </AreaChart>
              </ResponsiveContainer>
            ) : <EmptyChart title="No monthly activity yet" detail="Monthly transaction analytics will appear when transaction activity is recorded." />}
          </div>
        </Panel>

        <Panel title="Transaction mix" description="Recorded value grouped by transaction type.">
          {hasMix ? (
            <>
              <div className="relative h-[205px]">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie data={transactionMix} dataKey="value" nameKey="name" innerRadius={61} outerRadius={88} paddingAngle={4} stroke="none">
                      {transactionMix.map((item, index) => <Cell key={item.name} fill={chartColors[index]} />)}
                    </Pie>
                    <Tooltip formatter={(value) => currency(Number(value))} contentStyle={{ borderRadius: 12, border: "1px solid var(--border)", background: "var(--surface)", color: "var(--foreground)", fontSize: 11 }} />
                  </PieChart>
                </ResponsiveContainer>
                <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
                  <span className="text-[9px] font-medium uppercase tracking-wider text-muted">Total value</span>
                  <span className="mt-1 text-lg font-semibold tracking-tight text-foreground">{compactCurrency(transactionMix.reduce((sum, item) => sum + item.value, 0))}</span>
                </div>
              </div>
              <div className="mt-2 space-y-3">
                {transactionMix.map((item, index) => (
                  <div key={item.name} className="flex items-center justify-between gap-3 text-xs">
                    <span className="inline-flex items-center gap-2 text-muted"><span className="h-2 w-2 rounded-full" style={{ backgroundColor: chartColors[index] }} />{item.name}</span>
                    <span className="font-semibold text-foreground">{currency(item.value)}</span>
                  </div>
                ))}
              </div>
            </>
          ) : <EmptyChart title="No transaction mix available" detail="Deposit, withdrawal and transfer values will appear after transactions are recorded." />}
        </Panel>
      </section>

      <section className="grid gap-5 xl:grid-cols-2">
        <Panel title="Transaction processing" description="Status distribution of transactions recorded by the bank.">
          <div className="space-y-5">
            {statusItems.map((item) => {
              const percentage = transactionTotal > 0 ? (item.value / transactionTotal) * 100 : 0;
              return (
                <div key={item.label}>
                  <div className="mb-2 flex items-center justify-between gap-3 text-xs">
                    <span className="font-medium text-muted">{item.label}</span>
                    <span className="font-semibold text-foreground">{count(item.value)} <span className="font-normal text-muted">({percentage.toFixed(1)}%)</span></span>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-surface-secondary">
                    <div className={`h-full rounded-full ${item.color}`} style={{ width: `${percentage}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
          <div className="mt-6 grid grid-cols-2 gap-4 border-t border-default pt-4">
            <div><p className="text-[10px] text-muted">Total transaction volume</p><p className="mt-1 text-base font-semibold text-foreground">{currency(data.totalTransactionVolume)}</p></div>
            <div><p className="text-[10px] text-muted">Current month volume</p><p className="mt-1 text-base font-semibold text-foreground">{currency(data.monthlyTransactionVolume)}</p></div>
          </div>
        </Panel>

        <Panel title="Lending position" description="Portfolio-level lending values returned by the analytics service.">
          <div className="grid grid-cols-2 gap-3">
            <div className="rounded-xl bg-surface-secondary p-4">
              <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-white text-[#98753a] dark:bg-[#2a3545]"><Banknote size={17} /></span>
              <p className="mt-4 text-[10px] font-medium text-muted">Total loans</p>
              <p className="mt-1 text-2xl font-semibold tracking-tight text-foreground">{count(data.totalLoans)}</p>
            </div>
            <div className="rounded-xl bg-surface-secondary p-4">
              <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-white text-[#557ba7] dark:bg-[#2a3545]"><Wallet size={17} /></span>
              <p className="mt-4 text-[10px] font-medium text-muted">Disbursed amount</p>
              <p className="mt-1 text-xl font-semibold tracking-tight text-foreground">{currency(data.totalDisbursedLoanAmount)}</p>
            </div>
          </div>
          <div className="mt-4 flex items-center justify-between gap-3 rounded-xl border border-default px-4 py-3">
            <div><p className="text-[10px] text-muted">Outstanding loan principal</p><p className="mt-1 text-lg font-semibold text-foreground">{currency(data.totalOutstandingLoanPrincipal)}</p></div>
            <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-[#edf3fa] text-[#557ba7] dark:bg-[#20364f] dark:text-[#a7c5e7]"><Banknote size={17} /></span>
          </div>
        </Panel>
      </section>

      <section className="space-y-4">
        <SectionHeading eyebrow="Operational visibility" title="Items to keep in view" detail="These indicators provide oversight; operational decisions remain with the designated teams." />
        <div className="grid gap-3 lg:grid-cols-3">
          <button type="button" onClick={() => onNavigate("team")} className="group flex items-center gap-3 rounded-2xl border border-default bg-surface p-4 text-left transition hover:border-[#c5a15a]/70 hover:bg-surface-secondary">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[#f6f0e4] text-[#98753a] dark:bg-[#40351f] dark:text-[#e5c477]"><Users size={18} /></span>
            <span className="min-w-0 flex-1"><span className="block text-xs font-semibold text-foreground">People & access</span><span className="mt-1 block text-[10px] leading-4 text-muted">Manage employee accounts and access status</span></span>
            <ChevronRight size={15} className="text-muted transition group-hover:translate-x-0.5" />
          </button>
          <button type="button" onClick={() => onNavigate("risk")} className="group flex items-center gap-3 rounded-2xl border border-default bg-surface p-4 text-left transition hover:border-[#c5a15a]/70 hover:bg-surface-secondary">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[#f8eeee] text-[#ad6262] dark:bg-[#432b32] dark:text-[#e7a1a1]"><CircleAlert size={18} /></span>
            <span className="min-w-0 flex-1"><span className="block text-xs font-semibold text-foreground">Risk & compliance</span><span className="mt-1 block text-[10px] leading-4 text-muted">Open fraud review and AML monitoring</span></span>
            <ChevronRight size={15} className="text-muted transition group-hover:translate-x-0.5" />
          </button>
          <div className="flex items-center gap-3 rounded-2xl border border-default bg-surface p-4">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[#edf3fa] text-[#557ba7] dark:bg-[#20364f] dark:text-[#a7c5e7]"><Clock3 size={18} /></span>
            <span className="min-w-0 flex-1"><span className="block text-xs font-semibold text-foreground">Pending KYC submissions</span><span className="mt-1 block text-[10px] leading-4 text-muted">Awaiting action from the KYC Reviewer team</span></span>
            <span className="text-xs font-semibold text-foreground">{count(data.pendingKycSubmissions)}</span>
          </div>
        </div>
        <div className="flex items-start gap-2 rounded-xl border border-[#e8d8b5] bg-[#fbf7ed] px-4 py-3 text-[10px] leading-5 text-[#755d32] dark:border-[#5c4b2b] dark:bg-[#292315] dark:text-[#e5d3a6]">
          <CheckCircle2 size={14} className="mt-0.5 shrink-0" />
          <p>Counts and monetary values are sourced from the existing bank-wide analytics endpoint. KYC review and customer-level operational actions remain assigned to their designated roles.</p>
        </div>
      </section>

      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-default pt-4 text-[10px] text-muted">
        <span>Aureus Bank · Administrator workspace</span>
        <span>All access decisions are enforced by the banking backend.</span>
      </div>
    </div>
  );
}
