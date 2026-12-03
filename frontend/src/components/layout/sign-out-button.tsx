"use client";

import { LogOut } from "lucide-react";

export function SignOutButton({
  className = "",
  compact = false,
}: {
  className?: string;
  compact?: boolean;
}) {
  return (
    <form action="/api/auth/logout" method="post">
      <button type="submit" className={className}>
        <LogOut size={16} />
        <span className={compact ? "hidden sm:inline" : ""}>Sign out</span>
      </button>
    </form>
  );
}
