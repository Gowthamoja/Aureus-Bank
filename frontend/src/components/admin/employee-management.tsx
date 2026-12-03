"use client";

import { type FormEvent, type ReactNode, useCallback, useEffect, useMemo, useState } from "react";
import {
  AlertCircle,
  ArrowDown,
  ArrowUp,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock3,
  Eye,
  EyeOff,
  Filter,
  LoaderCircle,
  Mail,
  Plus,
  RefreshCw,
  Search,
  ShieldCheck,
  UserRoundCog,
  Users,
  X,
} from "lucide-react";

type EmployeeStatus = "ACTIVE" | "INACTIVE";
type EmployeeRole =
  | "BANK_STAFF"
  | "KYC_REVIEWER"
  | "COMPLIANCE_OFFICER"
  | "PRINCIPAL_OFFICER";

type Employee = {
  id: string;
  userId: string;
  firstName: string;
  lastName: string;
  email: string;
  employeeNumber: string;
  role: EmployeeRole | string;
  status: EmployeeStatus | string;
};

type EmployeePage = {
  content: Employee[];
  totalPages: number;
  totalElements: number;
  number: number;
  size?: number;
};

const PAGE_SIZE = 10;

const roleOptions: Array<{
  value: EmployeeRole;
  label: string;
  description: string;
}> = [
  {
    value: "BANK_STAFF",
    label: "Bank Staff",
    description: "Customer-facing banking and branch operations",
  },
  {
    value: "KYC_REVIEWER",
    label: "KYC Reviewer",
    description: "Customer identity and KYC submission reviews",
  },
  {
    value: "COMPLIANCE_OFFICER",
    label: "Compliance Officer",
    description: "AML alert investigation and recommendations",
  },
  {
    value: "PRINCIPAL_OFFICER",
    label: "Principal Officer",
    description: "Escalated AML cases and STR decisions",
  },
];

const initialForm = {
  email: "",
  password: "",
  firstName: "",
  lastName: "",
  employeeNumber: "",
  role: "BANK_STAFF" as EmployeeRole,
};

function roleLabel(role: string) {
  const knownRole = roleOptions.find((option) => option.value === role);
  return knownRole?.label ?? role.replaceAll("_", " ").toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase());
}

function roleDescription(role: string) {
  return roleOptions.find((option) => option.value === role)?.description ?? "Assigned employee role";
}

function employeeName(employee: Employee) {
  return `${employee.firstName ?? ""} ${employee.lastName ?? ""}`.trim() || "Unnamed employee";
}

function employeeInitials(employee: Employee) {
  const initials = `${employee.firstName?.[0] ?? ""}${employee.lastName?.[0] ?? ""}`.toUpperCase();
  return initials || "E";
}

function StatusBadge({ status }: { status: string }) {
  const active = status === "ACTIVE";
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[10px] font-semibold ${
        active
          ? "border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-300"
          : "border-slate-200 bg-slate-100 text-slate-600 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300"
      }`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${active ? "bg-emerald-500" : "bg-slate-400"}`} />
      {active ? "Active" : "Inactive"}
    </span>
  );
}

function Field({
  label,
  htmlFor,
  hint,
  children,
}: {
  label: string;
  htmlFor: string;
  hint?: string;
  children: ReactNode;
}) {
  return (
    <div className="min-w-0">
      <label htmlFor={htmlFor} className="mb-1.5 block text-xs font-semibold text-foreground">
        {label}
      </label>
      {children}
      {hint && <p className="mt-1.5 text-[10px] leading-4 text-muted">{hint}</p>}
    </div>
  );
}

const inputClassName =
  "h-11 w-full rounded-xl border border-default bg-background px-3 text-sm text-foreground outline-none transition placeholder:text-muted/70 focus:border-[#b68e49] focus:ring-2 focus:ring-[#b68e49]/10";

async function readJson(response: Response): Promise<unknown> {
  return response.json().catch(() => null);
}

