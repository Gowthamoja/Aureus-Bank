import { Suspense } from "react";
import { auth } from "@/auth";
import { connection } from "next/server";
import { redirect } from "next/navigation";
import { AuthShell } from "@/components/auth/auth-shell";
import { SetupPinGuard } from "@/components/pin/setup-pin-guard";

function getSafeReturnTo(value: string | string[] | undefined): string {
  if (typeof value !== "string" || !value.startsWith("/") || value.startsWith("//") || value.includes("\\")) {
    return "/";
  }

  try {
    const parsed = new URL(value, "https://aureus.local");
    if (parsed.origin !== "https://aureus.local" || parsed.pathname === "/setup-pin" || parsed.pathname === "/login") {
      return "/";
    }
    return `${parsed.pathname}${parsed.search}${parsed.hash}`;
  } catch {
    return "/";
  }
}

export default function SetupPinPage({
  searchParams,
}: {
  searchParams: Promise<{ callbackUrl?: string | string[] }>;
}) {
  return (
    <Suspense
      fallback={
        <main className="flex min-h-screen items-center justify-center bg-background px-5">
          <p className="text-sm text-muted">
            Verifying your secure banking session...
          </p>
        </main>
      }
    >
      <SetupPinPageContent searchParams={searchParams} />
    </Suspense>
  );
}

async function SetupPinPageContent({
  searchParams,
}: {
  searchParams: Promise<{ callbackUrl?: string | string[] }>;
}) {
  await connection();
  const params = await searchParams;
  const returnTo = getSafeReturnTo(params.callbackUrl);

  const session = await auth();

  if (!session?.user || session.reauthenticationRequired) {
    const setupUrl = `/setup-pin?callbackUrl=${encodeURIComponent(returnTo)}`;
    redirect(`/login?callbackUrl=${encodeURIComponent(setupUrl)}`);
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

  return <SetupPinGuard returnTo={returnTo} />;
}
