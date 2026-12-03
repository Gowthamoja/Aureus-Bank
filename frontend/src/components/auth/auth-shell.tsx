
import Link from "next/link";
import { Landmark, ArrowLeft } from "lucide-react";
import type { ReactNode } from "react";
import { ThemeToggle } from "@/components/layout/theme-toggle";

interface AuthShellProps {
  children: ReactNode;
  heading: string;
  description: string;
}

export function AuthShell({
  children,
  heading,
  description,
}: AuthShellProps) {
  return (
    <main className="relative flex min-h-screen items-center justify-center overflow-hidden bg-background px-5 py-12">
      <div className="pointer-events-none absolute -right-40 -top-40 h-[450px] w-[450px] rounded-full bg-accent/10 blur-[110px]" />
      <div className="pointer-events-none absolute -bottom-40 -left-40 h-[450px] w-[450px] rounded-full bg-blue-500/5 blur-[110px]" />

      <div className="relative z-10 w-full max-w-md">
        {/* Brand and theme toggle */}
        <div className="mb-10 flex items-center justify-between">
          <Link
            href="/"
            className="inline-flex items-center gap-3"
          >
            <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-[#142b4a] text-[#F5C542]">
              <Landmark size={23} />
            </div>

            <div>
              <p className="text-lg font-bold tracking-wide">
                AUREUS<span className="text-accent">.</span>
              </p>
              <p className="text-[10px] font-semibold tracking-[0.22em] text-muted">
                DIGITAL BANKING
              </p>
            </div>
          </Link>

          <ThemeToggle />
        </div>

        <div className="surface rounded-3xl p-7 shadow-xl sm:p-9">
          <Link
            href="/"
            className="mb-7 inline-flex items-center gap-2 text-sm text-muted transition-colors hover:text-accent"
          >
            <ArrowLeft size={16} />
            Back to home
          </Link>

          <div className="mb-8">
            <div className="gold-divider mb-5" />

            <h1 className="text-3xl font-semibold tracking-tight">
              {heading}
            </h1>

            <p className="mt-3 text-sm leading-6 text-muted">
              {description}
            </p>
          </div>

          {children}
        </div>

        <p className="mt-6 text-center text-xs text-muted">
          © 2026 Aureus Bank. All rights reserved.
        </p>
      </div>
    </main>
  );
}
