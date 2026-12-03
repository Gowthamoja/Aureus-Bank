import { Suspense } from "react";
import { connection } from "next/server";
import { auth } from "@/auth";
import { redirect } from "next/navigation";

import { PublicHome } from "@/components/home/public-home";
import { AdminDashboard } from "@/components/admin/admin-dashboard";
import { CustomerPortal } from "@/components/customer/customer-portal";
import { BankStaffDashboard } from "@/components/employees/bank-staff/bank-staff-dashboard";
import { KycReviewerDashboard } from "@/components/employees/kyc-reviewer/kyc-reviewer-dashboard";
import { ComplianceOfficerDashboard } from "@/components/employees/compliance-officer/compliance-officer-dashboard";
import { PrincipalOfficerDashboard } from "@/components/employees/principal-officer/principal-officer-dashboard";

type HomeSearchParams = Promise<{
  [key: string]: string | string[] | undefined;
  section?: string | string[];
  operation?: string | string[];
  loanId?: string | string[];
}>;

function HomeFallback() {
  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-5">
      <p className="text-sm text-muted">Loading Aureus Bank...</p>
    </main>
  );
}

export default function HomePage({
  searchParams,
}: {
  searchParams: HomeSearchParams;
}) {
  return (
    <Suspense fallback={<HomeFallback />}>
      <HomeContent searchParams={searchParams} />
    </Suspense>
  );
}

async function HomeContent({
  searchParams,
}: {
  searchParams: HomeSearchParams;
}) {
  await connection();

  const [session, params] = await Promise.all([auth(), searchParams]);

  if (!session?.user || session.reauthenticationRequired) {
    return <PublicHome />;
  }

  if (session.profileCheckError) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-background px-5">
        <div className="surface max-w-md rounded-2xl p-8 text-center">
          <h1 className="text-xl font-semibold">Unable to verify your account</h1>
          <p className="mt-3 text-sm leading-6 text-muted">
            We could not retrieve your banking profile. Please try again shortly.
          </p>
        </div>
      </main>
    );
  }

  const role = session.user.role;

  if (role === "CUSTOMER") {
    if (session.user.profileCompleted !== true) {
      redirect("/complete-profile");
    }

    const initialSection = Array.isArray(params.section) ? params.section[0] : params.section;
    const initialOperation = Array.isArray(params.operation) ? params.operation[0] : params.operation;
    const initialLoanId = Array.isArray(params.loanId) ? params.loanId[0] : params.loanId;

    return (
      <CustomerPortal
        firstName={session.user.firstName || "Customer"}
        lastName={session.user.lastName || ""}
        email={session.user.email || ""}
        initialSection={initialSection}
        initialOperation={initialOperation}
        initialLoanId={initialLoanId}
      />
    );
  }

  if (role === "ADMIN") {
    return <AdminDashboard />;
  }

  const firstName = session.user.firstName || "Employee";
  const lastName = session.user.lastName || "";

  if (role === "BANK_STAFF") {
    return <BankStaffDashboard firstName={firstName} lastName={lastName} />;
  }

  if (role === "KYC_REVIEWER") {
    return <KycReviewerDashboard firstName={firstName} lastName={lastName} />;
  }

  if (role === "COMPLIANCE_OFFICER") {
    return <ComplianceOfficerDashboard firstName={firstName} lastName={lastName} />;
  }

  if (role === "PRINCIPAL_OFFICER") {
    return <PrincipalOfficerDashboard firstName={firstName} lastName={lastName} />;
  }

  redirect("/login");
}
