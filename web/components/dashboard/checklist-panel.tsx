"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import {
  AlertCircle,
  CalendarDays,
  CheckCircle2,
  ChevronRight,
  ClipboardList,
  Clock,
  FileText,
  Loader2,
  RefreshCw,
  Search,
  X,
} from "lucide-react";

import { EmptyState } from "@/components/dashboard/page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Select } from "@/components/ui/select";
import {
  ApiError,
  businessesApi,
  checklistApi,
  errorMessage,
} from "@/lib/api/client";
import type {
  Business,
  Checklist,
  ChecklistItem,
  ChecklistItemStatus,
} from "@/lib/api/types";
import {
  EDITABLE_STATUSES,
  STATUS_CHIPS,
  authorityFor,
  dueText,
  formatDate,
  isDone,
  isExpiring,
  matchesChip,
  progressPercent,
  sortByDueDate,
  statusLabel,
  type SortKey,
  type StatusChipKey,
} from "@/lib/checklist";
import { cn } from "@/lib/utils";

type BusinessesState =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; items: Business[] };

type ChecklistState =
  | { status: "idle" }
  | { status: "loading" }
  | { status: "error"; message: string; retryable: boolean }
  | { status: "ready"; checklist: Checklist };

export function ChecklistPanel() {
  const [businessesState, setBusinessesState] = useState<BusinessesState>({
    status: "loading",
  });
  const [businessesAttempt, setBusinessesAttempt] = useState(0);
  const [selectedBusinessId, setSelectedBusinessId] = useState<string | null>(
    null,
  );

  const [checklistState, setChecklistState] = useState<ChecklistState>({
    status: "idle",
  });
  const [checklistAttempt, setChecklistAttempt] = useState(0);

  const [chip, setChip] = useState<StatusChipKey>("ALL");
  const [query, setQuery] = useState("");
  const [authority, setAuthority] = useState("ALL");
  const [sort, setSort] = useState<SortKey>("due_asc");

  const [selectedItemId, setSelectedItemId] = useState<string | null>(null);
  const [pendingIds, setPendingIds] = useState<Set<string>>(new Set());
  const [actionError, setActionError] = useState<string | null>(null);

  // Load the businesses the user can view, then pick one.
  useEffect(() => {
    let cancelled = false;
    setBusinessesState({ status: "loading" });

    businessesApi
      .list()
      .then((items) => {
        if (cancelled) {
          return;
        }
        setBusinessesState({ status: "ready", items });
        setSelectedBusinessId((current) => {
          if (current && items.some((item) => item.id === current)) {
            return current;
          }
          const active = items.find((item) => item.status === "ACTIVE");
          return active?.id ?? items[0]?.id ?? null;
        });
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setBusinessesState({ status: "error", message: errorMessage(error) });
        }
      });

    return () => {
      cancelled = true;
    };
  }, [businessesAttempt]);

  // Load the checklist for the selected business.
  useEffect(() => {
    if (!selectedBusinessId) {
      setChecklistState({ status: "idle" });
      return;
    }
    let cancelled = false;
    setChecklistState({ status: "loading" });
    setSelectedItemId(null);
    setActionError(null);

    checklistApi
      .get(selectedBusinessId)
      .then((checklist) => {
        if (!cancelled) {
          setChecklistState({ status: "ready", checklist });
        }
      })
      .catch((error: unknown) => {
        if (cancelled) {
          return;
        }
        if (error instanceof ApiError && error.status === 404) {
          setChecklistState({
            status: "error",
            retryable: false,
            message:
              "This business has no checklist yet. Finish onboarding to generate one.",
          });
          return;
        }
        setChecklistState({
          status: "error",
          retryable: true,
          message: errorMessage(error),
        });
      });

    return () => {
      cancelled = true;
    };
  }, [selectedBusinessId, checklistAttempt]);

  // Close the detail drawer on Escape.
  useEffect(() => {
    if (!selectedItemId) {
      return;
    }
    function onKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        setSelectedItemId(null);
        setActionError(null);
      }
    }
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [selectedItemId]);

  const businesses =
    businessesState.status === "ready" ? businessesState.items : [];
  const checklist =
    checklistState.status === "ready" ? checklistState.checklist : null;
  const items = checklist?.items ?? [];

  const chipCounts = useMemo(() => {
    const counts = {} as Record<StatusChipKey, number>;
    for (const entry of STATUS_CHIPS) {
      counts[entry.key] = items.filter((item) =>
        matchesChip(item, entry.key),
      ).length;
    }
    return counts;
  }, [items]);

  const authorities = useMemo(() => {
    const unique = new Set(items.map((item) => authorityFor(item.ruleCode)));
    return Array.from(unique).sort((a, b) => a.localeCompare(b));
  }, [items]);

  const groups = useMemo(() => {
    const needle = query.trim().toLowerCase();
    const filtered = items.filter((item) => {
      if (!matchesChip(item, chip)) {
        return false;
      }
      const itemAuthority = authorityFor(item.ruleCode);
      if (authority !== "ALL" && itemAuthority !== authority) {
        return false;
      }
      if (!needle) {
        return true;
      }
      const haystack = [
        item.title ?? "",
        item.description ?? "",
        item.ruleCode ?? "",
        itemAuthority,
      ]
        .join(" ")
        .toLowerCase();
      return haystack.includes(needle);
    });

    const byAuthority = new Map<string, ChecklistItem[]>();
    for (const item of filtered) {
      const key = authorityFor(item.ruleCode);
      const list = byAuthority.get(key) ?? [];
      list.push(item);
      byAuthority.set(key, list);
    }
    return Array.from(byAuthority.entries())
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([name, groupItems]) => ({
        name,
        items: sortByDueDate(groupItems, sort),
      }));
  }, [items, chip, query, authority, sort]);

  const selectedItem =
    items.find((item) => item.id === selectedItemId) ?? null;

  async function updateStatus(itemId: string, next: ChecklistItemStatus) {
    if (pendingIds.has(itemId)) {
      return;
    }
    const previous = items.find((item) => item.id === itemId);
    if (!previous || previous.status === next) {
      return;
    }

    const nowDone = next === "APPROVED" || next === "COMPLETED";
    const wasDone = isDone(previous.status);
    const optimistic: ChecklistItem = {
      ...previous,
      status: next,
      completedAt: nowDone ? (wasDone ? previous.completedAt : new Date().toISOString()) : null,
    };

    setActionError(null);
    setPendingIds((current) => new Set(current).add(itemId));
    setChecklistState((current) =>
      current.status === "ready"
        ? {
            status: "ready",
            checklist: {
              ...current.checklist,
              items: current.checklist.items.map((item) =>
                item.id === itemId ? optimistic : item,
              ),
            },
          }
        : current,
    );

    try {
      const saved = await checklistApi.updateItem(itemId, { status: next });
      setChecklistState((current) =>
        current.status === "ready"
          ? {
              status: "ready",
              checklist: {
                ...current.checklist,
                items: current.checklist.items.map((item) =>
                  item.id === itemId ? saved : item,
                ),
              },
            }
          : current,
      );
    } catch (error: unknown) {
      setActionError(errorMessage(error));
      setChecklistState((current) =>
        current.status === "ready"
          ? {
              status: "ready",
              checklist: {
                ...current.checklist,
                items: current.checklist.items.map((item) =>
                  item.id === itemId && item.status === next ? previous : item,
                ),
              },
            }
          : current,
      );
    } finally {
      setPendingIds((current) => {
        const nextIds = new Set(current);
        nextIds.delete(itemId);
        return nextIds;
      });
    }
  }

  if (businessesState.status === "loading") {
    return <ChecklistSkeleton />;
  }

  if (businessesState.status === "error") {
    return (
      <ErrorPanel
        title="Could not load businesses"
        message={businessesState.message}
        onRetry={() => setBusinessesAttempt((value) => value + 1)}
      />
    );
  }

  if (businesses.length === 0) {
    return (
      <EmptyState
        title="No businesses yet"
        description="Add a business and finish onboarding. Its checklist is created when onboarding completes."
        action={
          <Button asChild className="mt-5">
            <Link href="/dashboard/businesses/new">
              <ClipboardList className="mr-1.5 h-4 w-4" />
              Add a business
            </Link>
          </Button>
        }
      />
    );
  }

  const completedCount = items.filter((item) => isDone(item.status)).length;
  const expiringCount = items.filter(isExpiring).length;
  const percent = progressPercent(items);
  const activeBusiness = businesses.find(
    (business) => business.id === selectedBusinessId,
  );

  return (
    <div className="flex flex-col gap-6">
      <div className="rounded-lg border bg-background p-5">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="w-full max-w-sm">
            <label
              htmlFor="checklist-business"
              className="text-xs font-medium uppercase tracking-wide text-muted-foreground"
            >
              Business
            </label>
            <Select
              id="checklist-business"
              className="mt-1.5"
              value={selectedBusinessId ?? ""}
              onChange={(event) => {
                setSelectedBusinessId(event.target.value);
                setChip("ALL");
                setQuery("");
                setAuthority("ALL");
                setSelectedItemId(null);
              }}
            >
              {businesses.map((business) => (
                <option key={business.id} value={business.id}>
                  {business.name}
                  {business.status === "DRAFT" ? " (draft)" : ""}
                </option>
              ))}
            </Select>
          </div>

          {checklistState.status === "ready" ? (
            <div className="min-w-[220px] flex-1 sm:max-w-md">
              <div className="flex items-baseline justify-between text-sm">
                <span className="font-medium">
                  {completedCount} of {items.length} approved
                </span>
                <span className="text-muted-foreground">{percent}%</span>
              </div>
              <div
                role="progressbar"
                aria-valuemin={0}
                aria-valuemax={100}
                aria-valuenow={percent}
                aria-label="Checklist progress"
                className="mt-2 h-2.5 w-full overflow-hidden rounded-full bg-muted"
              >
                <div
                  className="h-full rounded-full bg-primary transition-all duration-300"
                  style={{ width: `${percent}%` }}
                />
              </div>
              <p className="mt-1.5 text-xs text-muted-foreground">
                {expiringCount > 0
                  ? `${expiringCount} item${expiringCount === 1 ? "" : "s"} expiring within 7 days`
                  : activeBusiness
                    ? `Checklist for ${activeBusiness.name}`
                    : "No items expiring soon"}
              </p>
            </div>
          ) : null}
        </div>
      </div>

      {checklistState.status === "idle" ||
      checklistState.status === "loading" ? (
        <ListSkeleton />
      ) : checklistState.status === "error" ? (
        <ErrorPanel
          title="Could not load the checklist"
          message={checklistState.message}
          onRetry={
            checklistState.retryable
              ? () => setChecklistAttempt((value) => value + 1)
              : undefined
          }
        />
      ) : items.length === 0 ? (
        <EmptyState
          title="Checklist is empty"
          description="No rules matched this business profile, so there are no items to track."
        />
      ) : (
        <>
          <div className="flex flex-col gap-3">
            <div className="flex flex-wrap gap-2">
              {STATUS_CHIPS.map((entry) => {
                const active = chip === entry.key;
                return (
                  <button
                    key={entry.key}
                    type="button"
                    aria-pressed={active}
                    onClick={() => setChip(entry.key)}
                    className={cn(
                      "inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-medium transition-colors",
                      active
                        ? "border-primary bg-primary text-primary-foreground"
                        : "bg-background text-muted-foreground hover:bg-muted hover:text-foreground",
                    )}
                  >
                    {entry.label}
                    <span
                      className={cn(
                        "rounded-full px-1.5 py-0.5 text-[10px] leading-none",
                        active ? "bg-primary-foreground/20" : "bg-muted",
                      )}
                    >
                      {chipCounts[entry.key]}
                    </span>
                  </button>
                );
              })}
            </div>

            <div className="flex flex-wrap items-center gap-3">
              <div className="relative min-w-[200px] flex-1">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                  placeholder="Search items or authorities"
                  aria-label="Search checklist"
                  className="pl-9"
                />
              </div>
              <div className="w-full sm:w-52">
                <Select
                  value={authority}
                  onChange={(event) => setAuthority(event.target.value)}
                  aria-label="Filter by authority"
                >
                  <option value="ALL">All authorities</option>
                  {authorities.map((name) => (
                    <option key={name} value={name}>
                      {name}
                    </option>
                  ))}
                </Select>
              </div>
              <div className="w-full sm:w-52">
                <Select
                  value={sort}
                  onChange={(event) => setSort(event.target.value as SortKey)}
                  aria-label="Sort by due date"
                >
                  <option value="due_asc">Due date: soonest first</option>
                  <option value="due_desc">Due date: latest first</option>
                </Select>
              </div>
            </div>
          </div>

          {groups.length === 0 ? (
            <EmptyState
              title="No items match these filters"
              description="Change the status chip, authority or search text to see more items."
              action={
                <Button
                  variant="outline"
                  className="mt-4"
                  onClick={() => {
                    setChip("ALL");
                    setAuthority("ALL");
                    setQuery("");
                  }}
                >
                  Clear filters
                </Button>
              }
            />
          ) : (
            <div className="flex flex-col gap-5">
              {groups.map((group) => (
                <section
                  key={group.name}
                  aria-label={group.name}
                  className="overflow-hidden rounded-lg border bg-background"
                >
                  <header className="flex items-center justify-between gap-3 border-b bg-muted/40 px-4 py-3">
                    <h2 className="text-sm font-semibold">{group.name}</h2>
                    <span className="rounded-full bg-background px-2 py-0.5 text-xs text-muted-foreground">
                      {group.items.length} item
                      {group.items.length === 1 ? "" : "s"}
                    </span>
                  </header>
                  <ul className="divide-y">
                    {group.items.map((item) => (
                      <li key={item.id}>
                        <button
                          type="button"
                          onClick={() => {
                            setActionError(null);
                            setSelectedItemId(item.id);
                          }}
                          className="flex w-full items-center gap-3 px-4 py-3 text-left transition-colors hover:bg-muted/30"
                        >
                          <span className="min-w-0 flex-1">
                            <span className="flex flex-wrap items-center gap-2">
                              <span className="truncate text-sm font-medium">
                                {item.title ?? item.ruleCode ?? "Untitled item"}
                              </span>
                              <StatusChip status={item.status} />
                              {isExpiring(item) ? (
                                <StatusChip status="EXPIRING" />
                              ) : null}
                            </span>
                            <span className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                              <span className="inline-flex items-center gap-1">
                                <CalendarDays className="h-3.5 w-3.5" />
                                {dueText(item)}
                              </span>
                              <span className="inline-flex items-center gap-1">
                                <FileText className="h-3.5 w-3.5" />
                                {item.requiredDocuments.length} document
                                {item.requiredDocuments.length === 1 ? "" : "s"}
                              </span>
                              {item.ruleCode ? (
                                <span className="font-mono">{item.ruleCode}</span>
                              ) : null}
                            </span>
                          </span>
                          <ChevronRight className="h-4 w-4 shrink-0 text-muted-foreground" />
                        </button>
                      </li>
                    ))}
                  </ul>
                </section>
              ))}
            </div>
          )}
        </>
      )}

      {selectedItem ? (
        <ItemDrawer
          item={selectedItem}
          saving={pendingIds.has(selectedItem.id)}
          error={actionError}
          onClose={() => {
            setSelectedItemId(null);
            setActionError(null);
          }}
          onStatusChange={(status) => void updateStatus(selectedItem.id, status)}
        />
      ) : null}
    </div>
  );
}

