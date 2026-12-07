"use client";

import Link from "next/link";
import { ShieldAlert } from "lucide-react";

import { useSession } from "@/components/auth/session-provider";
import { Button } from "@/components/ui/button";
import { roleLabel } from "@/lib/navigation";

/**
 * Hides/denies a dashboard section for users whose roles are not allowed.
 * The API enforces the same rule with @PreAuthorize; this is the UI side.
 */
export function RoleGuard({
  allow,
  children,
}: {
  allow: string[];
  children: React.ReactNode;
}) {
  const { status, user, hasRole } = useSession();

  if (status === "loading" || !user) {
    return (
      <div className="h-40 animate-pulse rounded-lg border bg-background" />
    );
  }

  if (!hasRole(allow)) {
    return (
      <div className="mx-auto max-w-lg rounded-lg border border-dashed bg-background p-8 text-center">
        <ShieldAlert className="mx-auto h-6 w-6 text-muted-foreground" />
        <h2 className="mt-3 text-lg font-semibold">Restricted area</h2>
        <p className="mt-1 text-sm text-muted-foreground">
          Your role does not include access to this section.
        </p>
        <p className="mt-3 text-xs text-muted-foreground">
          Your roles:{" "}
          {user.roles.length ? user.roles.map(roleLabel).join(", ") : "none"} ·
          Required: {allow.map(roleLabel).join(" or ")}
        </p>
        <Button asChild variant="outline" className="mt-5">
          <Link href="/dashboard">Back to overview</Link>
        </Button>
      </div>
    );
  }

  return <>{children}</>;
}
