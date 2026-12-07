"use client";

import { useEffect, useState } from "react";
import { AlertCircle, Building2, RefreshCw } from "lucide-react";

import { EmptyState } from "@/components/dashboard/page-header";
import { Button } from "@/components/ui/button";
import { businessesApi, errorMessage } from "@/lib/api/client";
import type { Business } from "@/lib/api/types";

type PanelState =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; items: Business[] };

const dateFormat = new Intl.DateTimeFormat("en-GB", {
  day: "2-digit",
  month: "short",
  year: "numeric",
});

export function BusinessesPanel() {
  const [state, setState] = useState<PanelState>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setState({ status: "loading" });

    businessesApi
      .list()
      .then((items) => {
        if (!cancelled) {
          setState({ status: "ready", items });
        }
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setState({ status: "error", message: errorMessage(error) });
        }
      });

    return () => {
      cancelled = true;
    };
  }, [attempt]);

  if (state.status === "loading") {
    return <BusinessesSkeleton />;
  }

  if (state.status === "error") {
    return (
      <div
        role="alert"
        className="rounded-lg border border-destructive/30 bg-background p-8 text-center"
      >
        <AlertCircle className="mx-auto h-5 w-5 text-destructive" />
        <p className="mt-3 text-sm font-medium">Could not load businesses</p>
        <p className="mt-1 text-sm text-muted-foreground">{state.message}</p>
        <Button
          variant="outline"
          className="mt-4"
          onClick={() => setAttempt((current) => current + 1)}
        >
          <RefreshCw className="mr-1.5 h-4 w-4" />
          Try again
        </Button>
      </div>
    );
  }

  if (state.items.length === 0) {
    return (
      <EmptyState
        title="No businesses yet"
        description="Businesses registered under this workspace will appear here."
      />
    );
  }

  return (
    <div className="overflow-hidden rounded-lg border bg-background">
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead className="bg-muted/50 text-left text-xs uppercase tracking-wide text-muted-foreground">
            <tr>
              <th scope="col" className="px-4 py-3 font-medium">Name</th>
              <th scope="col" className="px-4 py-3 font-medium">Sector</th>
              <th scope="col" className="px-4 py-3 font-medium">Employees</th>
              <th scope="col" className="px-4 py-3 font-medium">Location</th>
              <th scope="col" className="px-4 py-3 font-medium">Added</th>
            </tr>
          </thead>
          <tbody className="divide-y">
            {state.items.map((business) => (
              <tr key={business.id} className="hover:bg-muted/30">
                <td className="px-4 py-3">
                  <div className="flex items-center gap-2.5">
                    <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md bg-accent text-accent-foreground">
                      <Building2 className="h-4 w-4" />
                    </span>
                    <div className="min-w-0">
                      <p className="truncate font-medium">{business.name}</p>
                      {business.legalType ? (
                        <p className="truncate text-xs text-muted-foreground">
                          {business.legalType}
                        </p>
                      ) : null}
                    </div>
                  </div>
                </td>
                <td className="px-4 py-3 text-muted-foreground">
                  {business.sector ?? "—"}
                </td>
                <td className="px-4 py-3 text-muted-foreground">
                  {business.employeeCount ?? "—"}
                </td>
                <td className="px-4 py-3 text-muted-foreground">
                  {[business.district, business.state].filter(Boolean).join(", ") ||
                    "—"}
                </td>
                <td className="px-4 py-3 text-muted-foreground">
                  {dateFormat.format(new Date(business.createdAt))}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="border-t px-4 py-2.5 text-xs text-muted-foreground">
        {state.items.length} business{state.items.length === 1 ? "" : "es"} in
        this workspace
      </p>
    </div>
  );
}

function BusinessesSkeleton() {
  return (
    <div className="overflow-hidden rounded-lg border bg-background">
      <div className="h-10 border-b bg-muted/50" />
      <div className="divide-y">
        {Array.from({ length: 4 }).map((_, index) => (
          <div key={index} className="flex items-center gap-4 px-4 py-3">
            <div className="h-8 w-8 animate-pulse rounded-md bg-muted" />
            <div className="h-4 w-40 animate-pulse rounded bg-muted" />
            <div className="ml-auto h-4 w-24 animate-pulse rounded bg-muted" />
          </div>
        ))}
      </div>
    </div>
  );
}
