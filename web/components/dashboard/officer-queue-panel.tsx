"use client";

import { useEffect, useMemo, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  ChevronRight,
  Clock,
  FileText,
  History,
  Loader2,
  RefreshCw,
  Send,
  UserCheck,
  XCircle,
} from "lucide-react";

import { useSession } from "@/components/auth/session-provider";
import { EmptyState } from "@/components/dashboard/page-header";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { Select } from "@/components/ui/select";
import { errorMessage, officerApi } from "@/lib/api/client";
import type {
  Assignee,
  OfficerAction,
  OfficerQueueItem,
  OfficerReview,
  ReasonTemplate,
  TimelineEntry,
} from "@/lib/api/types";
import {
  formatDateTime,
  stateChipClass,
  stateLabel,
  timelineTypeLabel,
} from "@/lib/applications";
import {
  confidenceClass,
  confidenceFor,
  fieldEntries,
  formatFieldLabel,
  formatFieldValue,
  slaBadgeClass,
  slaStatus,
} from "@/lib/officer";
import { cn } from "@/lib/utils";

type LoadState<T> =
  | { status: "idle" }
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; data: T };

type QueueState =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; items: OfficerQueueItem[] };

const TEXTAREA_CLASS =
  "flex min-h-[80px] w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50";

const STATE_FILTERS: { key: string; label: string }[] = [
  { key: "ALL", label: "All" },
  { key: "SUBMITTED", label: "Submitted" },
  { key: "UNDER_REVIEW", label: "Under review" },
  { key: "RESUBMITTED", label: "Resubmitted" },
];