function StatusChip({ status }: { status: ChecklistItemStatus | "EXPIRING" }) {
  const label = status === "EXPIRING" ? "Expiring" : statusLabel(status);
  const styles: Record<string, string> = {
    PENDING: "border-slate-200 bg-slate-50 text-slate-700",
    IN_PROGRESS: "border-indigo-200 bg-indigo-50 text-indigo-700",
    SUBMITTED: "border-amber-200 bg-amber-50 text-amber-800",
    APPROVED: "border-emerald-200 bg-emerald-50 text-emerald-700",
    COMPLETED: "border-emerald-200 bg-emerald-50 text-emerald-700",
    WAIVED: "border-border bg-muted text-muted-foreground",
    EXPIRING: "border-red-200 bg-red-50 text-red-700",
  };
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1 whitespace-nowrap rounded-full border px-2 py-0.5 text-[11px] font-medium",
        styles[status] ?? styles.WAIVED,
      )}
    >
      {status === "EXPIRING" ? (
        <Clock className="h-3 w-3" />
      ) : status === "APPROVED" || status === "COMPLETED" ? (
        <CheckCircle2 className="h-3 w-3" />
      ) : null}
      {label}
    </span>
  );
}

function ItemDrawer({
  item,
  saving,
  error,
  onClose,
  onStatusChange,
}: {
  item: ChecklistItem;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onStatusChange: (status: ChecklistItemStatus) => void;
}) {
  const authority = authorityFor(item.ruleCode);
  const expiring = isExpiring(item);

  return (
    <div className="fixed inset-0 z-40 flex justify-end">
      <button
        type="button"
        aria-label="Close item details"
        onClick={onClose}
        className="absolute inset-0 bg-black/30 backdrop-blur-[1px]"
      />
      <aside
        role="dialog"
        aria-modal="true"
        aria-labelledby="checklist-drawer-title"
        className="relative z-50 flex h-full w-full max-w-md animate-in flex-col overflow-y-auto border-l bg-background shadow-xl slide-in-from-right duration-200"
      >
        <header className="sticky top-0 flex items-start justify-between gap-3 border-b bg-background px-5 py-4">
          <div className="min-w-0">
            <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
              {authority}
            </p>
            <h2
              id="checklist-drawer-title"
              className="mt-1 text-base font-semibold leading-snug"
            >
              {item.title ?? item.ruleCode ?? "Untitled item"}
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="rounded-md p-1 text-muted-foreground hover:bg-muted hover:text-foreground"
          >
            <X className="h-4 w-4" />
          </button>
        </header>

        <div className="flex flex-1 flex-col gap-5 px-5 py-5">
          <div className="flex flex-wrap items-center gap-2">
            <StatusChip status={item.status} />
            {expiring ? <StatusChip status="EXPIRING" /> : null}
            {item.ruleCode ? (
              <span className="font-mono text-xs text-muted-foreground">
                {item.ruleCode}
              </span>
            ) : null}
          </div>

          {item.description ? (
            <p className="text-sm leading-relaxed text-muted-foreground">
              {item.description}
            </p>
          ) : null}

          <dl className="grid grid-cols-2 gap-3 rounded-lg border bg-muted/20 p-4 text-sm">
            <div>
              <dt className="text-xs text-muted-foreground">Due date</dt>
              <dd className="mt-0.5 font-medium">{formatDate(item.dueDate)}</dd>
              <dd
                className={cn(
                  "text-xs",
                  expiring ? "text-destructive" : "text-muted-foreground",
                )}
              >
                {dueText(item)}
              </dd>
            </div>
            <div>
              <dt className="text-xs text-muted-foreground">
                {isDone(item.status) ? "Approved on" : "Updated"}
              </dt>
              <dd className="mt-0.5 font-medium">
                {formatDate(
                  isDone(item.status) && item.completedAt
                    ? item.completedAt
                    : item.updatedAt,
                )}
              </dd>
            </div>
          </dl>

          <section>
            <h3 className="text-sm font-semibold">Required documents</h3>
            {item.requiredDocuments.length === 0 ? (
              <p className="mt-2 text-sm text-muted-foreground">
                No documents are listed for this item.
              </p>
            ) : (
              <ul className="mt-2 space-y-2">
                {item.requiredDocuments.map((doc, index) => (
                  <li
                    key={`${doc}-${index}`}
                    className="flex items-start gap-2.5 rounded-md border bg-background px-3 py-2.5 text-sm"
                  >
                    <FileText className="mt-0.5 h-4 w-4 shrink-0 text-muted-foreground" />
                    <span>{doc}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section>
            <div className="flex items-center justify-between gap-2">
              <h3 className="text-sm font-semibold">Update status</h3>
              {saving ? (
                <span className="inline-flex items-center gap-1 text-xs text-muted-foreground">
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                  Saving
                </span>
              ) : null}
            </div>
            <div className="mt-2 grid grid-cols-2 gap-2">
              {EDITABLE_STATUSES.map((status) => {
                const active =
                  status === item.status ||
                  (status === "APPROVED" && item.status === "COMPLETED");
                return (
                  <button
                    key={status}
                    type="button"
                    disabled={saving}
                    aria-pressed={active}
                    onClick={() => onStatusChange(status)}
                    className={cn(
                      "rounded-md border px-3 py-2 text-sm font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-60",
                      active
                        ? "border-primary bg-primary text-primary-foreground"
                        : "bg-background hover:bg-muted",
                    )}
                  >
                    {statusLabel(status)}
                  </button>
                );
              })}
            </div>
            {error ? (
              <p
                role="alert"
                className="mt-3 flex items-start gap-2 rounded-md border border-destructive/30 bg-background px-3 py-2 text-xs text-destructive"
              >
                <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                {error}
              </p>
            ) : null}
          </section>
        </div>
      </aside>
    </div>
  );
}

function ErrorPanel({
  title,
  message,
  onRetry,
}: {
  title: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div
      role="alert"
      className="rounded-lg border border-destructive/30 bg-background p-8 text-center"
    >
      <AlertCircle className="mx-auto h-5 w-5 text-destructive" />
      <p className="mt-3 text-sm font-medium">{title}</p>
      <p className="mt-1 text-sm text-muted-foreground">{message}</p>
      {onRetry ? (
        <Button variant="outline" className="mt-4" onClick={onRetry}>
          <RefreshCw className="mr-1.5 h-4 w-4" />
          Try again
        </Button>
      ) : null}
    </div>
  );
}

function ChecklistSkeleton() {
  return (
    <div className="flex flex-col gap-6">
      <div className="h-28 animate-pulse rounded-lg border bg-background" />
      <div className="flex gap-2">
        {Array.from({ length: 5 }).map((_, index) => (
          <div
            key={index}
            className="h-8 w-24 animate-pulse rounded-full border bg-background"
          />
        ))}
      </div>
      <ListSkeleton />
    </div>
  );
}

function ListSkeleton() {
  return (
    <div className="flex flex-col gap-5">
      {Array.from({ length: 2 }).map((_, group) => (
        <div
          key={group}
          className="overflow-hidden rounded-lg border bg-background"
        >
          <div className="border-b bg-muted/40 px-4 py-3">
            <div className="h-4 w-40 animate-pulse rounded bg-muted" />
          </div>
          <div className="divide-y">
            {Array.from({ length: 2 }).map((_, row) => (
              <div key={row} className="px-4 py-4">
                <div className="h-4 w-1/2 animate-pulse rounded bg-muted" />
                <div className="mt-2 h-3 w-1/3 animate-pulse rounded bg-muted" />
              </div>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}
