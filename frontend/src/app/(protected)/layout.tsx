import { Suspense } from "react";
import { auth } from "@/auth";
import { connection } from "next/server";
import { headers } from "next/headers";
import { redirect } from "next/navigation";

export default function ProtectedLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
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
      <ProtectedContent>{children}</ProtectedContent>
    </Suspense>
  );
}

async function ProtectedContent({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  await connection();

  const requestHeaders = await headers();

  const requestedPath =
    requestHeaders.get("x-aureus-path") || "/";

  // Only allow local application paths.
  const safeReturnPath =
    requestedPath.startsWith("/") &&
    !requestedPath.startsWith("//") &&
    !requestedPath.includes("\\")
      ? requestedPath
      : "/";

  const session = await auth();

  if (!session?.user || session.reauthenticationRequired) {
    redirect(
      `/login?callbackUrl=${encodeURIComponent(safeReturnPath)}`,
    );
  }

  if (session.profileCheckError) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-background px-5">
        <div className="max-w-md rounded-2xl border border-default bg-surface p-8 text-center">
          <h1 className="text-xl font-semibold">
            Unable to verify your profile
          </h1>

          <p className="mt-3 text-sm leading-6 text-muted">
            We couldn&apos;t connect to the banking service to verify your account.
            Please try again shortly.
          </p>
        </div>
      </main>
    );
  }

  if (
    session.user.role === "CUSTOMER" &&
    session.user.profileCompleted !== true
  ) {
    redirect("/complete-profile");
  }

  return <>{children}</>;
}
