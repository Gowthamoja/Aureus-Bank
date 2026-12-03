"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent, type ReactNode } from "react";
import {
  Activity,
  AlertCircle,
  ArrowRight,
  ArrowUpRight,
  BadgeCheck,
  Check,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock3,
  Eye,
  EyeOff,
  FileCheck2,
  FileImage,
  FileSearch,
  FileText,
  Fingerprint,
  LayoutDashboard,
  LoaderCircle,
  LockKeyhole,
  Menu,
  RefreshCw,
  Search,
  ShieldCheck,
  ShieldX,
  UserRound,
  X,
} from "lucide-react";
import { ThemeToggle } from "@/components/layout/theme-toggle";
import { SignOutButton } from "@/components/layout/sign-out-button";
import { EmployeeNotificationCenter } from "@/components/employees/shared/employee-notification-center";
import { employeeRequest, formatDate, getErrorMessage, humanize } from "@/lib/employee-api";

type KycStatus = "PENDING" | "UNDER_REVIEW" | "VERIFIED" | "REQUIRES_CORRECTION" | "REJECTED" | string;
type KycSubmission = {
  id: string;
  customerId: string;
  documentType: string;
  documentNumber: string;
  status: KycStatus;
  submittedAt: string;
  updatedAt: string;
};
type Decision = "VERIFIED" | "REQUIRES_CORRECTION" | "REJECTED";
type Section = "overview" | "queue";
type QueueFilter = "ALL" | "PENDING" | "UNDER_REVIEW" | "REQUIRES_CORRECTION" | "VERIFIED" | "REJECTED";

const PAGE_SIZE = 7;
const filters: Array<{ value: QueueFilter; label: string }> = [
  { value: "PENDING", label: "Pending" },
  { value: "UNDER_REVIEW", label: "In review" },
  { value: "REQUIRES_CORRECTION", label: "Correction" },
  { value: "VERIFIED", label: "Verified" },
  { value: "REJECTED", label: "Rejected" },
  { value: "ALL", label: "All submissions" },
];

function shortId(value: string) {
  return value.length > 15 ? `${value.slice(0, 8)}…${value.slice(-5)}` : value;
}

function dateValue(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? 0 : date.getTime();
}

