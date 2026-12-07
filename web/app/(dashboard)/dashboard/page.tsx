"use client";

import { Building2, ShieldCheck, UserRound } from "lucide-react";

import { useSession } from "@/components/auth/session-provider";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { roleLabel, visibleNavItems } from "@/lib/navigation";

export default function DashboardPage() {
  const { user } = useSession();

  if (!user) {
    return <div className="h-64 animate-pulse rounded-lg border bg-background" />;
  }

  const sections = visibleNavItems(user.roles).filter(
    (item) => item.href !== "/dashboard",
  );
  const firstName = user.fullName.split(" ")[0] ?? user.fullName;

  return (
    <div className="mx-auto flex max-w-5xl flex-col gap-8">
      <header>
        <p className="text-xs font-medium uppercase tracking-widest text-muted-foreground">
          Overview
        </p>
        <h1 className="mt-1 text-2xl font-semibold tracking-tight">
          Welcome back, {firstName}
        </h1>
        <p className="mt-1 text-sm text-muted-foreground">
          Signed in as {user.email}
        </p>
      </header>

      <div className="grid gap-4 sm:grid-cols-3">
        <Card>
          <CardHeader className="pb-2">
            <UserRound className="h-4 w-4 text-muted-foreground" />
            <CardDescription>Workspace</CardDescription>
          </CardHeader>
          <CardContent>
            <p className="font-mono text-sm">{user.tenantId.slice(0, 8)}</p>
            <p className="mt-1 text-xs text-muted-foreground">
              All queries are scoped to this tenant.
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <ShieldCheck className="h-4 w-4 text-muted-foreground" />
            <CardDescription>Roles</CardDescription>
          </CardHeader>
          <CardContent>
            <p className="text-sm font-medium">
              {user.roles.length
                ? user.roles.map(roleLabel).join(", ")
                : "No roles assigned"}
            </p>
            <p className="mt-1 text-xs text-muted-foreground">
              Sections you can open are chosen from these.
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <Building2 className="h-4 w-4 text-muted-foreground" />
            <CardDescription>Available sections</CardDescription>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-semibold">{sections.length}</p>
            <p className="mt-1 text-xs text-muted-foreground">
              Beyond this overview, for your role.
            </p>
          </CardContent>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="text-base">Your access</CardTitle>
          <CardDescription>
            Access tokens last 15 minutes and are refreshed automatically in the
            background.
          </CardDescription>
        </CardHeader>
        <CardContent className="flex flex-wrap gap-2">
          {user.roles.length === 0 ? (
            <span className="text-sm text-muted-foreground">
              This account has no roles. Ask an administrator for access.
            </span>
          ) : (
            user.roles.map((role) => (
              <span
                key={role}
                className="rounded-full border bg-muted px-3 py-1 text-xs font-medium"
              >
                {roleLabel(role)}
              </span>
            ))
          )}
        </CardContent>
      </Card>
    </div>
  );
}
