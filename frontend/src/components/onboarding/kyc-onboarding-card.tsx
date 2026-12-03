"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  Clock3,
  FileCheck2,
  FileUp,
  LoaderCircle,
  ShieldCheck,
  UploadCloud,
} from "lucide-react";

type KycSubmission = {
  id: string;
  customerId: string;
  documentType: string;
  status: string;
  submittedAt: string;
  updatedAt: string;
};

type KycDocumentType = "PASSPORT" | "DRIVING_LICENSE" | "VOTER_ID";

const DOCUMENT_TYPES: { value: KycDocumentType; label: string }[] = [
  { value: "PASSPORT", label: "Passport" },
  { value: "DRIVING_LICENSE", label: "Driving licence" },
  { value: "VOTER_ID", label: "Voter ID" },
];

const MAX_FILE_SIZE = 5 * 1024 * 1024;

const ALLOWED_FILE_TYPES = [
  "application/pdf",
  "image/jpeg",
  "image/png",
];

const ALLOWED_FILE_EXTENSIONS = [".pdf", ".jpg", ".jpeg", ".png"];

function extensionMatchesMimeType(extension: string, mimeType: string) {
  if (mimeType === "application/pdf") return extension === ".pdf";
  if (mimeType === "image/jpeg") return extension === ".jpg" || extension === ".jpeg";
  if (mimeType === "image/png") return extension === ".png";
  return false;
}

function hasMatchingFileSignature(bytes: Uint8Array, mimeType: string) {
  if (mimeType === "application/pdf") {
    return (
      bytes.length >= 5 &&
      bytes[0] === 0x25 &&
      bytes[1] === 0x50 &&
      bytes[2] === 0x44 &&
      bytes[3] === 0x46 &&
      bytes[4] === 0x2d
    );
  }

  if (mimeType === "image/jpeg") {
    return (
      bytes.length >= 3 &&
      bytes[0] === 0xff &&
      bytes[1] === 0xd8 &&
      bytes[2] === 0xff
    );
  }

  if (mimeType === "image/png") {
    return (
      bytes.length >= 8 &&
      bytes[0] === 0x89 &&
      bytes[1] === 0x50 &&
      bytes[2] === 0x4e &&
      bytes[3] === 0x47 &&
      bytes[4] === 0x0d &&
      bytes[5] === 0x0a &&
      bytes[6] === 0x1a &&
      bytes[7] === 0x0a
    );
  }

  return false;
}

function formatDate(value?: string) {
  if (!value) return "Date unavailable";

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return "Date unavailable";
  }

  return date.toLocaleString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function readableStatus(status: string) {
  return status.replaceAll("_", " ").toLowerCase();
}

function statusPresentation(status: string) {
  switch (status.toUpperCase()) {
    case "VERIFIED":
      return {
        icon: CheckCircle2,
        label: "Verified",
        description: "Your identity documents have been verified.",
        className: "bg-emerald-500/10 text-emerald-600",
      };

    case "PENDING":
      return {
        icon: Clock3,
        label: "Pending",
        description: "Your documents have been submitted and are awaiting review.",
        className: "bg-amber-500/10 text-amber-700 dark:text-amber-400",
      };

    case "UNDER_REVIEW":
      return {
        icon: Clock3,
        label: "Under review",
        description: "Your documents are currently being reviewed.",
        className: "bg-blue-500/10 text-blue-600 dark:text-blue-400",
      };

    case "REQUIRES_CORRECTION":
      return {
        icon: AlertCircle,
        label: "Correction required",
        description:
          "Your previous submission requires correction. Please review your document details and submit again.",
        className: "bg-orange-500/10 text-orange-700 dark:text-orange-400",
      };

    case "REJECTED":
      return {
        icon: AlertCircle,
        label: "Rejected",
        description:
          "Your previous submission was rejected. You can submit your documents again.",
        className: "bg-red-500/10 text-red-600",
      };

    default:
      return {
        icon: Clock3,
        label: readableStatus(status),
        description: "Your KYC submission status is being retrieved.",
        className: "bg-surface-secondary text-muted",
      };
  }
}

async function readApiResponse(response: Response) {
  const result = await response.json().catch(() => null);

  if (!response.ok) {
    throw new Error(
      typeof result?.message === "string"
        ? result.message
        : "The request could not be completed. Please try again.",
    );
  }

  return result;
}

