"use client";

import { useState } from "react";
import { signIn } from "next-auth/react";
import { ArrowUpRight, LoaderCircle, ShieldCheck } from "lucide-react";

export function LoginExperience({ callbackUrl }: { callbackUrl: string }) {
  const [pending, setPending] = useState(false);

  async function continueToSignIn() {
    setPending(true);
    await signIn("keycloak", { redirectTo: callbackUrl });
  }

  return (
    <div>
      <button
        type="button"
        onClick={() => void continueToSignIn()}
        disabled={pending}
        className="auth-submit group"
      >
        {pending ? (
          <LoaderCircle size={18} className="animate-spin" />
        ) : (
          <ShieldCheck size={18} />
        )}
        <span>{pending ? "Connecting securely…" : "Continue to secure sign in"}</span>
        {!pending && <ArrowUpRight size={17} className="ml-auto transition-transform group-hover:-translate-y-0.5 group-hover:translate-x-0.5" />}
      </button>
      <p className="mt-4 text-center text-[11px] leading-5 text-muted">
        Secure authentication powered by Aureus identity services.
      </p>
    </div>
  );
}