export function OfficerQueuePanel() {
  const { hasRole } = useSession();
  const canAssign = hasRole(["DEPT_HEAD", "ADMIN"]);

  const [queueState, setQueueState] = useState<QueueState>({ status: "loading" });
  const [queueAttempt, setQueueAttempt] = useState(0);
  const [stateFilter, setStateFilter] = useState("ALL");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [selectedIds, setSelectedIds] = useState<Set<string>>(new Set());

  const [reviewState, setReviewState] = useState<LoadState<OfficerReview>>({
    status: "idle",
  });
  const [reviewTick, setReviewTick] = useState(0);
  const [selectedDocumentId, setSelectedDocumentId] = useState<string | null>(null);

  const [templates, setTemplates] = useState<ReasonTemplate[]>([]);
  const [assignees, setAssignees] = useState<Assignee[]>([]);
  const [assigneeId, setAssigneeId] = useState("");
  const [assigning, setAssigning] = useState(false);
  const [assignError, setAssignError] = useState<string | null>(null);
  const [assignNotice, setAssignNotice] = useState<string | null>(null);

  const [reasonCode, setReasonCode] = useState("");
  const [note, setNote] = useState("");
  const [acting, setActing] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [actionNotice, setActionNotice] = useState<string | null>(null);
  const [globalNotice, setGlobalNotice] = useState<string | null>(null);

  // Queue.
  useEffect(() => {
    let cancelled = false;
    setQueueState({ status: "loading" });
    officerApi
      .queue()
      .then((items) => {
        if (cancelled) {
          return;
        }
        setQueueState({ status: "ready", items });
        setSelectedId((current) =>
          current && items.some((item) => item.id === current)
            ? current
            : items[0]?.id ?? null,
        );
        setSelectedIds((current) => {
          const visible = new Set(items.map((item) => item.id));
          return new Set([...current].filter((id) => visible.has(id)));
        });
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setQueueState({ status: "error", message: errorMessage(error) });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [queueAttempt]);

  // Reason templates and assignable officers.
  useEffect(() => {
    let cancelled = false;
    officerApi
      .reasonTemplates()
      .then((value) => {
        if (!cancelled) {
          setTemplates(value);
        }
      })
      .catch(() => {
        // Templates only improve the form; free text still works.
      });
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    if (!canAssign) {
      return;
    }
    let cancelled = false;
    officerApi
      .assignees()
      .then((value) => {
        if (cancelled) {
          return;
        }
        setAssignees(value);
        setAssigneeId((current) => current || value[0]?.id || "");
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setAssignError(errorMessage(error));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [canAssign]);

  // Review of the selected application.
  useEffect(() => {
    if (!selectedId) {
      setReviewState({ status: "idle" });
      return;
    }
    let cancelled = false;
    setReviewState({ status: "loading" });
    setActionError(null);
    setActionNotice(null);
    setReasonCode("");
    setNote("");
    officerApi
      .review(selectedId)
      .then((review) => {
        if (cancelled) {
          return;
        }
        setReviewState({ status: "ready", data: review });
        setSelectedDocumentId(review.documents[0]?.id ?? null);
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setReviewState({ status: "error", message: errorMessage(error) });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [selectedId, reviewTick]);

  const items = queueState.status === "ready" ? queueState.items : [];
  const filteredItems = useMemo(
    () =>
      stateFilter === "ALL"
        ? items
        : items.filter((item) => item.state === stateFilter),
    [items, stateFilter],
  );

  function refreshQueue() {
    setQueueAttempt((value) => value + 1);
    setReviewTick((value) => value + 1);
  }

  function toggleSelected(id: string) {
    setSelectedIds((current) => {
      const next = new Set(current);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  }

  async function runAction(action: OfficerAction) {
    if (!selectedId) {
      return;
    }
    if (
      (action === "REJECT" || action === "RAISE_QUERY") &&
      !reasonCode &&
      !note.trim()
    ) {
      setActionError("Choose a reason or write a note first.");
      return;
    }
    setActing(true);
    setActionError(null);
    setActionNotice(null);
    try {
      await officerApi.act(selectedId, {
        action,
        reasonCode: reasonCode || null,
        comment: note.trim() || null,
      });
      const message =
        action === "APPROVE"
          ? "Application approved. The business now sees the approval on its tracker."
          : action === "REJECT"
            ? "Application rejected. The business now sees the decision on its tracker."
            : action === "RAISE_QUERY"
              ? "Query raised. The business now sees the reason on its tracker."
              : "Review started.";
      setActionNotice(message);
      setGlobalNotice(message);
      setReasonCode("");
      setNote("");
      refreshQueue();
    } catch (error: unknown) {
      setActionError(errorMessage(error));
    } finally {
      setActing(false);
    }
  }

  async function assignSelected() {
    if (selectedIds.size === 0) {
      setAssignError("Select at least one application.");
      return;
    }
    if (!assigneeId) {
      setAssignError("Choose an officer.");
      return;
    }
    setAssigning(true);
    setAssignError(null);
    setAssignNotice(null);
    try {
      const result = await officerApi.bulkAssign({
        applicationIds: [...selectedIds],
        officerId: assigneeId,
      });
      const message = `${result.assignedCount} application${result.assignedCount === 1 ? "" : "s"} assigned to ${result.officerName}.`;
      setAssignNotice(message);
      setGlobalNotice(message);
      setSelectedIds(new Set());
      setQueueAttempt((value) => value + 1);
    } catch (error: unknown) {
      setAssignError(errorMessage(error));
    } finally {
      setAssigning(false);
    }
  }

  const review = reviewState.status === "ready" ? reviewState.data : null;
  const selectedDocument =
    review?.documents.find((document) => document.id === selectedDocumentId) ??
    null;

  return (
    <div className="flex flex-col gap-6">
      {globalNotice ? (
        <div className="flex items-start justify-between gap-3 rounded-md border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
          <span className="flex items-start gap-2">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
            {globalNotice}
          </span>
          <button
            type="button"
            className="text-xs font-medium underline-offset-4 hover:underline"
            onClick={() => setGlobalNotice(null)}
          >
            Dismiss
          </button>
        </div>
      ) : null}

      {canAssign ? (
        <section className="rounded-lg border bg-background p-4">
          <div className="flex flex-wrap items-end gap-3">
            <div>
              <h2 className="text-sm font-semibold">Bulk assign</h2>
              <p className="text-xs text-muted-foreground">
                Select applications in the queue, then choose an officer.
              </p>
            </div>
            <div className="min-w-[220px]">
              <Label htmlFor="assign-officer">Officer</Label>
              <Select
                id="assign-officer"
                className="mt-1.5"
                value={assigneeId}
                onChange={(event) => setAssigneeId(event.target.value)}
                disabled={assignees.length === 0}
              >
                {assignees.length === 0 ? (
                  <option value="">No officers in this department</option>
                ) : null}
                {assignees.map((assignee) => (
                  <option key={assignee.id} value={assignee.id}>
                    {assignee.fullName} · {assignee.departmentLabel}
                  </option>
                ))}
              </Select>
            </div>
            <Button
              onClick={() => void assignSelected()}
              disabled={assigning || selectedIds.size === 0 || !assigneeId}
            >
              {assigning ? (
                <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
              ) : (
                <UserCheck className="mr-1.5 h-4 w-4" />
              )}
              Assign selected ({selectedIds.size})
            </Button>
            {assignNotice ? (
              <p className="flex items-center gap-1.5 text-xs text-emerald-700">
                <CheckCircle2 className="h-3.5 w-3.5" />
                {assignNotice}
              </p>
            ) : null}
            {assignError ? (
              <p role="alert" className="flex items-center gap-1.5 text-xs text-destructive">
                <AlertCircle className="h-3.5 w-3.5" />
                {assignError}
              </p>
            ) : null}
          </div>
        </section>
      ) : null}

      <div className="grid gap-6 lg:grid-cols-[330px_1fr]">
        <aside className="flex min-w-0 flex-col gap-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold">
              Assigned queue
              {queueState.status === "ready" ? (
                <span className="ml-2 rounded-full bg-muted px-2 py-0.5 text-xs font-normal text-muted-foreground">
                  {items.length}
                </span>
              ) : null}
            </h2>
            <Button
              variant="outline"
              size="sm"
              onClick={() => setQueueAttempt((value) => value + 1)}
            >
              <RefreshCw className="mr-1.5 h-3.5 w-3.5" />
              Refresh
            </Button>
          </div>

          <div className="flex flex-wrap gap-1.5">
            {STATE_FILTERS.map((filter) => (
              <button
                key={filter.key}
                type="button"
                onClick={() => setStateFilter(filter.key)}
                className={cn(
                  "rounded-full border px-2.5 py-1 text-xs",
                  stateFilter === filter.key
                    ? "border-primary bg-primary text-primary-foreground"
                    : "bg-background text-muted-foreground hover:bg-muted",
                )}
              >
                {filter.label}
              </button>
            ))}
          </div>

          {queueState.status === "loading" ? (
            <div className="flex flex-col gap-2">
              {Array.from({ length: 3 }).map((_, index) => (
                <div
                  key={index}
                  className="h-24 animate-pulse rounded-lg border bg-background"
                />
              ))}
            </div>
          ) : queueState.status === "error" ? (
            <ErrorPanel
              title="Could not load the queue"
              message={queueState.message}
              onRetry={() => setQueueAttempt((value) => value + 1)}
            />
          ) : items.length === 0 ? (
            <EmptyState
              title="No applications in your queue"
              description={
                canAssign
                  ? "Applications for your department that are waiting for review appear here."
                  : "A department head assigns applications to you. They appear here when assigned."
              }
            />
          ) : filteredItems.length === 0 ? (
            <p className="rounded-lg border border-dashed p-4 text-sm text-muted-foreground">
              No applications in this state.
            </p>
          ) : (
            <ul className="flex flex-col gap-2">
              {filteredItems.map((item) => {
                const active = item.id === selectedId;
                const checked = selectedIds.has(item.id);
                const sla = slaStatus(item);
                return (
                  <li key={item.id}>
                    <div
                      className={cn(
                        "flex items-start gap-2 rounded-lg border bg-background px-3 py-3 transition-colors",
                        active
                          ? "border-primary ring-1 ring-primary"
                          : "hover:bg-muted/40",
                      )}
                    >
                      {canAssign ? (
                        <input
                          type="checkbox"
                          aria-label={`Select ${item.title}`}
                          className="mt-1 h-4 w-4 shrink-0"
                          checked={checked}
                          onChange={() => toggleSelected(item.id)}
                        />
                      ) : null}
                      <button
                        type="button"
                        onClick={() => setSelectedId(item.id)}
                        className="min-w-0 flex-1 text-left"
                      >
                        <span className="block truncate text-sm font-medium">
                          {item.title}
                        </span>
                        <span className="mt-0.5 block truncate text-xs text-muted-foreground">
                          {item.businessName ?? "Business"}
                          {item.departmentLabel ? ` · ${item.departmentLabel}` : ""}
                        </span>
                        <span className="mt-1.5 flex flex-wrap items-center gap-1.5">
                          <StateChip state={item.state} />
                          <span
                            className={cn(
                              "inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-medium",
                              slaBadgeClass(sla.tone),
                            )}
                          >
                            <Clock className="h-3 w-3" />
                            {sla.label}
                          </span>
                          {item.documentCount > 0 ? (
                            <span className="inline-flex items-center gap-1 text-[11px] text-muted-foreground">
                              <FileText className="h-3 w-3" />
                              {item.documentCount}
                            </span>
                          ) : null}
                        </span>
                        <span className="mt-1 block truncate text-[11px] text-muted-foreground">
                          {item.assignedOfficerName
                            ? `Assigned to ${item.assignedOfficerName}`
                            : "Not assigned"}
                        </span>
                      </button>
                      <ChevronRight className="mt-1 h-4 w-4 shrink-0 text-muted-foreground" />
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
        </aside>

        <section className="flex min-w-0 flex-col gap-6">
          {!selectedId ? (
            <EmptyState
              title="Nothing selected"
              description="Choose an application from the queue to review its documents and extracted data."
            />
          ) : reviewState.status === "loading" ? (
            <div className="flex flex-col gap-4">
              <div className="h-36 animate-pulse rounded-lg border bg-background" />
              <div className="h-80 animate-pulse rounded-lg border bg-background" />
            </div>
          ) : reviewState.status === "error" ? (
            <ErrorPanel
              title="Could not load the application"
              message={reviewState.message}
              onRetry={() => setReviewTick((value) => value + 1)}
            />
          ) : review ? (
            <>
              <div className="rounded-lg border bg-background p-5">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="text-lg font-semibold">{review.application.title}</h2>
                      <StateChip state={review.application.state} />
                      <SlaBadge item={items.find((item) => item.id === review.application.id)} />
                    </div>
                    <p className="mt-1 text-sm text-muted-foreground">
                      {review.businessName ?? "Business"}
                      {review.checklistItemTitle ? ` · ${review.checklistItemTitle}` : ""}
                      {review.application.department
                        ? ` · ${departmentLabel(review)}`
                        : ""}
                    </p>
                    <p className="mt-1 text-xs text-muted-foreground">
                      Entered this state {formatDateTime(review.application.stateEnteredAt)}
                      {review.application.assignedOfficerId
                        ? ` · Assigned ${formatDateTime(review.application.assignedAt ?? null)}`
                        : " · Not assigned"}
                    </p>
                  </div>
                  <div className="grid grid-cols-2 gap-x-6 gap-y-1 text-xs">
                    <Fact label="Sector" value={review.businessSector} />
                    <Fact label="GSTIN" value={review.businessGstin} />
                    <Fact label="PAN" value={review.businessPan} />
                    <Fact label="State" value={review.businessState} />
                    <Fact label="District" value={review.businessDistrict} />
                    <Fact label="Rule" value={review.checklistItemRuleCode} />
                  </div>
                </div>

                {review.availableActions.length > 0 ? (
                  <div className="mt-5 rounded-md border bg-muted/20 p-4">
                    <h3 className="text-sm font-semibold">Decision</h3>
                    {review.availableActions.length === 1 &&
                    review.availableActions[0] === "START_REVIEW" ? (
                      <div className="mt-3 flex flex-wrap items-center gap-3">
                        <Button
                          onClick={() => void runAction("START_REVIEW")}
                          disabled={acting}
                        >
                          {acting ? (
                            <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                          ) : (
                            <Clock className="mr-1.5 h-4 w-4" />
                          )}
                          Start review
                        </Button>
                        <p className="text-xs text-muted-foreground">
                          This application is waiting. Start the review to work on it.
                        </p>
                      </div>
                    ) : (
                      <>
                        <div className="mt-3 grid gap-3 md:grid-cols-2">
                          <div>
                            <Label htmlFor="decision-reason">Reason template</Label>
                            <Select
                              id="decision-reason"
                              className="mt-1.5"
                              value={reasonCode}
                              onChange={(event) => setReasonCode(event.target.value)}
                              disabled={acting}
                            >
                              <option value="">Choose a reason (optional for approve)</option>
                              {templates.map((template) => (
                                <option key={template.code} value={template.code}>
                                  {template.label}
                                </option>
                              ))}
                            </Select>
                          </div>
                          <div>
                            <Label htmlFor="decision-note">Note</Label>
                            <textarea
                              id="decision-note"
                              className={cn(TEXTAREA_CLASS, "mt-1.5 min-h-[70px]")}
                              value={note}
                              maxLength={1000}
                              onChange={(event) => setNote(event.target.value)}
                              placeholder="Optional for approve, required for reject or query"
                              disabled={acting}
                            />
                          </div>
                        </div>
                        <div className="mt-3 flex flex-wrap items-center gap-2">
                          {review.availableActions.includes("APPROVE") ? (
                            <Button
                              onClick={() => void runAction("APPROVE")}
                              disabled={acting}
                            >
                              {acting ? (
                                <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                              ) : (
                                <CheckCircle2 className="mr-1.5 h-4 w-4" />
                              )}
                              Approve
                            </Button>
                          ) : null}
                          {review.availableActions.includes("RAISE_QUERY") ? (
                            <Button
                              variant="outline"
                              onClick={() => void runAction("RAISE_QUERY")}
                              disabled={acting}
                            >
                              <Send className="mr-1.5 h-4 w-4" />
                              Raise query
                            </Button>
                          ) : null}
                          {review.availableActions.includes("REJECT") ? (
                            <Button
                              variant="destructive"
                              onClick={() => void runAction("REJECT")}
                              disabled={acting}
                            >
                              <XCircle className="mr-1.5 h-4 w-4" />
                              Reject
                            </Button>
                          ) : null}
                        </div>
                      </>
                    )}
                    {actionNotice ? (
                      <p className="mt-3 flex items-start gap-2 text-xs text-emerald-700">
                        <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                        {actionNotice}
                      </p>
                    ) : null}
                    {actionError ? (
                      <p role="alert" className="mt-3 flex items-start gap-2 text-xs text-destructive">
                        <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                        {actionError}
                      </p>
                    ) : null}
                  </div>
                ) : (
                  <p className="mt-4 rounded-md border border-dashed p-3 text-xs text-muted-foreground">
                    No decision is available in this state. A query is with the
                    business until it resubmits.
                  </p>
                )}
              </div>

              <div className="overflow-hidden rounded-lg border bg-background">
                <div className="grid lg:grid-cols-2">
                  <div className="border-b p-5 lg:border-b-0 lg:border-r">
                    <h2 className="text-sm font-semibold">
                      Documents ({review.documents.length})
                    </h2>
                    {review.documents.length === 0 ? (
                      <p className="mt-3 text-sm text-muted-foreground">
                        No verified documents are attached to this application.
                      </p>
                    ) : (
                      <>
                        <ul className="mt-3 flex flex-col gap-1.5">
                          {review.documents.map((document) => (
                            <li key={document.id}>
                              <button
                                type="button"
                                onClick={() => setSelectedDocumentId(document.id)}
                                className={cn(
                                  "flex w-full items-center gap-2 rounded-md border px-3 py-2 text-left text-sm",
                                  document.id === selectedDocumentId
                                    ? "border-primary bg-accent/40"
                                    : "hover:bg-muted/40",
                                )}
                              >
                                <FileText className="h-4 w-4 shrink-0 text-muted-foreground" />
                                <span className="min-w-0 flex-1">
                                  <span className="block truncate font-medium">
                                    {document.filename}
                                  </span>
                                  <span className="block text-xs text-muted-foreground">
                                    {document.type} · v{document.version} ·{" "}
                                    {document.verificationStatus}
                                  </span>
                                </span>
                              </button>
                            </li>
                          ))}
                        </ul>

                        <div className="mt-4 overflow-hidden rounded-md border bg-muted/20">
                          {selectedDocument ? (
                            selectedDocument.previewUrl ? (
                              selectedDocument.mime.startsWith("image/") ? (
                                // eslint-disable-next-line @next/next/no-img-element
                                <img
                                  src={selectedDocument.previewUrl}
                                  alt={selectedDocument.filename}
                                  className="max-h-[480px] w-full object-contain"
                                />
                              ) : (
                                <iframe
                                  src={selectedDocument.previewUrl}
                                  title={selectedDocument.filename}
                                  className="h-[480px] w-full"
                                />
                              )
                            ) : (
                              <p className="p-4 text-sm text-muted-foreground">
                                Preview is not available. The stored file can still
                                be opened from the document vault.
                              </p>
                            )
                          ) : (
                            <p className="p-4 text-sm text-muted-foreground">
                              Choose a document to preview it.
                            </p>
                          )}
                        </div>
                      </>
                    )}
                  </div>

                  <div className="p-5">
                    <h2 className="text-sm font-semibold">Extracted data</h2>
                    {selectedDocument ? (
                      <SelectedDocumentFields document={selectedDocument} />
                    ) : (
                      <p className="mt-3 text-sm text-muted-foreground">
                        Choose a document to see its extracted fields.
                      </p>
                    )}
                  </div>
                </div>
              </div>

              <div className="rounded-lg border bg-background p-5">
                <div className="flex items-center gap-2">
                  <History className="h-4 w-4 text-muted-foreground" />
                  <h2 className="text-sm font-semibold">
                    Tracker timeline (visible to the business)
                  </h2>
                </div>
                {review.timeline.length === 0 ? (
                  <p className="mt-3 text-sm text-muted-foreground">
                    No timeline entries yet.
                  </p>
                ) : (
                  <ol className="mt-4 flex flex-col gap-4">
                    {review.timeline.map((entry) => (
                      <TimelineItem key={`${entry.type}-${entry.id}`} entry={entry} />
                    ))}
                  </ol>
                )}
              </div>
            </>
          ) : null}
        </section>
      </div>
    </div>
  );
}

function SelectedDocumentFields({
  document,
}: {
  document: NonNullable<OfficerReview["documents"][number]>;
}) {
  const fields = fieldEntries(document);
  return (
    <div className="mt-3">
      {fields.length === 0 ? (
        <p className="text-sm text-muted-foreground">
          No fields were extracted from this document.
        </p>
      ) : (
        <dl className="divide-y rounded-md border">
          {fields.map(({ key, value }) => {
            const confidence = confidenceFor(document, key);
            return (
              <div
                key={key}
                className="flex items-start justify-between gap-3 px-3 py-2"
              >
                <dt className="text-xs text-muted-foreground">
                  {formatFieldLabel(key)}
                </dt>
                <dd className="min-w-0 text-right text-sm">
                  <span className="block break-words">
                    {formatFieldValue(value)}
                  </span>
                  {confidence !== null ? (
                    <span
                      className={cn(
                        "text-[11px] font-medium",
                        confidenceClass(confidence),
                      )}
                    >
                      {Math.round(confidence * 100)}% confidence
                    </span>
                  ) : null}
                </dd>
              </div>
            );
          })}
        </dl>
      )}

      {document.correctedFields ? (
        <p className="mt-2 text-[11px] text-muted-foreground">
          Corrected values from the document review are shown.
        </p>
      ) : null}

      {document.verificationReasons.length > 0 ? (
        <div className="mt-4">
          <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
            Verification notes
          </p>
          <ul className="mt-1.5 list-disc space-y-1 pl-4 text-xs text-muted-foreground">
            {document.verificationReasons.map((reason) => (
              <li key={reason}>{reason}</li>
            ))}
          </ul>
        </div>
      ) : null}

      {document.reviewComment ? (
        <p className="mt-4 rounded-md border bg-muted/30 p-2.5 text-xs">
          Review comment: {document.reviewComment}
        </p>
      ) : null}
    </div>
  );
}

function TimelineItem({ entry }: { entry: TimelineEntry }) {
  const isStateChange = entry.type === "STATE_CHANGE";
  return (
    <li className="flex gap-3">
      <span
        className={cn(
          "mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full border",
          isStateChange
            ? "border-indigo-200 bg-indigo-50 text-indigo-700"
            : "border-slate-200 bg-slate-50 text-slate-700",
        )}
      >
        {isStateChange ? (
          <Clock className="h-3.5 w-3.5" />
        ) : (
          <Send className="h-3.5 w-3.5" />
        )}
      </span>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-2 text-sm">
          <span className="font-medium">{timelineTypeLabel(entry.type)}</span>
          {isStateChange ? (
            <span className="inline-flex flex-wrap items-center gap-1 text-xs text-muted-foreground">
              {entry.fromState ? (
                <>
                  <StateChip state={entry.fromState} />
                  <span>→</span>
                </>
              ) : null}
              {entry.toState ? <StateChip state={entry.toState} /> : null}
            </span>
          ) : null}
        </div>
        {entry.body ? (
          <p className="mt-1 whitespace-pre-wrap text-sm">{entry.body}</p>
        ) : null}
        <p className="mt-1 text-xs text-muted-foreground">
          {entry.actorName ?? "System"} · {formatDateTime(entry.at)}
        </p>
      </div>
    </li>
  );
}

function StateChip({ state }: { state: string }) {
  return (
    <span
      className={cn(
        "inline-flex items-center whitespace-nowrap rounded-full border px-2 py-0.5 text-[11px] font-medium",
        stateChipClass(state),
      )}
    >
      {stateLabel(state)}
    </span>
  );
}

function SlaBadge({ item }: { item: OfficerQueueItem | undefined }) {
  if (!item) {
    return null;
  }
  const sla = slaStatus(item);
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-medium",
        slaBadgeClass(sla.tone),
      )}
    >
      <Clock className="h-3 w-3" />
      {sla.label}
      {item.slaDueAt ? ` · due ${formatDateTime(item.slaDueAt)}` : ""}
    </span>
  );
}

function Fact({ label, value }: { label: string; value: string | null }) {
  return (
    <div>
      <dt className="text-[11px] uppercase tracking-wide text-muted-foreground">
        {label}
      </dt>
      <dd className="text-xs">{value ?? "—"}</dd>
    </div>
  );
}

function departmentLabel(review: OfficerReview): string {
  const code = review.application.department;
  if (!code) {
    return "No department";
  }
  return code
    .toLowerCase()
    .split("_")
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(" ");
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
      className="rounded-lg border border-destructive/30 bg-background p-6 text-center"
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
