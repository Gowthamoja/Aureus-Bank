
"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { LoaderCircle } from "lucide-react";
import { AuthShell } from "@/components/auth/auth-shell";
import { SetupPinForm } from "@/components/pin/setup-pin-form";

export function SetupPinGuard({ returnTo = "/" }: { returnTo?: string }) {
  const router = useRouter();

  const [checking, setChecking] = useState(true);
  const [error, setError] = useState("");
  const [resetRequired, setResetRequired] = useState(false);

  const checkStatus = useCallback(async () => {
    setChecking(true);
    setError("");

    try {
      // Ensure an expiring access token gets refreshed before the API call.
      const sessionResponse = await fetch("/api/auth/session", {
        method: "GET",
        cache: "no-store",
      });

      if (!sessionResponse.ok) {
        throw new Error(
          "Your secure session could not be verified. Please sign in again.",
        );
      }

      const response = await fetch("/api/pin/status", {
        method: "GET",
        cache: "no-store",
      });

      const result = await response.json().catch(() => null);

      if (!response.ok) {
        throw new Error(
          result?.message || "Unable to verify your T-PIN status.",
        );
      }

      if (typeof result?.configured !== "boolean") {
        throw new Error("The banking service returned an invalid PIN status.");
      }

      if (result.configured) {
        router.replace(returnTo);
        router.refresh();
        return;
      }

      setResetRequired(result.resetRequired === true);
      setChecking(false);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to verify your T-PIN status. Please try again.",
      );
      setChecking(false);
    }
  }, [router, returnTo]);

  useEffect(() => {
  void Promise.resolve().then(() => checkStatus());
}, [checkStatus]);

  if (checking) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-background px-5">
        <p className="flex items-center gap-2 text-sm text-muted">
          <LoaderCircle size={17} className="animate-spin" />
          Checking your transaction PIN status...
        </p>
      </main>
    );
  }

  if (error) {
    return (
      <AuthShell
        heading="Unable to verify your T-PIN."
        description="We couldn't confirm whether your transaction PIN is already configured."
      >
        <div className="space-y-4">
          <p className="text-sm text-muted">{error}</p>

          <button
            type="button"
            onClick={() => void checkStatus()}
            className="w-full rounded-xl bg-primary-brand px-5 py-3 text-sm font-semibold text-white transition hover:bg-primary-hover"
          >
            Try again
          </button>
        </div>
      </AuthShell>
    );
  }

  return (
    <AuthShell
      heading={resetRequired ? "Create your new transaction PIN." : "Create your transaction PIN."}
      description={resetRequired
        ? "Your previous T-PIN was reset by bank staff. Create a new six-digit PIN to restore access to PIN-protected banking operations."
        : "Set up a separate PIN to help protect your banking transactions."}
    >
      <SetupPinForm returnTo={returnTo} />
    </AuthShell>
  );
}
