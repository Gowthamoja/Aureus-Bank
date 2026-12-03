
import { Suspense } from "react";
import { auth } from "@/auth";
import { AuthShell } from "@/components/auth/auth-shell";
import { connection } from "next/server";
import { headers } from "next/headers";
import { redirect } from "next/navigation";
import { CompleteProfileForm } from "@/components/profile/complete-profile-form";

export default function CompleteProfilePage() {
  return (
    <Suspense
      fallback={
        <main className="flex min-h-screen items-center justify-center bg-background px-5">
          <p className="text-sm text-muted">
            Verifying your customer profile...
          </p>
        </main>
      }
    >
      <CompleteProfileContent />
    </Suspense>
  );
}

async function CompleteProfileContent() {
  await connection();

  const requestHeaders = await headers();

  const returnPath =
    requestHeaders.get("x-aureus-path") || "/complete-profile";

  const session = await auth();

  if (!session?.user || session.reauthenticationRequired) {
    redirect(
      `/login?callbackUrl=${encodeURIComponent(returnPath)}`,
    );
  }

  if (session.profileCheckError) {
    return (
      <AuthShell
        heading="Profile verification unavailable."
        description="We couldn't verify your banking profile. Please try again shortly."
      >
        <p className="text-sm text-muted">
          Please refresh this page. If the problem continues, contact support.
        </p>
      </AuthShell>
    );
  }

  if (session.user.role !== "CUSTOMER") {
    redirect("/");
  }

  const profileCompleted =
    session.user.profileCompleted === true;

  return (
    <AuthShell
      heading={
        profileCompleted
          ? "Edit your profile."
          : "Complete your profile."
      }
      description={
        profileCompleted
          ? "Review and update your personal information."
          : "We need a few more details to finish setting up your Aureus Bank customer profile."
      }
    >
      <CompleteProfileForm
        firstName={session.user.firstName || ""}
        lastName={session.user.lastName || ""}
        email={session.user.email || ""}
        profileCompleted={profileCompleted}
      />
    </AuthShell>
  );
}
