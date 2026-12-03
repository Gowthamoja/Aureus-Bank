export type ApiPage<T> = {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
};

export type AmlCaseStatus =
  | "OPEN"
  | "UNDER_INVESTIGATION"
  | "ESCALATED"
  | "REPORTING"
  | "STR_SUBMITTED"
  | "CLOSED"
  | "DISMISSED";

export type AmlCasePriority = "LOW" | "MEDIUM" | "HIGH" | "CRITICAL";

export type AmlCaseSummary = {
  id: string;
  caseReference: string;
  customerId: string;
  customerName: string;
  customerEmail: string;
  status: AmlCaseStatus;
  priority: AmlCasePriority;
  assignedToUserId: string | null;
  assignedToEmail: string | null;
  alertCount: number;
  createdAt: string;
  updatedAt: string;
};

export type AmlCaseAlert = {
  id: string;
  alertType: string;
  description: string;
  status: string;
  triggeringTransactionId: string;
  createdAt: string;
};

export type AmlCaseTransaction = {
  transactionId: string;
  transactionType: string;
  fromAccountNumber: string | null;
  toAccountNumber: string | null;
  amount: number;
  status: string;
  fraudScore: number | null;
  fraudStatus: string | null;
  createdAt: string;
  completedAt: string | null;
};

export function getAmlTransactionEndpoints(
  transaction: Pick<AmlCaseTransaction, "transactionType" | "fromAccountNumber" | "toAccountNumber">,
) {
  const source = transaction.fromAccountNumber
    ?? (transaction.transactionType === "DEPOSIT"
      ? "External deposit source (bank / cash)"
      : "Not recorded");

  const destination = transaction.toAccountNumber
    ?? (transaction.transactionType === "WITHDRAWAL"
      ? "Bank / cash withdrawal"
      : "Not recorded");

  return { source, destination };
}

export type AmlCaseActivity = {
  id: string;
  activityType: string;
  message: string;
  actorUserId: string | null;
  actorName: string;
  actorEmail?: string | null;
  actorRole?: string | null;
  relatedAlertId: string | null;
  createdAt: string;
};

export type AmlInvestigationCase = {
  id: string;
  caseReference: string;
  customerId: string;
  customerName: string;
  customerEmail: string;
  customerPhone: string | null;
  status: AmlCaseStatus;
  priority: AmlCasePriority;
  assignedToUserId: string | null;
  assignedToEmail: string | null;
  openedByUserId: string | null;
  createdAt: string;
  updatedAt: string;
  closedAt: string | null;
  version: number;
  hasPriorDecision: boolean;
  alerts: AmlCaseAlert[];
  transactions: AmlCaseTransaction[];
  activities: AmlCaseActivity[];
};

export type AmlCasePrincipalReview = {
  id: string;
  investigationCaseId: string;
  principalOfficerUserId: string;
  principalOfficerEmail: string;
  decision: "STR_REQUIRED" | "NO_STR_REQUIRED";
  decisionNotes: string;
  reviewedAt: string;
};

export type AmlStrReport = {
  id: string;
  principalOfficerReviewId: string | null;
  complianceAlertId: string | null;
  investigationCaseId: string | null;
  investigationCaseReference?: string | null;
  reportReference: string;
  reportDetails: string;
  status: "DRAFT" | "PREPARED" | "SUBMITTED";
  preparedByUserId: string | null;
  preparedByName?: string | null;
  preparedByEmail: string | null;
  preparedAt: string | null;
  submittedAt: string | null;
  createdAt: string;
  updatedAt: string;
};

export const AML_CASE_STATUSES: Array<{ value: AmlCaseStatus | "ALL"; label: string }> = [
  { value: "ALL", label: "All statuses" },
  { value: "OPEN", label: "Open" },
  { value: "UNDER_INVESTIGATION", label: "Under investigation" },
  { value: "ESCALATED", label: "Escalated" },
  { value: "REPORTING", label: "Reporting" },
  { value: "STR_SUBMITTED", label: "STR submitted" },
  { value: "CLOSED", label: "Closed" },
  { value: "DISMISSED", label: "Dismissed" },
];

export function humanizeAml(value: string | null | undefined): string {
  if (!value) return "—";
  return value.toLowerCase().replaceAll("_", " ").replace(/\b\w/g, (letter) => letter.toUpperCase());
}

export function formatAmlDate(value: string | null | undefined): string {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}

export function formatAmlMoney(value: number | null | undefined): string {
  const amount = Number(value ?? 0);
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 2,
  }).format(Number.isFinite(amount) ? amount : 0);
}