function createSimulatedDocumentReference() {
  const bytes = new Uint8Array(8);
  window.crypto.getRandomValues(bytes);

  const randomPart = Array.from(bytes, (byte) =>
    byte.toString(16).padStart(2, "0"),
  ).join("").toUpperCase();

  return `SIM-KYC-${new Date().getFullYear()}-${randomPart}`;
}

export function KycOnboardingCard({
  onSubmissionSuccess,
}: {
  onSubmissionSuccess?: () => void;
}) {
  const [submissions, setSubmissions] = useState<KycSubmission[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");

  const [documentType, setDocumentType] =
    useState<KycDocumentType>("PASSPORT");
  const [submissionReference, setSubmissionReference] = useState<string | null>(null);
  const [file, setFile] = useState<File | null>(null);

  const loadSubmissions = useCallback(async () => {
    setLoadError("");

    try {
      const response = await fetch("/api/customer/kyc", {
        method: "GET",
        cache: "no-store",
      });

      const result = await readApiResponse(response);

      if (!Array.isArray(result)) {
        throw new Error("The KYC service returned an unexpected response.");
      }

      const ordered = [...result].sort((a, b) => {
        const first = new Date(a?.submittedAt ?? 0).getTime();
        const second = new Date(b?.submittedAt ?? 0).getTime();

        return second - first;
      });

      setSubmissions(ordered);
    } catch (error) {
      setLoadError(
        error instanceof Error
          ? error.message
          : "Unable to retrieve your KYC status.",
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void loadSubmissions();
    }, 0);

    return () => window.clearTimeout(timer);
  }, [loadSubmissions]);

  const latestSubmission = submissions[0] ?? null;
  const latestStatus = latestSubmission?.status?.toUpperCase() ?? "";
  const isVerified = latestStatus === "VERIFIED";

  const isAwaitingReview =
    latestStatus === "PENDING" || latestStatus === "UNDER_REVIEW";

  const canSubmit =
    !latestSubmission ||
    latestStatus === "REQUIRES_CORRECTION" ||
    latestStatus === "REJECTED";

  async function handleFileChange(event: React.ChangeEvent<HTMLInputElement>) {
    const input = event.currentTarget;
    const selectedFile = input.files?.[0] ?? null;

    setSubmitError("");
    setSuccessMessage("");
    setFile(null);

    if (!selectedFile) {
      return;
    }

    const extension = selectedFile.name
      .slice(selectedFile.name.lastIndexOf("."))
      .toLowerCase();

    if (
      !ALLOWED_FILE_EXTENSIONS.includes(extension) ||
      !ALLOWED_FILE_TYPES.includes(selectedFile.type) ||
      !extensionMatchesMimeType(extension, selectedFile.type)
    ) {
      input.value = "";
      setSubmitError("Only PDF, JPEG, and PNG documents are accepted. Make sure the file extension and format match.");
      return;
    }

    if (selectedFile.size === 0) {
      input.value = "";
      setSubmitError("The selected document is empty.");
      return;
    }

    if (selectedFile.size > MAX_FILE_SIZE) {
      input.value = "";
      setSubmitError("The document must not exceed 5 MB.");
      return;
    }

    try {
      const header = new Uint8Array(
        await selectedFile.slice(0, 8).arrayBuffer(),
      );

      if (!hasMatchingFileSignature(header, selectedFile.type)) {
        input.value = "";
        setSubmitError("The file content does not match its selected format. Choose a valid PDF, JPEG, or PNG document.");
        return;
      }

      setFile(selectedFile);
    } catch {
      input.value = "";
      setSubmitError("Unable to validate this document. Please choose another file.");
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    setSubmitError("");
    setSuccessMessage("");

    if (!canSubmit) {
      setSubmitError(
        "A new submission is not available while your current KYC status is being processed.",
      );
      return;
    }

    if (!file) {
      setSubmitError("Choose a document to upload.");
      return;
    }

    const formData = new FormData();
    const reference = submissionReference ?? createSimulatedDocumentReference();

    // Keep the same reference when the customer retries a failed submission.
    if (!submissionReference) {
      setSubmissionReference(reference);
    }

    formData.set("documentType", documentType);
    formData.set("documentNumber", reference);
    formData.set("file", file);

    setSubmitting(true);

    try {
      const response = await fetch("/api/customer/kyc", {
        method: "POST",
        body: formData,
      });

      await readApiResponse(response);

      setFile(null);
      setSubmissionReference(null);

      const fileInput = document.getElementById(
        "kyc-document-file",
      ) as HTMLInputElement | null;

      if (fileInput) {
        fileInput.value = "";
      }

      setSuccessMessage(
        "Your KYC documents have been submitted successfully.",
      );

      await loadSubmissions();
      onSubmissionSuccess?.();
    } catch (error) {
      setSubmitError(
        error instanceof Error
          ? error.message
          : "Unable to submit your KYC documents. Please try again.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  const inputClass =
    "w-full rounded-xl border border-default bg-background px-4 py-3 text-sm outline-none transition focus:border-accent focus:ring-2 focus:ring-accent/20";

  const labelClass = "mb-2 block text-xs font-semibold text-muted";

  return (
    <section className="overflow-hidden rounded-[24px] border border-default bg-surface shadow-sm">
      <div className="flex flex-col gap-4 border-b border-default px-5 py-5 sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-accent-soft text-accent">
            <ShieldCheck size={21} />
          </div>

          <div>
            <p className="text-[10px] font-bold tracking-[0.2em] text-accent">
              IDENTITY VERIFICATION
            </p>
            <h3 className="mt-1 font-serif text-2xl">Know your customer</h3>
          </div>
        </div>

        {latestSubmission && (
          <span
            className={`inline-flex w-fit items-center gap-1.5 rounded-full px-3 py-1.5 text-[10px] font-bold uppercase tracking-wide ${statusPresentation(latestStatus).className}`}
          >
            {statusPresentation(latestStatus).label}
          </span>
        )}
      </div>

      <div className="p-5 sm:p-6">
        {loading ? (
          <div className="flex items-center gap-2 py-8 text-sm text-muted">
            <LoaderCircle size={17} className="animate-spin" />
            Retrieving your KYC status...
          </div>
        ) : loadError ? (
          <div
            role="alert"
            className="rounded-2xl border border-red-500/30 bg-red-500/10 p-4"
          >
            <p className="text-sm text-red-600">{loadError}</p>

            <button
              type="button"
              onClick={() => {
                setLoading(true);
                void loadSubmissions();
              }}
              className="mt-3 text-xs font-semibold text-accent underline underline-offset-4"
            >
              Try again
            </button>
          </div>
        ) : (
          <>
            {latestSubmission && (
              <div className="rounded-2xl border border-default bg-surface-secondary p-4">
                <div className="flex items-start gap-3">
                  {(() => {
                    const StatusIcon = statusPresentation(latestStatus).icon;

                    return (
                      <StatusIcon
                        size={20}
                        className="mt-0.5 shrink-0 text-accent"
                      />
                    );
                  })()}

                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-semibold">
                      {statusPresentation(latestStatus).label}
                    </p>

                    <p className="mt-1 text-xs leading-5 text-muted">
                      {statusPresentation(latestStatus).description}
                    </p>

                    <div className="mt-3 grid gap-2 text-xs sm:grid-cols-2">
                      <p>
                        <span className="text-muted">Document: </span>
                        <span className="font-medium">
                          {latestSubmission.documentType.replaceAll("_", " ")}
                        </span>
                      </p>

                      <p>
                        <span className="text-muted">Submitted: </span>
                        <span className="font-medium">
                          {formatDate(latestSubmission.submittedAt)}
                        </span>
                      </p>
                    </div>
                  </div>
                </div>
              </div>
            )}

            {isVerified ? (
              <div className="mt-5 flex items-start gap-3 rounded-2xl border border-emerald-500/20 bg-emerald-500/5 p-4">
                <CheckCircle2
                  size={19}
                  className="mt-0.5 shrink-0 text-emerald-600"
                />
                <div>
                  <p className="text-sm font-semibold text-emerald-700 dark:text-emerald-400">
                    Identity verification complete
                  </p>
                  <p className="mt-1 text-xs leading-5 text-muted">
                    Your latest KYC submission is verified. You can now proceed
                    to the account application section.
                  </p>
                </div>
              </div>
            ) : isAwaitingReview ? (
              <div className="mt-5 flex items-start gap-3 rounded-2xl border border-amber-500/20 bg-amber-500/5 p-4">
                <Clock3
                  size={19}
                  className="mt-0.5 shrink-0 text-amber-600"
                />
                <div>
                  <p className="text-sm font-semibold">
                    No further action required right now
                  </p>
                  <p className="mt-1 text-xs leading-5 text-muted">
                    Your latest submission is awaiting review. Account
                    applications will become available after KYC verification.
                  </p>
                </div>
              </div>
            ) : (
              <div className="mt-5">
                <div className="mb-5">
                  <p className="text-sm font-semibold">
                    {latestSubmission
                      ? "Submit your documents again"
                      : "Complete your identity verification"}
                  </p>

                  <p className="mt-1 text-xs leading-5 text-muted">
                    Provide a valid identity document. Accepted formats are
                    PDF, JPEG and PNG, up to 5 MB.
                  </p>
                </div>

                <form onSubmit={handleSubmit} className="space-y-4">
                  <div>
                    <label
                      htmlFor="kyc-document-type"
                      className={labelClass}
                    >
                      Identity document type
                    </label>

                    <select
                      id="kyc-document-type"
                      value={documentType}
                      onChange={(event) =>
                        setDocumentType(event.target.value as KycDocumentType)
                      }
                      className={inputClass}
                      required
                    >
                      {DOCUMENT_TYPES.map((type) => (
                        <option key={type.value} value={type.value}>
                          {type.label}
                        </option>
                      ))}
                    </select>
                  </div>

                  {/* <div className="rounded-2xl border border-accent/20 bg-accent-soft/30 p-4">
                    <p className="text-sm font-semibold">
                      Simulated identity reference
                    </p>
                    <p className="mt-1 text-xs leading-5 text-muted">
                      No government ID number is required for this project demonstration.
                      A unique simulated reference is generated automatically when you submit.
                    </p>
                  </div> */}

                  <div>
                    <label
                      htmlFor="kyc-document-file"
                      className={labelClass}
                    >
                      Upload identity document
                    </label>

                    <label
                      htmlFor="kyc-document-file"
                      className="flex cursor-pointer flex-col items-center justify-center rounded-2xl border border-dashed border-default bg-surface-secondary px-5 py-7 text-center transition hover:border-accent/60 hover:bg-accent-soft/30"
                    >
                      <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-accent-soft text-accent">
                        {file ? (
                          <FileCheck2 size={21} />
                        ) : (
                          <UploadCloud size={21} />
                        )}
                      </div>

                      <span className="mt-3 text-sm font-semibold">
                        {file ? file.name : "Choose a document"}
                      </span>

                      <span className="mt-1 text-[11px] text-muted">
                        PDF, JPG or PNG · Maximum 5 MB
                      </span>
                    </label>

                    <input
                      id="kyc-document-file"
                      type="file"
                      accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
                      onChange={handleFileChange}
                      className="sr-only"
                    />
                  </div>

                  {submitError && (
                    <p
                      role="alert"
                      className="rounded-xl border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-600"
                    >
                      {submitError}
                    </p>
                  )}

                  {successMessage && (
                    <p
                      role="status"
                      className="rounded-xl border border-emerald-500/20 bg-emerald-500/5 p-3 text-xs text-emerald-700 dark:text-emerald-400"
                    >
                      {successMessage}
                    </p>
                  )}

                  <button
                    type="submit"
                    disabled={submitting}
                    className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-5 py-3.5 text-sm font-semibold text-white transition hover:bg-[#1d3d65] disabled:cursor-not-allowed disabled:opacity-60 dark:bg-[#d2b477] dark:text-[#142b4a] dark:hover:bg-[#e4c98f]"
                  >
                    {submitting ? (
                      <>
                        <LoaderCircle size={17} className="animate-spin" />
                        Submitting documents...
                      </>
                    ) : (
                      <>
                        <FileUp size={17} />
                        Submit for verification
                      </>
                    )}
                  </button>
                </form>
              </div>
            )}
          </>
        )}
      </div>
    </section>
  );
}