async function requestEmployeePage(
  requestedPage: number,
  term: string,
  signal?: AbortSignal,
): Promise<EmployeePage> {
  const params = new URLSearchParams({ page: String(requestedPage), size: String(PAGE_SIZE) });
  if (term.trim()) params.set("search", term.trim());

  const response = await fetch(`/api/admin/employees?${params.toString()}`, {
    cache: "no-store",
    signal,
  });
  const body = await readJson(response);
  if (!response.ok) throw new Error(errorMessage(body, "Unable to retrieve employees."));

  return body as EmployeePage;
}

function errorMessage(body: unknown, fallback: string) {
  if (body && typeof body === "object" && "message" in body) {
    const message = (body as { message?: unknown }).message;
    if (typeof message === "string" && message.trim()) return message;
  }
  return fallback;
}

function SummaryCard({
  label,
  value,
  note,
  icon: Icon,
  tone,
}: {
  label: string;
  value: string;
  note: string;
  icon: typeof Users;
  tone: "gold" | "green" | "slate";
}) {
  const tones = {
    gold: "bg-[#f5eddc] text-[#98753a] dark:bg-[#49391e] dark:text-[#e8d2a1]",
    green: "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300",
    slate: "bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300",
  };

  return (
    <div className="rounded-2xl border border-default bg-surface p-4 shadow-[0_5px_20px_rgba(18,35,57,0.025)]">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-[11px] font-medium text-muted">{label}</p>
          <p className="mt-2 text-2xl font-semibold tracking-tight tabular-nums text-foreground">{value}</p>
          <p className="mt-1 text-[10px] leading-4 text-muted">{note}</p>
        </div>
        <span className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${tones[tone]}`}>
          <Icon size={18} />
        </span>
      </div>
    </div>
  );
}

export function EmployeeManagement() {
  const [employees, setEmployees] = useState<Employee[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [search, setSearch] = useState("");
  const [searchInput, setSearchInput] = useState("");
  const [form, setForm] = useState(initialForm);
  const [showForm, setShowForm] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [updatingId, setUpdatingId] = useState<string | null>(null);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [selectedEmployee, setSelectedEmployee] = useState<Employee | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState("");
  const [statusConfirmation, setStatusConfirmation] = useState<Employee | null>(null);

  const loadEmployees = useCallback(async (requestedPage: number, term: string) => {
    setLoading(true);
    try {
      const result = await requestEmployeePage(requestedPage, term);
      setEmployees(Array.isArray(result?.content) ? result.content : []);
      setTotalPages(Number(result?.totalPages ?? 0));
      setTotalElements(Number(result?.totalElements ?? 0));
      setPage(Number(result?.number ?? requestedPage));
      setError("");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to retrieve employees.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();

    requestEmployeePage(page, search, controller.signal)
      .then((result) => {
        if (controller.signal.aborted) return;
        setEmployees(Array.isArray(result?.content) ? result.content : []);
        setTotalPages(Number(result?.totalPages ?? 0));
        setTotalElements(Number(result?.totalElements ?? 0));
        setPage(Number(result?.number ?? page));
        setError("");
      })
      .catch((cause: unknown) => {
        if (controller.signal.aborted || (cause instanceof Error && cause.name === "AbortError")) return;
        setError(cause instanceof Error ? cause.message : "Unable to retrieve employees.");
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });

    return () => controller.abort();
  }, [page, search]);

  const activeOnPage = useMemo(
    () => employees.filter((employee) => employee.status === "ACTIVE").length,
    [employees],
  );
  const inactiveOnPage = employees.length - activeOnPage;
  const roleCounts = useMemo(
    () => roleOptions.map((role) => ({
      ...role,
      count: employees.filter((employee) => employee.role === role.value).length,
    })),
    [employees],
  );

  function updateForm(field: keyof typeof initialForm, value: string) {
    setForm((current) => ({ ...current, [field]: value }));
  }

  async function createEmployee(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError("");
    setMessage("");

    try {
      const response = await fetch("/api/admin/employees", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          ...form,
          email: form.email.trim(),
          firstName: form.firstName.trim(),
          lastName: form.lastName.trim(),
          employeeNumber: form.employeeNumber.trim(),
        }),
      });
      const body = await readJson(response);
      if (!response.ok) throw new Error(errorMessage(body, "Unable to create employee."));

      setForm(initialForm);
      setShowPassword(false);
      setShowForm(false);
      setMessage("Employee account created. Share the temporary sign-in password through your approved secure channel.");
      setSearch("");
      setSearchInput("");
      setPage(0);
      await loadEmployees(0, "");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to create employee.");
    } finally {
      setSaving(false);
    }
  }

  async function openEmployeeDetails(employee: Employee) {
    setSelectedEmployee(employee);
    setDetailLoading(true);
    setDetailError("");

    try {
      const response = await fetch(`/api/admin/employees/${encodeURIComponent(employee.id)}`, {
        cache: "no-store",
      });
      const body = await readJson(response);
      if (!response.ok) throw new Error(errorMessage(body, "Unable to retrieve employee details."));
      setSelectedEmployee(body as Employee);
    } catch (cause) {
      setDetailError(cause instanceof Error ? cause.message : "Unable to retrieve employee details.");
    } finally {
      setDetailLoading(false);
    }
  }

  async function changeStatus(employee: Employee) {
    const nextStatus: EmployeeStatus = employee.status === "ACTIVE" ? "INACTIVE" : "ACTIVE";
    setUpdatingId(employee.id);
    setError("");
    setMessage("");

    try {
      const response = await fetch(`/api/admin/employees/${encodeURIComponent(employee.id)}/status`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ status: nextStatus }),
      });
      const body = await readJson(response);
      if (!response.ok) throw new Error(errorMessage(body, `Unable to ${nextStatus.toLowerCase()} employee.`));

      setMessage(`${employeeName(employee)} has been ${nextStatus.toLowerCase()}.`);
      setStatusConfirmation(null);
      await loadEmployees(page, search);

      if (selectedEmployee?.id === employee.id) {
        setSelectedEmployee(body as Employee);
      }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Unable to update employee status.");
    } finally {
      setUpdatingId(null);
    }
  }

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const nextSearch = searchInput.trim();
    setMessage("");

    if (page === 0 && nextSearch === search) {
      void loadEmployees(0, nextSearch);
      return;
    }

    setLoading(true);
    setPage(0);
    setSearch(nextSearch);
  }

  function clearSearch() {
    setSearchInput("");
    setMessage("");

    if (page === 0 && search === "") {
      void loadEmployees(0, "");
      return;
    }

    setLoading(true);
    setPage(0);
    setSearch("");
  }

  const rangeStart = totalElements === 0 ? 0 : page * PAGE_SIZE + 1;
  const rangeEnd = Math.min(page * PAGE_SIZE + employees.length, totalElements);

  return (
    <section className="space-y-5">
      <div className="grid gap-3 sm:grid-cols-3">
        <SummaryCard
          label="Matching employees"
          value={totalElements.toLocaleString("en-IN")}
          note={search ? "Results matching your search" : "Total employee records"}
          icon={Users}
          tone="gold"
        />
        <SummaryCard
          label="Active on this page"
          value={activeOnPage.toLocaleString("en-IN")}
          note={`Of ${employees.length} employees currently displayed`}
          icon={CheckCircle2}
          tone="green"
        />
        <SummaryCard
          label="Inactive on this page"
          value={inactiveOnPage.toLocaleString("en-IN")}
          note="Access disabled for these employees"
          icon={Clock3}
          tone="slate"
        />
      </div>

      <section className="overflow-hidden rounded-2xl border border-default bg-surface shadow-[0_8px_28px_rgba(18,35,57,0.045)]">
        <div className="border-b border-default px-5 py-5 sm:px-6">
          <div className="flex flex-col justify-between gap-4 lg:flex-row lg:items-center">
            <div className="flex items-start gap-3">
              <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-[#f5eddc] text-[#98753a] dark:bg-[#49391e] dark:text-[#e8d2a1]">
                <UserRoundCog size={20} />
              </span>
              <div>
                <p className="text-[10px] font-bold tracking-[0.18em] text-[#a88443]">WORKFORCE ADMINISTRATION</p>
                <h2 className="mt-1 text-lg font-semibold tracking-tight text-foreground">Employee directory</h2>
                <p className="mt-1 max-w-xl text-xs leading-5 text-muted">
                  Create employee identities, assign operational roles and manage account access.
                </p>
              </div>
            </div>

            <button
              type="button"
              onClick={() => {
                setShowForm((current) => !current);
                setError("");
                setMessage("");
              }}
              className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 text-xs font-semibold text-white transition hover:bg-[#1d3d65] dark:bg-[#d4b878] dark:text-[#142b4a] dark:hover:bg-[#e6cd98]"
            >
              {showForm ? <X size={15} /> : <Plus size={15} />}
              {showForm ? "Close form" : "Create employee"}
            </button>
          </div>

          <div className="mt-5 rounded-xl border border-default bg-surface-secondary/70 p-3.5">
            <div className="mb-3 flex items-center gap-2">
              <ShieldCheck size={14} className="text-accent" />
              <p className="text-[10px] font-semibold uppercase tracking-[0.12em] text-muted">Operational roles</p>
              <span className="ml-auto text-[10px] text-muted">Counts on this page</span>
            </div>
            <div className="grid gap-2 sm:grid-cols-2 xl:grid-cols-4">
              {roleCounts.map((role) => (
                <div key={role.value} className="flex min-w-0 items-center justify-between gap-2 rounded-lg bg-surface px-3 py-2.5">
                  <div className="min-w-0">
                    <p className="truncate text-[11px] font-semibold text-foreground">{role.label}</p>
                    <p className="mt-0.5 truncate text-[9px] text-muted">{role.description}</p>
                  </div>
                  <span className="rounded-md bg-surface-secondary px-2 py-1 text-xs font-semibold tabular-nums text-foreground">{role.count}</span>
                </div>
              ))}
            </div>
          </div>
        </div>

        {showForm && (
          <div className="border-b border-default bg-surface-secondary/45 px-5 py-5 sm:px-6">
            <div className="mb-4 flex items-start gap-3">
              <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-surface text-accent"><Plus size={17} /></span>
              <div>
                <h3 className="text-sm font-semibold text-foreground">Create an employee account</h3>
                <p className="mt-1 max-w-2xl text-xs leading-5 text-muted">
                  Creates the employee identity in Keycloak and the employee record in Aureus. Role permissions are enforced by the backend.
                </p>
              </div>
            </div>

            <form onSubmit={createEmployee} className="grid gap-4 sm:grid-cols-2">
              <Field label="First name" htmlFor="employee-first-name">
                <input id="employee-first-name" required maxLength={100} autoComplete="given-name" value={form.firstName} onChange={(event) => updateForm("firstName", event.target.value)} className={inputClassName} placeholder="Enter first name" />
              </Field>
              <Field label="Last name" htmlFor="employee-last-name">
                <input id="employee-last-name" required maxLength={100} autoComplete="family-name" value={form.lastName} onChange={(event) => updateForm("lastName", event.target.value)} className={inputClassName} placeholder="Enter last name" />
              </Field>
              <Field label="Work email" htmlFor="employee-email" hint="This email is used as the employee's sign-in identity.">
                <input id="employee-email" type="email" required maxLength={255} autoComplete="email" value={form.email} onChange={(event) => updateForm("email", event.target.value)} className={inputClassName} placeholder="name@company.com" />
              </Field>
              <Field label="Employee number" htmlFor="employee-number">
                <input id="employee-number" required maxLength={50} value={form.employeeNumber} onChange={(event) => updateForm("employeeNumber", event.target.value)} className={inputClassName} placeholder="e.g. AUR-EMP-001" />
              </Field>
              <Field label="Temporary password" htmlFor="employee-password" hint="Must contain 8–128 characters. Share it only through an approved secure channel.">
                <div className="relative">
                  <input id="employee-password" type={showPassword ? "text" : "password"} required minLength={8} maxLength={128} autoComplete="new-password" value={form.password} onChange={(event) => updateForm("password", event.target.value)} className={`${inputClassName} pr-11`} placeholder="Set an initial password" />
                  <button type="button" onClick={() => setShowPassword((value) => !value)} aria-label={showPassword ? "Hide temporary password" : "Show temporary password"} className="absolute right-2 top-1/2 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-lg text-muted hover:bg-surface-secondary hover:text-foreground">
                    {showPassword ? <EyeOff size={15} /> : <Eye size={15} />}
                  </button>
                </div>
              </Field>
              <Field label="Assigned role" htmlFor="employee-role" hint={roleDescription(form.role)}>
                <select id="employee-role" value={form.role} onChange={(event) => updateForm("role", event.target.value)} className={inputClassName}>
                  {roleOptions.map((role) => <option key={role.value} value={role.value}>{role.label}</option>)}
                </select>
              </Field>

              <div className="flex flex-wrap items-center gap-2 border-t border-default pt-4 sm:col-span-2">
                <button type="submit" disabled={saving} className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-4 text-xs font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-not-allowed disabled:opacity-60 dark:bg-[#d4b878] dark:text-[#142b4a]">
                  {saving ? <LoaderCircle size={15} className="animate-spin" /> : <Plus size={15} />}
                  {saving ? "Creating account..." : "Create employee account"}
                </button>
                <button type="button" disabled={saving} onClick={() => { setShowForm(false); setForm(initialForm); setShowPassword(false); }} className="inline-flex min-h-10 items-center justify-center rounded-xl border border-default px-4 text-xs font-semibold text-foreground transition hover:bg-surface disabled:opacity-50">Cancel</button>
                <p className="text-[10px] text-muted sm:ml-auto">Role changes are not currently available after creation.</p>
              </div>
            </form>
          </div>
        )}

        <div className="px-5 py-5 sm:px-6">
          <div className="flex flex-col justify-between gap-3 xl:flex-row xl:items-center">
            <div>
              <h3 className="text-sm font-semibold text-foreground">Staff accounts</h3>
              <p className="mt-1 text-[11px] text-muted">Search by employee name, email address or employee number.</p>
            </div>
            <div className="flex w-full flex-col gap-2 sm:flex-row xl:max-w-[560px]">
              <form onSubmit={submitSearch} className="flex min-w-0 flex-1 gap-2">
                <div className="relative min-w-0 flex-1">
                  <Search size={15} className="absolute left-3 top-1/2 -translate-y-1/2 text-muted" />
                  <input value={searchInput} onChange={(event) => setSearchInput(event.target.value)} placeholder="Search employees..." aria-label="Search employees" className={`${inputClassName} pl-9`} />
                </div>
                <button type="submit" className="rounded-xl bg-[#142b4a] px-4 text-xs font-semibold text-white transition hover:bg-[#1d3d65] dark:bg-[#d4b878] dark:text-[#142b4a]">Search</button>
              </form>
              <button type="button" onClick={clearSearch} aria-label="Clear employee search" className="inline-flex h-11 shrink-0 items-center justify-center gap-2 rounded-xl border border-default px-3 text-xs font-semibold text-muted transition hover:bg-surface-secondary hover:text-foreground">
                <Filter size={14} /> Clear
              </button>
              <button type="button" onClick={() => void loadEmployees(page, search)} disabled={loading} aria-label="Refresh employee list" className="inline-flex h-11 shrink-0 items-center justify-center gap-2 rounded-xl border border-default px-3 text-xs font-semibold text-muted transition hover:bg-surface-secondary hover:text-foreground disabled:opacity-50">
                <RefreshCw size={14} className={loading ? "animate-spin" : ""} /> Refresh
              </button>
            </div>
          </div>

          {message && (
            <div role="status" className="mt-4 flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs leading-5 text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-200">
              <CheckCircle2 size={15} className="mt-0.5 shrink-0" />{message}
            </div>
          )}
          {error && (
            <div role="alert" className="mt-4 flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs leading-5 text-rose-800 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-200">
              <AlertCircle size={15} className="mt-0.5 shrink-0" />{error}
            </div>
          )}

          <div className="mt-5 overflow-hidden rounded-xl border border-default">
            {loading ? (
              <div className="flex min-h-56 items-center justify-center gap-2 text-xs text-muted"><LoaderCircle size={16} className="animate-spin" />Loading employee records...</div>
            ) : employees.length === 0 ? (
              <div className="px-5 py-14 text-center">
                <Users size={27} className="mx-auto text-muted" />
                <p className="mt-3 text-sm font-semibold text-foreground">No employees found</p>
                <p className="mt-1 text-xs text-muted">Try a different search or create a new employee account.</p>
                {search && <button type="button" onClick={clearSearch} className="mt-4 text-xs font-semibold text-[#98753a] hover:underline">Clear search</button>}
              </div>
            ) : (
              <>
                <div className="hidden overflow-x-auto md:block">
                  <table className="w-full min-w-[850px] text-left">
                    <thead className="bg-surface-secondary">
                      <tr className="text-[10px] font-semibold uppercase tracking-[0.12em] text-muted">
                        <th className="px-4 py-3.5">Employee</th>
                        <th className="px-4 py-3.5">Employee number</th>
                        <th className="px-4 py-3.5">Role</th>
                        <th className="px-4 py-3.5">Account status</th>
                        <th className="px-4 py-3.5 text-right">Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {employees.map((employee) => (
                        <tr key={employee.id} className="border-t border-default transition hover:bg-surface-secondary/55">
                          <td className="px-4 py-3.5">
                            <div className="flex items-center gap-3">
                              <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[#f2ead8] text-[11px] font-bold text-[#82652e] dark:bg-[#49391e] dark:text-[#e8d2a1]">{employeeInitials(employee)}</span>
                              <div className="min-w-0">
                                <p className="truncate text-xs font-semibold text-foreground">{employeeName(employee)}</p>
                                <p className="mt-1 flex items-center gap-1 truncate text-[10px] text-muted"><Mail size={11} />{employee.email}</p>
                              </div>
                            </div>
                          </td>
                          <td className="px-4 py-3.5 text-xs font-medium text-foreground">{employee.employeeNumber}</td>
                          <td className="px-4 py-3.5">
                            <span className="inline-flex items-center gap-1.5 rounded-lg bg-surface-secondary px-2.5 py-1.5 text-[10px] font-medium text-foreground"><ShieldCheck size={12} className="text-accent" />{roleLabel(employee.role)}</span>
                          </td>
                          <td className="px-4 py-3.5"><StatusBadge status={employee.status} /></td>
                          <td className="px-4 py-3.5">
                            <div className="flex items-center justify-end gap-3">
                              <button type="button" onClick={() => void openEmployeeDetails(employee)} className="inline-flex items-center gap-1.5 text-[11px] font-semibold text-muted transition hover:text-foreground"><Eye size={13} />Details</button>
                              <button type="button" disabled={updatingId === employee.id} onClick={() => setStatusConfirmation(employee)} className={`text-[11px] font-semibold underline-offset-4 hover:underline disabled:opacity-50 ${employee.status === "ACTIVE" ? "text-rose-600 dark:text-rose-300" : "text-emerald-700 dark:text-emerald-300"}`}>
                                {updatingId === employee.id ? "Updating..." : employee.status === "ACTIVE" ? "Deactivate" : "Activate"}
                              </button>
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="divide-y divide-default md:hidden">
                  {employees.map((employee) => (
                    <article key={employee.id} className="flex items-start gap-3 p-4">
                      <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[#f2ead8] text-xs font-bold text-[#82652e] dark:bg-[#49391e] dark:text-[#e8d2a1]">{employeeInitials(employee)}</span>
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-start justify-between gap-2">
                          <div className="min-w-0"><p className="truncate text-xs font-semibold text-foreground">{employeeName(employee)}</p><p className="mt-1 break-all text-[10px] text-muted">{employee.email}</p></div>
                          <StatusBadge status={employee.status} />
                        </div>
                        <div className="mt-2 flex flex-wrap gap-2 text-[10px] text-muted"><span>{employee.employeeNumber}</span><span>·</span><span>{roleLabel(employee.role)}</span></div>
                        <div className="mt-3 flex items-center gap-4">
                          <button type="button" onClick={() => void openEmployeeDetails(employee)} className="inline-flex items-center gap-1.5 text-[11px] font-semibold text-muted"><Eye size={13} />View details</button>
                          <button type="button" disabled={updatingId === employee.id} onClick={() => setStatusConfirmation(employee)} className={`text-[11px] font-semibold disabled:opacity-50 ${employee.status === "ACTIVE" ? "text-rose-600 dark:text-rose-300" : "text-emerald-700 dark:text-emerald-300"}`}>
                            {updatingId === employee.id ? "Updating..." : employee.status === "ACTIVE" ? "Deactivate access" : "Activate access"}
                          </button>
                        </div>
                      </div>
                    </article>
                  ))}
                </div>
              </>
            )}
          </div>

          <div className="mt-4 flex flex-col gap-3 border-t border-default pt-4 sm:flex-row sm:items-center sm:justify-between">
            <p className="text-[11px] text-muted">
              Showing <span className="font-semibold text-foreground">{rangeStart}–{rangeEnd}</span> of <span className="font-semibold text-foreground">{totalElements.toLocaleString("en-IN")}</span> employees · Page {totalPages === 0 ? 0 : page + 1} of {totalPages}
            </p>
            <div className="flex gap-2">
              <button type="button" disabled={loading || page <= 0} onClick={() => { setLoading(true); setPage((current) => current - 1); }} className="inline-flex h-9 items-center gap-1 rounded-lg border border-default px-3 text-[11px] font-semibold text-foreground transition hover:bg-surface-secondary disabled:cursor-not-allowed disabled:opacity-40"><ChevronLeft size={14} />Previous</button>
              <button type="button" disabled={loading || totalPages === 0 || page + 1 >= totalPages} onClick={() => { setLoading(true); setPage((current) => current + 1); }} className="inline-flex h-9 items-center gap-1 rounded-lg border border-default px-3 text-[11px] font-semibold text-foreground transition hover:bg-surface-secondary disabled:cursor-not-allowed disabled:opacity-40">Next<ChevronRight size={14} /></button>
            </div>
          </div>
        </div>
      </section>

      {selectedEmployee && (
        <div className="fixed inset-0 z-[80] flex items-end justify-center bg-slate-950/55 p-0 backdrop-blur-[2px] sm:items-center sm:p-5" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelectedEmployee(null); }}>
          <section role="dialog" aria-modal="true" aria-labelledby="employee-details-title" className="max-h-[90vh] w-full max-w-xl overflow-y-auto rounded-t-2xl border border-default bg-surface shadow-2xl sm:rounded-2xl">
            <div className="flex items-start justify-between border-b border-default px-5 py-4 sm:px-6">
              <div><p className="text-[10px] font-bold tracking-[0.16em] text-[#a88443]">EMPLOYEE RECORD</p><h3 id="employee-details-title" className="mt-1 text-base font-semibold text-foreground">Employee details</h3></div>
              <button type="button" onClick={() => setSelectedEmployee(null)} aria-label="Close employee details" className="flex h-9 w-9 items-center justify-center rounded-lg text-muted hover:bg-surface-secondary hover:text-foreground"><X size={17} /></button>
            </div>
            {detailLoading ? (
              <div className="flex min-h-52 items-center justify-center gap-2 text-xs text-muted"><LoaderCircle size={16} className="animate-spin" />Loading employee details...</div>
            ) : detailError ? (
              <div role="alert" className="m-5 rounded-xl border border-rose-200 bg-rose-50 p-4 text-xs text-rose-800 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-200">{detailError}</div>
            ) : (
              <div className="p-5 sm:p-6">
                <div className="flex flex-wrap items-center gap-3 rounded-xl bg-surface-secondary p-4">
                  <span className="flex h-12 w-12 items-center justify-center rounded-full bg-[#f2ead8] text-sm font-bold text-[#82652e] dark:bg-[#49391e] dark:text-[#e8d2a1]">{employeeInitials(selectedEmployee)}</span>
                  <div className="min-w-0 flex-1"><p className="truncate text-sm font-semibold text-foreground">{employeeName(selectedEmployee)}</p><p className="mt-1 break-all text-xs text-muted">{selectedEmployee.email}</p></div>
                  <StatusBadge status={selectedEmployee.status} />
                </div>
                <div className="mt-5 grid gap-4 sm:grid-cols-2">
                  <div><p className="text-[10px] font-medium uppercase tracking-wider text-muted">Employee number</p><p className="mt-1.5 text-sm font-semibold text-foreground">{selectedEmployee.employeeNumber}</p></div>
                  <div><p className="text-[10px] font-medium uppercase tracking-wider text-muted">Assigned role</p><p className="mt-1.5 text-sm font-semibold text-foreground">{roleLabel(selectedEmployee.role)}</p></div>
                  <div className="sm:col-span-2"><p className="text-[10px] font-medium uppercase tracking-wider text-muted">Role responsibilities</p><p className="mt-1.5 text-xs leading-5 text-foreground">{roleDescription(selectedEmployee.role)}</p></div>
                  <div className="sm:col-span-2"><p className="text-[10px] font-medium uppercase tracking-wider text-muted">Employee record ID</p><p className="mt-1.5 break-all font-mono text-[11px] text-muted">{selectedEmployee.id}</p></div>
                </div>
                <div className="mt-5 rounded-xl border border-default p-3.5">
                  <div className="flex items-start gap-2"><AlertCircle size={15} className="mt-0.5 shrink-0 text-muted" /><p className="text-[11px] leading-5 text-muted">Role changes are not currently supported by the employee API. To change responsibilities, use the approved identity and access-management process.</p></div>
                </div>
                <div className="mt-5 flex flex-wrap justify-end gap-2">
                  <button type="button" onClick={() => setSelectedEmployee(null)} className="inline-flex h-10 items-center rounded-xl border border-default px-4 text-xs font-semibold text-foreground hover:bg-surface-secondary">Close</button>
                  <button type="button" onClick={() => { setStatusConfirmation(selectedEmployee); setSelectedEmployee(null); }} className={`inline-flex h-10 items-center gap-2 rounded-xl px-4 text-xs font-semibold ${selectedEmployee.status === "ACTIVE" ? "bg-rose-600 text-white hover:bg-rose-700" : "bg-emerald-700 text-white hover:bg-emerald-800"}`}>
                    {selectedEmployee.status === "ACTIVE" ? "Deactivate access" : "Activate access"}
                  </button>
                </div>
              </div>
            )}
          </section>
        </div>
      )}

      {statusConfirmation && (
        <div className="fixed inset-0 z-[90] flex items-center justify-center bg-slate-950/55 p-4 backdrop-blur-[2px]">
          <section role="dialog" aria-modal="true" aria-labelledby="employee-status-title" className="w-full max-w-md rounded-2xl border border-default bg-surface p-5 shadow-2xl sm:p-6">
            <span className={`flex h-11 w-11 items-center justify-center rounded-xl ${statusConfirmation.status === "ACTIVE" ? "bg-rose-50 text-rose-700 dark:bg-rose-950/50 dark:text-rose-300" : "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300"}`}>
              {statusConfirmation.status === "ACTIVE" ? <ArrowDown size={19} /> : <ArrowUp size={19} />}
            </span>
            <h3 id="employee-status-title" className="mt-4 text-base font-semibold text-foreground">{statusConfirmation.status === "ACTIVE" ? "Deactivate employee access?" : "Reactivate employee access?"}</h3>
            <p className="mt-2 text-xs leading-5 text-muted">
              {statusConfirmation.status === "ACTIVE"
                ? `This will disable ${employeeName(statusConfirmation)}'s employee access in Aureus and disable their Keycloak account.`
                : `This will re-enable ${employeeName(statusConfirmation)}'s employee access and Keycloak account.`}
            </p>
            <div className="mt-5 flex flex-wrap justify-end gap-2">
              <button type="button" disabled={updatingId === statusConfirmation.id} onClick={() => setStatusConfirmation(null)} className="inline-flex h-10 items-center rounded-xl border border-default px-4 text-xs font-semibold text-foreground hover:bg-surface-secondary disabled:opacity-50">Cancel</button>
              <button type="button" disabled={updatingId === statusConfirmation.id} onClick={() => void changeStatus(statusConfirmation)} className={`inline-flex h-10 items-center gap-2 rounded-xl px-4 text-xs font-semibold text-white disabled:opacity-60 ${statusConfirmation.status === "ACTIVE" ? "bg-rose-600 hover:bg-rose-700" : "bg-emerald-700 hover:bg-emerald-800"}`}>
                {updatingId === statusConfirmation.id && <LoaderCircle size={14} className="animate-spin" />}
                {statusConfirmation.status === "ACTIVE" ? "Confirm deactivation" : "Confirm activation"}
              </button>
            </div>
          </section>
        </div>
      )}
    </section>
  );
}