function StatusBadge({ status }: { status: string }) {
  const styles: Record<string, string> = {
    PENDING: "border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-900/70 dark:bg-amber-950/40 dark:text-amber-300",
    UNDER_REVIEW: "border-sky-200 bg-sky-50 text-sky-800 dark:border-sky-900/70 dark:bg-sky-950/40 dark:text-sky-300",
    VERIFIED: "border-emerald-200 bg-emerald-50 text-emerald-800 dark:border-emerald-900/70 dark:bg-emerald-950/40 dark:text-emerald-300",
    REQUIRES_CORRECTION: "border-orange-200 bg-orange-50 text-orange-800 dark:border-orange-900/70 dark:bg-orange-950/40 dark:text-orange-300",
    REJECTED: "border-rose-200 bg-rose-50 text-rose-800 dark:border-rose-900/70 dark:bg-rose-950/40 dark:text-rose-300",
  };
  const normalized = status.toUpperCase();
  return (
    <span className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-1 text-[10px] font-bold tracking-wide ${styles[normalized] ?? "border-default bg-surface-secondary text-muted"}`}>
      <span className={`h-1.5 w-1.5 rounded-full ${normalized === "VERIFIED" ? "bg-emerald-500" : normalized === "REJECTED" ? "bg-rose-500" : normalized === "PENDING" ? "bg-amber-500" : normalized === "UNDER_REVIEW" ? "bg-sky-500" : "bg-orange-500"}`} />
      {humanize(status)}
    </span>
  );
}

function Brand() {
  return (
    <div className="flex items-center gap-3 px-2">
      <div className="grid h-11 w-11 shrink-0 place-items-center rounded-xl border border-default bg-surface-secondary font-serif text-[27px] italic text-accent">A</div>
      <div>
        <p className="font-serif text-[19px] tracking-[0.13em] text-foreground">AUREUS<span className="portal-hero-eyebrow text-[#d4b878]">.</span></p>
        <p className="mt-0.5 text-[9px] font-semibold tracking-[0.22em] text-accent">IDENTITY OPERATIONS</p>
      </div>
    </div>
  );
}

function NavButton({ active, icon: Icon, title, detail, onClick }: {
  active: boolean;
  icon: typeof LayoutDashboard;
  title: string;
  detail: string;
  onClick: () => void;
}) {
  return (
    <button type="button" onClick={onClick} aria-current={active ? "page" : undefined}
      className={`portal-sidebar-nav-item group flex min-h-[54px] w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left ${active ? "shadow-sm" : ""}`}>
      <span className="portal-sidebar-nav-icon grid h-9 w-9 shrink-0 place-items-center rounded-lg"><Icon size={18} /></span>
      <span className="min-w-0 flex-1"><span className="block text-xs font-semibold">{title}</span><span className="portal-sidebar-nav-detail mt-0.5 block text-[10px]">{detail}</span></span>
      {active && <ChevronRight size={15} />}
    </button>
  );
}

function MetricCard({ label, value, caption, icon: Icon, tone }: {
  label: string;
  value: number;
  caption: string;
  icon: typeof FileCheck2;
  tone: "gold" | "blue" | "green" | "rose";
}) {
  const iconTone = {
    gold: "bg-[#f5eddc] text-[#98753a] dark:bg-[#49391e] dark:portal-hero-eyebrow text-[#e8d2a1]",
    blue: "bg-sky-50 text-sky-700 dark:bg-sky-950/50 dark:text-sky-300",
    green: "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300",
    rose: "bg-rose-50 text-rose-700 dark:bg-rose-950/50 dark:text-rose-300",
  };
  return (
    <div className="rounded-2xl border border-default bg-surface p-5 shadow-[0_5px_20px_rgba(18,35,57,0.025)]">
      <div className="flex items-start justify-between gap-3"><div><p className="text-[11px] font-medium text-muted">{label}</p><p className="mt-2 text-[28px] font-semibold tracking-tight tabular-nums">{value.toLocaleString("en-IN")}</p></div><span className={`grid h-10 w-10 place-items-center rounded-xl ${iconTone[tone]}`}><Icon size={18} /></span></div>
      <p className="mt-2 text-[10px] leading-4 text-muted">{caption}</p>
    </div>
  );
}

function Panel({ title, subtitle, action, children, className = "" }: {
  title: string;
  subtitle?: string;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
}) {
  return (
    <section className={`rounded-2xl border border-default bg-surface p-5 shadow-[0_5px_24px_rgba(18,35,57,0.035)] sm:p-6 ${className}`}>
      <div className="mb-5 flex flex-wrap items-start justify-between gap-3"><div><h2 className="text-[15px] font-semibold tracking-tight">{title}</h2>{subtitle && <p className="mt-1 text-xs leading-5 text-muted">{subtitle}</p>}</div>{action}</div>
      {children}
    </section>
  );
}

function EmptyQueue({ title, description }: { title: string; description: string }) {
  return <div className="rounded-2xl border border-dashed border-default px-5 py-12 text-center"><span className="mx-auto grid h-12 w-12 place-items-center rounded-2xl bg-surface-secondary text-muted"><FileSearch size={21} /></span><p className="mt-4 text-sm font-semibold">{title}</p><p className="mx-auto mt-1.5 max-w-sm text-xs leading-5 text-muted">{description}</p></div>;
}

function SubmissionRow({ item, selected, onSelect }: { item: KycSubmission; selected: boolean; onSelect: () => void }) {
  return (
    <button type="button" onClick={onSelect} className={`w-full rounded-xl border p-4 text-left transition ${selected ? "border-[#b68e49] bg-[#fbf7ee] shadow-sm dark:bg-[#332b1e]/50" : "border-default bg-surface hover:border-[#b68e49]/70 hover:bg-surface-secondary/60"}`}>
      <div className="flex flex-wrap items-start justify-between gap-2"><div className="flex min-w-0 items-center gap-3"><span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-surface-secondary text-muted"><FileText size={17} /></span><div className="min-w-0"><p className="truncate text-xs font-semibold">{humanize(item.documentType)}</p><p className="mt-1 font-mono text-[10px] text-muted">{shortId(item.id)}</p></div></div><StatusBadge status={item.status} /></div>
      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-default/70 pt-3 text-[10px] text-muted"><span className="inline-flex items-center gap-1.5"><UserRound size={12} /> Ref. {shortId(item.customerId)}</span><span className="inline-flex items-center gap-1.5"><Clock3 size={12} /> {formatDate(item.submittedAt)}</span></div>
    </button>
  );
}

export function KycReviewerDashboard({ firstName, lastName }: { firstName: string; lastName: string }) {
  const [section, setSection] = useState<Section>("overview");
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [items, setItems] = useState<KycSubmission[]>([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [filter, setFilter] = useState<QueueFilter>("PENDING");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [decision, setDecision] = useState<Decision>("VERIFIED");
  const [comments, setComments] = useState("");
  const [revealed, setRevealed] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [documentOpen, setDocumentOpen] = useState(false);

  const loadSubmissions = useCallback(async (quiet = false) => {
    if (quiet) setRefreshing(true);
    else setLoading(true);
    setRevealed(false);
    setError("");
    try {
      const data = await employeeRequest<KycSubmission[]>("kyc/submissions");
      const sorted = [...(Array.isArray(data) ? data : [])].sort((a, b) => dateValue(b.submittedAt) - dateValue(a.submittedAt));
      setItems(sorted);
      setSelectedId((current) => current && sorted.some((item) => item.id === current) ? current : null);
    } catch (cause) {
      setError(getErrorMessage(cause));
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    employeeRequest<KycSubmission[]>("kyc/submissions")
      .then((data) => {
        if (!active) return;
        const sorted = [...(Array.isArray(data) ? data : [])].sort((a, b) => dateValue(b.submittedAt) - dateValue(a.submittedAt));
        setItems(sorted);
      })
      .catch((cause: unknown) => {
        if (active) setError(getErrorMessage(cause));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, []);

  const counts = useMemo(() => ({
    total: items.length,
    pending: items.filter((item) => item.status === "PENDING").length,
    inReview: items.filter((item) => item.status === "UNDER_REVIEW").length,
    verified: items.filter((item) => item.status === "VERIFIED").length,
    attention: items.filter((item) => item.status === "REQUIRES_CORRECTION" || item.status === "REJECTED").length,
  }), [items]);

  const filteredItems = useMemo(() => {
    const term = search.trim().toLowerCase();
    return items.filter((item) => {
      const matchesStatus = filter === "ALL" || item.status === filter;
      const matchesSearch = !term || [item.id, item.customerId, item.documentType, item.documentNumber.slice(-4)]
        .some((value) => value.toLowerCase().includes(term));
      return matchesStatus && matchesSearch;
    });
  }, [filter, items, search]);

  const totalPages = Math.max(1, Math.ceil(filteredItems.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages - 1);
  const pageItems = filteredItems.slice(safePage * PAGE_SIZE, (safePage + 1) * PAGE_SIZE);
  // Never silently select the first visible row when the previous selection is
  // filtered out or paged away. Review actions must always target an explicit choice.
  const selected = selectedId
    ? pageItems.find((item) => item.id === selectedId) ?? null
    : null;

  function selectSubmission(item: KycSubmission) {
    setSelectedId(item.id);
    setDecision("VERIFIED");
    setComments("");
    setRevealed(false);
    setNotice("");
  }

  function changeFilter(value: QueueFilter) {
    setFilter(value);
    setPage(0);
    setSelectedId(null);
    setRevealed(false);
    setNotice("");
  }

  async function submitReview() {
    if (!selected) return;
    setSubmitting(true);
    setError("");
    setNotice("");
    try {
      const updated = await employeeRequest<KycSubmission>(`kyc/submissions/${selected.id}/review`, {
        method: "POST",
        body: JSON.stringify({ decision, comments: comments.trim() || null }),
      });
      setItems((current) => current.map((item) => item.id === updated.id ? updated : item));
      setSelectedId(updated.id);
      setRevealed(false);
      setFilter("ALL");
      setPage(0);
      setNotice(`Review recorded. The submission is now marked ${humanize(updated.status)}.`);
      setComments("");
      setDecision("VERIFIED");
      setConfirmOpen(false);
    } catch (cause) {
      setError(getErrorMessage(cause));
      setConfirmOpen(false);
    } finally {
      setSubmitting(false);
    }
  }

  function handleReviewSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected) return;
    if (decision !== "VERIFIED" && !comments.trim()) {
      setError("Add a clear explanation when requesting a correction or rejecting a submission.");
      return;
    }
    setError("");
    setConfirmOpen(true);
  }

  const navigation = (
    <>
      <Brand />
      <div className="portal-sidebar-card mx-2 mt-9 rounded-xl px-3 py-3"><p className="text-[9px] font-semibold tracking-[0.2em] text-accent">WORKSPACE</p><p className="mt-1 text-sm font-semibold text-foreground">KYC Reviewer</p><p className="mt-0.5 text-[10px] text-muted">Identity verification desk</p></div>
      <nav className="mt-7 space-y-1.5" aria-label="KYC Reviewer navigation">
        <p className="mb-3 px-3 text-[9px] font-bold tracking-[0.2em] text-muted">VERIFICATION</p>
        <NavButton active={section === "overview"} icon={LayoutDashboard} title="Overview" detail="Workload and priorities" onClick={() => { setSection("overview"); setMobileNavOpen(false); }} />
        <NavButton active={section === "queue"} icon={FileCheck2} title="Review queue" detail="Customer submissions" onClick={() => { setSection("queue"); setMobileNavOpen(false); }} />
      </nav>
      <div className="portal-sidebar-card mt-auto hidden rounded-xl p-3 lg:block"><div className="flex items-center gap-2"><span className="grid h-8 w-8 place-items-center rounded-lg bg-accent-soft text-accent"><LockKeyhole size={15} /></span><div><p className="text-[11px] font-semibold text-foreground">Protected workspace</p><p className="mt-0.5 text-[10px] text-muted">Role-based access enabled</p></div></div><p className="mt-3 text-[10px] leading-5 text-muted">Identity records are confidential. Access only the information required to complete each review.</p></div>
    </>
  );

  return (
    <main className="min-h-screen bg-background text-foreground">
      <div className="min-h-screen lg:grid lg:grid-cols-[258px_minmax(0,1fr)]">
        <aside className="portal-sidebar portal-sidebar-scroll relative z-20 hidden min-h-0 flex-col overflow-y-auto px-4 py-7 lg:sticky lg:top-0 lg:flex lg:h-screen lg:px-5">{navigation}</aside>
        {mobileNavOpen && <button type="button" aria-label="Close navigation overlay" className="fixed inset-0 z-40 bg-black/50 lg:hidden" onClick={() => setMobileNavOpen(false)} />}
        <aside className={`portal-sidebar portal-sidebar-scroll fixed inset-y-0 left-0 z-50 flex w-[286px] flex-col overflow-y-auto px-5 py-7 transition-transform lg:hidden ${mobileNavOpen ? "translate-x-0" : "-translate-x-full"}`}>
          <button type="button" aria-label="Close navigation" onClick={() => setMobileNavOpen(false)} className="absolute right-4 top-4 rounded-lg p-2 text-muted hover:bg-surface-secondary"><X size={18} /></button>{navigation}
        </aside>
        <div className="min-w-0">
          <header className="sticky top-0 z-30 flex h-[72px] items-center justify-between border-b border-default bg-surface/90 px-5 backdrop-blur-xl sm:px-8">
            <div className="flex min-w-0 items-center gap-3"><button type="button" aria-label="Open navigation" onClick={() => setMobileNavOpen(true)} className="rounded-lg border border-default p-2 lg:hidden"><Menu size={18} /></button><div className="hidden h-9 w-9 place-items-center rounded-xl bg-accent-soft text-accent sm:grid"><Fingerprint size={18} /></div><div className="min-w-0"><p className="text-[9px] font-bold tracking-[0.2em] text-accent">CUSTOMER VERIFICATION</p><p className="mt-1 truncate text-xs font-semibold">{section === "overview" ? "Verification overview" : "KYC review queue"}</p></div></div>
            <div className="flex items-center gap-3"><EmployeeNotificationCenter /><button type="button" onClick={() => void loadSubmissions(true)} disabled={refreshing} className="inline-flex h-9 items-center gap-2 rounded-xl border border-default px-3 text-[11px] font-semibold text-muted transition hover:border-[#b68e49] hover:text-foreground disabled:opacity-50"><RefreshCw size={13} className={refreshing ? "animate-spin" : ""} /><span className="hidden sm:inline">Refresh</span></button><ThemeToggle /><SignOutButton compact className="inline-flex min-h-9 items-center justify-center gap-2 rounded-xl border border-default px-3 text-xs font-semibold text-muted transition hover:bg-surface-secondary hover:text-foreground" /><div className="hidden items-center gap-2.5 border-l border-default pl-4 sm:flex"><span className="grid h-9 w-9 place-items-center rounded-full bg-[#efe7d7] text-xs font-bold text-[#6d552d]">{`${firstName.charAt(0)}${lastName.charAt(0)}`.toUpperCase() || "K"}</span><div><p className="text-xs font-semibold">{firstName} {lastName}</p><p className="mt-0.5 text-[9px] text-muted">KYC Reviewer</p></div></div></div>
          </header>
          <div className="mx-auto w-full max-w-[1540px] px-5 py-7 sm:px-8 sm:py-9">
            {error && <div role="alert" className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-800 dark:border-rose-900/60 dark:bg-rose-950/30 dark:text-rose-200"><span className="flex items-center gap-2"><AlertCircle size={15} />{error}</span><button type="button" onClick={() => setError("")} className="rounded-lg p-1 hover:bg-rose-100 dark:hover:bg-rose-900/40" aria-label="Dismiss error"><X size={14} /></button></div>}
            {notice && <div role="status" className="mb-5 flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs leading-5 text-emerald-800 dark:border-emerald-900/60 dark:bg-emerald-950/30 dark:text-emerald-200"><CheckCircle2 size={15} className="mt-0.5 shrink-0" />{notice}<button type="button" onClick={() => setNotice("")} className="ml-auto rounded p-1" aria-label="Dismiss notice"><X size={13} /></button></div>}

            {section === "overview" ? (
              <div className="space-y-7">
                <section className="portal-hero-card relative overflow-hidden rounded-[26px] p-6 sm:p-9">
                  <div className="pointer-events-none absolute -right-16 -top-24 h-80 w-80 rounded-full border border-white/[0.08]" /><div className="pointer-events-none absolute -right-2 -top-10 h-56 w-56 rounded-full border border-white/[0.07]" /><div className="pointer-events-none absolute bottom-0 right-0 h-40 w-40 bg-[radial-gradient(circle,rgba(212,184,120,0.16),transparent_70%)]" />
                  <div className="relative grid gap-8 lg:grid-cols-[minmax(0,1fr)_270px] lg:items-end"><div><p className="text-[9px] font-bold tracking-[0.25em] portal-hero-eyebrow text-[#d9c18e]">AUREUS · TRUST BEGINS WITH VERIFICATION</p><h1 className="mt-4 max-w-2xl font-serif text-[32px] font-normal leading-tight tracking-tight sm:text-[42px]">Good morning, {firstName}.</h1><p className="mt-3 max-w-xl text-sm leading-6 text-slate-200/75">A clear, careful review protects customers and strengthens the integrity of every account opened at Aureus.</p><div className="mt-7 flex flex-wrap gap-3"><button type="button" onClick={() => { setSection("queue"); changeFilter("PENDING"); }} className="inline-flex items-center gap-2 rounded-xl bg-[#d4b878] px-4 py-3 text-xs font-bold text-[#142b4a] transition hover:bg-[#e8d2a1]">Review pending submissions <ArrowUpRight size={15} /></button><span className="inline-flex items-center gap-2 rounded-xl border border-white/15 bg-white/[0.06] px-4 py-3 text-[11px] text-slate-200"><ShieldCheck size={14} className="portal-hero-eyebrow text-[#d9c18e]" /> Secure reviewer session</span></div></div>
                    <div className="relative rounded-2xl border border-white/10 bg-white/[0.07] p-5 backdrop-blur-sm"><div className="flex items-center justify-between"><span className="text-[9px] font-bold tracking-[0.18em] portal-hero-eyebrow text-[#d9c18e]">YOUR WORK QUEUE</span><Activity size={16} className="portal-hero-eyebrow text-[#d9c18e]" /></div><p className="mt-4 text-4xl font-semibold tabular-nums">{loading ? "—" : counts.pending.toLocaleString("en-IN")}</p><p className="mt-1 text-xs text-slate-200/70">Submissions awaiting review</p><div className="mt-5 h-px bg-white/10" /><div className="mt-4 flex items-center justify-between text-[10px]"><span className="portal-hero-muted text-slate-300/70">Total records available</span><span className="font-semibold text-white">{loading ? "—" : counts.total.toLocaleString("en-IN")}</span></div></div>
                  </div>
                </section>

                <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
                  <MetricCard label="Awaiting review" value={counts.pending} caption="New submissions requiring a decision" icon={Clock3} tone="gold" />
                  <MetricCard label="In review" value={counts.inReview} caption="Records currently marked under review" icon={FileSearch} tone="blue" />
                  <MetricCard label="Verified" value={counts.verified} caption="Submissions successfully verified" icon={BadgeCheck} tone="green" />
                  <MetricCard label="Needs attention" value={counts.attention} caption="Correction requests and rejected records" icon={ShieldX} tone="rose" />
                </div>

                <div className="grid gap-5 xl:grid-cols-[minmax(0,1.25fr)_minmax(300px,.75fr)]">
                  <Panel title="Priority submissions" subtitle="The most recently submitted records in your pending queue." action={<button type="button" onClick={() => { setSection("queue"); changeFilter("PENDING"); }} className="inline-flex items-center gap-1.5 text-[11px] font-bold text-accent hover:underline">Open queue <ArrowRight size={13} /></button>}>
                    {loading ? <div className="flex min-h-44 items-center justify-center gap-2 text-xs text-muted"><LoaderCircle size={16} className="animate-spin" />Loading submissions…</div> : error && items.length === 0 ? <EmptyQueue title="Queue unavailable" description="The KYC submissions could not be loaded. Refresh the workspace to try again." /> : items.filter((item) => item.status === "PENDING").slice(0, 4).length === 0 ? <EmptyQueue title="No pending submissions" description="There are no new KYC records waiting for a decision right now." /> : <div className="space-y-2">{items.filter((item) => item.status === "PENDING").slice(0, 4).map((item) => <SubmissionRow key={item.id} item={item} selected={selectedId === item.id} onSelect={() => { selectSubmission(item); setSection("queue"); changeFilter("PENDING"); }} />)}</div>}
                  </Panel>
                  <Panel title="Review principles" subtitle="A consistent approach to every identity decision.">
                    <div className="space-y-4"><div className="flex gap-3"><span className="grid h-9 w-9 shrink-0 place-items-center rounded-xl bg-[#f5eddc] text-[#98753a] dark:bg-[#49391e] dark:portal-hero-eyebrow text-[#e8d2a1]"><FileImage size={17} /></span><div><p className="text-xs font-semibold">Inspect the source document</p><p className="mt-1 text-[11px] leading-5 text-muted">Check legibility and compare the visible document details with the submitted information.</p></div></div><div className="flex gap-3"><span className="grid h-9 w-9 shrink-0 place-items-center rounded-xl bg-sky-50 text-sky-700 dark:bg-sky-950/50 dark:text-sky-300"><Fingerprint size={17} /></span><div><p className="text-xs font-semibold">Make a defensible decision</p><p className="mt-1 text-[11px] leading-5 text-muted">Verify only when the evidence supports it. Use correction or rejection when it does not.</p></div></div><div className="flex gap-3"><span className="grid h-9 w-9 shrink-0 place-items-center rounded-xl bg-emerald-50 text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300"><FileCheck2 size={17} /></span><div><p className="text-xs font-semibold">Explain non-approval outcomes</p><p className="mt-1 text-[11px] leading-5 text-muted">Provide specific, actionable comments whenever requesting a correction or rejecting a record.</p></div></div></div>
                    <div className="mt-5 rounded-xl border border-default bg-surface-secondary/70 p-3"><div className="flex items-center gap-2 text-[10px] font-bold"><LockKeyhole size={13} className="text-accent" /> CONFIDENTIAL INFORMATION</div><p className="mt-1.5 text-[10px] leading-5 text-muted">Customer identity information must be handled only for legitimate verification purposes.</p></div>
                  </Panel>
                </div>
              </div>
            ) : (
              <div className="space-y-6">
                <div className="flex flex-wrap items-end justify-between gap-4"><div><p className="text-[9px] font-bold tracking-[0.22em] text-accent">IDENTITY OPERATIONS</p><h1 className="mt-2 font-serif text-3xl font-normal tracking-tight sm:text-[36px]">KYC review queue</h1><p className="mt-2 max-w-2xl text-xs leading-5 text-muted">Inspect submitted identity records, review supporting documents and record an auditable outcome.</p></div><div className="flex items-center gap-2 rounded-xl border border-default bg-surface px-3 py-2 text-[10px] text-muted"><ShieldCheck size={14} className="text-emerald-600" /> Reviewer-only actions</div></div>
                <div className="grid gap-3 grid-cols-2 xl:grid-cols-4"><div className="rounded-xl border border-default bg-surface px-4 py-3"><p className="text-[10px] text-muted">Pending</p><p className="mt-1 text-xl font-semibold tabular-nums">{counts.pending}</p></div><div className="rounded-xl border border-default bg-surface px-4 py-3"><p className="text-[10px] text-muted">Verified</p><p className="mt-1 text-xl font-semibold tabular-nums">{counts.verified}</p></div><div className="rounded-xl border border-default bg-surface px-4 py-3"><p className="text-[10px] text-muted">Correction required</p><p className="mt-1 text-xl font-semibold tabular-nums">{items.filter((item) => item.status === "REQUIRES_CORRECTION").length}</p></div><div className="rounded-xl border border-default bg-surface px-4 py-3"><p className="text-[10px] text-muted">Rejected</p><p className="mt-1 text-xl font-semibold tabular-nums">{items.filter((item) => item.status === "REJECTED").length}</p></div></div>
                <div className="grid items-start gap-5 2xl:grid-cols-[minmax(390px,.88fr)_minmax(0,1.12fr)]">
                  <Panel title="Submissions" subtitle={`${filteredItems.length.toLocaleString("en-IN")} matching records`} action={<span className="rounded-lg bg-surface-secondary px-2.5 py-1.5 text-[10px] font-semibold text-muted">Newest first</span>}>
                    <div className="relative"><Search size={15} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" /><input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0); setSelectedId(null); setRevealed(false); }} placeholder="Search submission ID, customer ID, document type or last 4 digits" aria-label="Search KYC submissions" className="h-11 w-full rounded-xl border border-default bg-background pl-9 pr-3 text-xs outline-none transition placeholder:text-muted/70 focus:border-[#b68e49] focus:ring-2 focus:ring-[#b68e49]/10" /></div>
                    <div className="mt-4 flex flex-wrap gap-1.5">{filters.map((option) => <button type="button" key={option.value} onClick={() => changeFilter(option.value)} className={`rounded-lg border px-2.5 py-2 text-[10px] font-semibold transition ${filter === option.value ? "border-[#142b4a] bg-[#142b4a] text-white dark:border-[#d4b878] dark:bg-[#d4b878] dark:text-[#142b4a]" : "border-default bg-surface text-muted hover:border-[#b68e49] hover:text-foreground"}`}>{option.label}{option.value === "PENDING" ? ` · ${counts.pending}` : ""}</button>)}</div>
                    <div className="mt-4 space-y-2">{loading ? <div className="flex min-h-48 items-center justify-center gap-2 text-xs text-muted"><LoaderCircle size={16} className="animate-spin" />Loading KYC records…</div> : pageItems.length === 0 ? <EmptyQueue title="No matching submissions" description="Try another status filter or search using a submission or customer reference." /> : pageItems.map((item) => <SubmissionRow key={item.id} item={item} selected={selected?.id === item.id} onSelect={() => selectSubmission(item)} />)}</div>
                    {!loading && filteredItems.length > 0 && <div className="mt-4 flex items-center justify-between border-t border-default pt-4"><p className="text-[10px] text-muted">Showing {safePage * PAGE_SIZE + 1}–{Math.min((safePage + 1) * PAGE_SIZE, filteredItems.length)} of {filteredItems.length}</p><div className="flex items-center gap-1.5"><button type="button" aria-label="Previous page" disabled={safePage === 0} onClick={() => { setPage((current) => Math.max(0, current - 1)); setSelectedId(null); setRevealed(false); }} className="grid h-8 w-8 place-items-center rounded-lg border border-default text-muted hover:bg-surface-secondary disabled:cursor-not-allowed disabled:opacity-35"><ChevronLeft size={15} /></button><span className="min-w-12 text-center text-[10px] font-semibold tabular-nums">{safePage + 1} / {totalPages}</span><button type="button" aria-label="Next page" disabled={safePage >= totalPages - 1} onClick={() => { setPage((current) => Math.min(totalPages - 1, current + 1)); setSelectedId(null); setRevealed(false); }} className="grid h-8 w-8 place-items-center rounded-lg border border-default text-muted hover:bg-surface-secondary disabled:cursor-not-allowed disabled:opacity-35"><ChevronRight size={15} /></button></div></div>}
                  </Panel>

                  <div className="space-y-5">
                    <Panel title="Submission dossier" subtitle={selected ? "Review the identity information and supporting document." : "Select a submission to open its dossier."} action={selected ? <StatusBadge status={selected.status} /> : undefined}>
                      {!selected ? <EmptyQueue title="No submission selected" description="Choose a record from the queue to inspect its information and available review actions." /> : <>
                        <div className="rounded-xl border border-default bg-surface-secondary/60 p-4"><div className="flex flex-wrap items-start justify-between gap-3"><div className="flex min-w-0 items-center gap-3"><span className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-[#f5eddc] text-[#98753a] dark:bg-[#49391e] dark:portal-hero-eyebrow text-[#e8d2a1]"><Fingerprint size={20} /></span><div className="min-w-0"><p className="text-sm font-semibold">{humanize(selected.documentType)}</p><p className="mt-1 font-mono text-[10px] text-muted">Submission {shortId(selected.id)}</p></div></div><div className="rounded-lg border border-default bg-surface px-3 py-2 text-right"><p className="text-[9px] uppercase tracking-wide text-muted">Submitted</p><p className="mt-1 text-[10px] font-semibold">{formatDate(selected.submittedAt)}</p></div></div>
                          <div className="mt-4 grid gap-3 border-t border-default pt-4 sm:grid-cols-2"><div><p className="text-[9px] font-bold tracking-[0.12em] text-muted">CUSTOMER REFERENCE</p><p className="mt-1.5 break-all font-mono text-[11px] font-semibold">{selected.customerId}</p><p className="mt-1 text-[9px] text-muted">Customer profile details are not included in the current KYC response.</p></div><div><p className="text-[9px] font-bold tracking-[0.12em] text-muted">DOCUMENT NUMBER</p><div className="mt-1.5 flex items-center gap-2"><p className="font-mono text-[11px] font-semibold">{revealed ? selected.documentNumber : `${"•".repeat(Math.max(4, selected.documentNumber.length - 4))}${selected.documentNumber.slice(-4)}`}</p><button type="button" onClick={() => setRevealed((current) => !current)} aria-label={revealed ? "Mask document number" : "Reveal document number"} className="rounded-md p-1 text-muted hover:bg-surface hover:text-foreground">{revealed ? <EyeOff size={14} /> : <Eye size={14} />}</button></div><p className="mt-1 text-[9px] text-muted">Hidden until explicitly revealed.</p></div></div>
                          <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-default pt-3 text-[10px] text-muted"><span>Last updated · {formatDate(selected.updatedAt)}</span><button type="button" onClick={() => setDocumentOpen(true)} className="inline-flex items-center gap-2 rounded-lg bg-[#142b4a] px-3 py-2.5 text-[10px] font-bold text-white transition hover:bg-[#24476b]"><FileSearch size={14} /> View submitted document</button></div>
                        </div>
                        {(["PENDING", "UNDER_REVIEW"].includes(selected.status)) ? <form onSubmit={handleReviewSubmit} className="mt-5 space-y-4"><div><div className="mb-2 flex items-center justify-between"><label className="text-xs font-semibold">Review outcome</label><span className="text-[9px] text-muted">Choose one decision</span></div><div className="grid gap-2 sm:grid-cols-3"><button type="button" onClick={() => setDecision("VERIFIED")} className={`rounded-xl border p-3 text-left transition ${decision === "VERIFIED" ? "border-emerald-500 bg-emerald-50/80 dark:bg-emerald-950/30" : "border-default hover:border-emerald-400"}`}><CheckCircle2 size={17} className={decision === "VERIFIED" ? "text-emerald-600" : "text-muted"} /><p className="mt-2 text-[10px] font-bold">Verify</p><p className="mt-1 text-[9px] leading-4 text-muted">Evidence is satisfactory</p></button><button type="button" onClick={() => setDecision("REQUIRES_CORRECTION")} className={`rounded-xl border p-3 text-left transition ${decision === "REQUIRES_CORRECTION" ? "border-amber-500 bg-amber-50/80 dark:bg-amber-950/30" : "border-default hover:border-amber-400"}`}><AlertCircle size={17} className={decision === "REQUIRES_CORRECTION" ? "text-amber-600" : "text-muted"} /><p className="mt-2 text-[10px] font-bold">Correction</p><p className="mt-1 text-[9px] leading-4 text-muted">Customer must update details</p></button><button type="button" onClick={() => setDecision("REJECTED")} className={`rounded-xl border p-3 text-left transition ${decision === "REJECTED" ? "border-rose-500 bg-rose-50/80 dark:bg-rose-950/30" : "border-default hover:border-rose-400"}`}><ShieldX size={17} className={decision === "REJECTED" ? "text-rose-600" : "text-muted"} /><p className="mt-2 text-[10px] font-bold">Reject</p><p className="mt-1 text-[9px] leading-4 text-muted">Submission cannot be accepted</p></button></div></div>
                          <div><div className="mb-1.5 flex items-center justify-between"><label htmlFor="review-comments" className="text-xs font-semibold">Reviewer comments {decision !== "VERIFIED" && <span className="text-rose-600">· Required</span>}</label><span className="text-[9px] tabular-nums text-muted">{comments.length}/500</span></div><textarea id="review-comments" value={comments} onChange={(event) => setComments(event.target.value.slice(0, 500))} rows={4} maxLength={500} placeholder={decision === "VERIFIED" ? "Optional notes for the review record…" : decision === "REQUIRES_CORRECTION" ? "Explain exactly what the customer needs to correct…" : "Provide the reason this submission cannot be accepted…"} className="w-full resize-y rounded-xl border border-default bg-background px-3 py-3 text-xs leading-5 outline-none transition placeholder:text-muted/70 focus:border-[#b68e49] focus:ring-2 focus:ring-[#b68e49]/10" /><p className="mt-1.5 text-[9px] leading-4 text-muted">Comments are saved with the review record and included in its audit entry.</p></div>
                          <button type="submit" disabled={submitting || (decision !== "VERIFIED" && !comments.trim())} className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 py-3 text-xs font-bold text-white shadow-sm transition hover:bg-[#24476b] disabled:cursor-not-allowed disabled:opacity-45">Continue to confirmation <ArrowRight size={14} /></button>
                        </form> : <div className="mt-5 rounded-xl border border-default bg-surface-secondary/60 p-4"><div className="flex items-start gap-3"><span className="grid h-9 w-9 shrink-0 place-items-center rounded-xl bg-surface text-muted"><LockKeyhole size={16} /></span><div><p className="text-xs font-semibold">This submission is no longer reviewable</p><p className="mt-1 text-[11px] leading-5 text-muted">The backend accepts review decisions only for records in PENDING or UNDER_REVIEW status. This record is currently {humanize(selected.status)}.</p></div></div></div>}
                      </>}
                    </Panel>
                    <div className="flex items-start gap-3 rounded-xl border border-[#d8c59d]/50 bg-[#fbf7ee] p-4 text-[#6f5a32] dark:border-[#6c5934]/60 dark:bg-[#30291d] dark:text-[#e3d0a5]"><LockKeyhole size={15} className="mt-0.5 shrink-0" /><p className="text-[10px] leading-5">Identity document access is sensitive. Open a document only when required for the selected review, and do not retain or share customer identity information outside the authorized workflow.</p></div>
                  </div>
                </div>
              </div>
            )}
            <footer className="mt-10 flex flex-wrap items-center justify-between gap-2 border-t border-default pt-5 text-[10px] text-muted"><span>© {new Date().getFullYear()} Aureus Bank · Internal identity operations</span><span className="inline-flex items-center gap-1.5"><ShieldCheck size={12} /> Protected by role-based access</span></footer>
          </div>
        </div>
      </div>

      {confirmOpen && selected && <div className="fixed inset-0 z-[70] flex items-center justify-center bg-[#07111f]/65 p-4 backdrop-blur-sm" role="dialog" aria-modal="true" aria-labelledby="review-confirm-title"><div className="w-full max-w-md rounded-2xl border border-default bg-surface p-6 shadow-2xl"><div className="flex items-start justify-between gap-3"><div><p className="text-[9px] font-bold tracking-[0.2em] text-accent">FINAL REVIEW CHECK</p><h2 id="review-confirm-title" className="mt-2 text-lg font-semibold">Confirm your decision</h2></div><button type="button" onClick={() => setConfirmOpen(false)} disabled={submitting} aria-label="Close confirmation" className="rounded-lg p-2 text-muted hover:bg-surface-secondary"><X size={17} /></button></div><p className="mt-3 text-xs leading-5 text-muted">You are about to mark submission <span className="font-mono font-semibold text-foreground">{shortId(selected.id)}</span> as <span className="font-semibold text-foreground">{humanize(decision)}</span>. This action will be recorded and the customer will be notified.</p><div className="mt-4 rounded-xl bg-surface-secondary p-3"><p className="text-[9px] font-bold tracking-wide text-muted">REVIEW COMMENTS</p><p className="mt-1.5 whitespace-pre-wrap text-xs leading-5">{comments.trim() || "No additional comments provided."}</p></div><div className="mt-5 flex gap-2"><button type="button" onClick={() => setConfirmOpen(false)} disabled={submitting} className="min-h-10 flex-1 rounded-xl border border-default px-3 text-xs font-semibold hover:bg-surface-secondary">Go back</button><button type="button" onClick={() => void submitReview()} disabled={submitting} className="inline-flex min-h-10 flex-1 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-3 text-xs font-bold text-white hover:bg-[#24476b] disabled:opacity-50">{submitting ? <><LoaderCircle size={14} className="animate-spin" /> Recording…</> : <><Check size={14} /> Confirm decision</>}</button></div></div></div>}

      {documentOpen && selected && <div className="fixed inset-0 z-[70] flex items-center justify-center bg-[#07111f]/75 p-3 backdrop-blur-sm sm:p-6" role="dialog" aria-modal="true" aria-labelledby="document-preview-title"><div className="flex h-[min(92vh,900px)] w-full max-w-6xl flex-col overflow-hidden rounded-2xl border border-default bg-surface shadow-2xl"><div className="flex flex-wrap items-center justify-between gap-3 border-b border-default px-4 py-3 sm:px-5"><div className="flex min-w-0 items-center gap-3"><span className="grid h-9 w-9 shrink-0 place-items-center rounded-xl bg-accent-soft text-accent"><FileText size={17} /></span><div className="min-w-0"><h2 id="document-preview-title" className="truncate text-xs font-semibold">Submitted identity document</h2><p className="mt-0.5 font-mono text-[9px] text-muted">{shortId(selected.id)} · {humanize(selected.documentType)}</p></div></div><button type="button" onClick={() => setDocumentOpen(false)} className="inline-flex items-center gap-2 rounded-lg border border-default px-3 py-2 text-[10px] font-semibold hover:bg-surface-secondary"><X size={14} /> Close preview</button></div><div className="min-h-0 flex-1 bg-[#e9edf2] dark:bg-[#0b1421]"><iframe key={selected.id} title="KYC uploaded document" src={`/api/employee/kyc/submissions/${selected.id}/document`} className="h-full w-full border-0" /></div><div className="border-t border-default px-4 py-2.5 text-[9px] text-muted">Document is streamed through the authenticated employee API route. If the preview is blank, the file format may not be supported by this browser.</div></div></div>}
    </main>
  );
}
