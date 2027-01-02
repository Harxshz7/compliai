"use client";

import { AlertTriangle, Loader2, LogOut, RefreshCw } from "lucide-react";

import { useSession } from "@/components/auth/session-provider";
import { NotificationBell } from "@/components/dashboard/notification-bell";
import { MobileNav, Sidebar } from "@/components/dashboard/sidebar";
import { Button } from "@/components/ui/button";

export function DashboardShell({ children }: { children: React.ReactNode }) {
  const { status, user, error, signOut, reload } = useSession();

  if (status === "loading") {
    return <ShellSkeleton />;
  }

  if (status === "authenticated" && user) {
    return (
      <div className="flex min-h-screen bg-muted/20">
        <Sidebar user={user} />
        <div className="flex min-w-0 flex-1 flex-col">
          <header className="sticky top-0 z-10 flex h-16 items-center justify-between gap-4 border-b bg-background/95 px-4 backdrop-blur md:px-8">
            <div className="min-w-0">
              <p className="truncate text-sm font-medium">{user.fullName}</p>
              <p className="truncate text-xs text-muted-foreground">
                {user.email}
              </p>
            </div>
            <div className="flex items-center gap-2">
              <NotificationBell />
              <Button variant="outline" size="sm" onClick={() => void signOut()}>
                <LogOut className="mr-1.5 h-4 w-4" />
                Sign out
              </Button>
            </div>
          </header>
          <MobileNav user={user} />
          <main className="flex-1 px-4 py-8 md:px-8">{children}</main>
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="flex min-h-screen items-center justify-center px-4">
        <div className="w-full max-w-md rounded-lg border bg-background p-6 text-center shadow-sm">
          <AlertTriangle className="mx-auto h-6 w-6 text-destructive" />
          <h1 className="mt-3 text-lg font-semibold">
            Could not load your workspace
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">{error}</p>
          <div className="mt-5 flex justify-center gap-3">
            <Button onClick={reload}>
              <RefreshCw className="mr-1.5 h-4 w-4" />
              Try again
            </Button>
            <Button variant="outline" onClick={() => void signOut()}>
              Sign out
            </Button>
          </div>
        </div>
      </div>
    );
  }

  // Unauthenticated: the provider is redirecting to /login.
  return (
    <div className="flex min-h-screen items-center justify-center">
      <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
    </div>
  );
}

function ShellSkeleton() {
  return (
    <div className="flex min-h-screen bg-muted/20">
      <div className="hidden w-64 flex-col gap-3 border-r bg-background p-4 md:flex">
        <div className="h-8 w-32 animate-pulse rounded-md bg-muted" />
        <div className="mt-6 space-y-2">
          {Array.from({ length: 4 }).map((_, index) => (
            <div
              key={index}
              className="h-9 w-full animate-pulse rounded-md bg-muted"
            />
          ))}
        </div>
      </div>
      <div className="flex flex-1 flex-col">
        <div className="flex h-16 items-center justify-between border-b bg-background px-6">
          <div className="h-4 w-40 animate-pulse rounded bg-muted" />
          <div className="h-9 w-24 animate-pulse rounded-md bg-muted" />
        </div>
        <div className="space-y-4 p-8">
          <div className="h-7 w-64 animate-pulse rounded bg-muted" />
          <div className="grid gap-4 sm:grid-cols-3">
            {Array.from({ length: 3 }).map((_, index) => (
              <div
                key={index}
                className="h-28 animate-pulse rounded-lg border bg-background"
              />
            ))}
          </div>
          <div className="h-48 animate-pulse rounded-lg border bg-background" />
        </div>
      </div>
    </div>
  );
}
