"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import {
  AlertCircle,
  CheckCircle2,
  ChevronRight,
  Circle,
  Clock,
  FileText,
  History,
  Loader2,
  MessageSquare,
  RefreshCw,
  Send,
  XCircle,
} from "lucide-react";

import { useSession } from "@/components/auth/session-provider";
import { EmptyState } from "@/components/dashboard/page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Select } from "@/components/ui/select";
import {
  applicationsApi,
  businessesApi,
  checklistApi,
  errorMessage,
} from "@/lib/api/client";
import type {
  Application,
  ApplicationDetail,
  Business,
  Checklist,
  TimelineEntry,
  ValidationReport,
} from "@/lib/api/types";
import {
  canSubmitState,
  formatDateTime,
  stateChipClass,
  stateLabel,
  submitButtonLabel,
  timelineTypeLabel,
} from "@/lib/applications";
import { cn } from "@/lib/utils";

type LoadState<T> =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; data: T };

type ListState =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; items: Application[] };

const TEXTAREA_CLASS =
  "flex min-h-[80px] w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50";

export function ApplicationsPanel() {
  const { hasRole } = useSession();
  const canPrepare = hasRole(["BUSINESS_OWNER", "ADMIN"]);

  const [listState, setListState] = useState<ListState>({ status: "loading" });
  const [listAttempt, setListAttempt] = useState(0);
  const [selectedAppId, setSelectedAppId] = useState<string | null>(null);
  const [refreshTick, setRefreshTick] = useState(0);

  const [detailState, setDetailState] = useState<LoadState<ApplicationDetail>>({
    status: "loading",
  });
  const [reportState, setReportState] = useState<LoadState<ValidationReport>>({
    status: "loading",
  });
  const [timelineState, setTimelineState] = useState<LoadState<TimelineEntry[]>>({
    status: "loading",
  });

  // Preparation form state.
  const [businesses, setBusinesses] = useState<Business[]>([]);
  const [selectedBusinessId, setSelectedBusinessId] = useState("");
  const [checklistState, setChecklistState] = useState<LoadState<Checklist> | null>(
    null,
  );
  const [selectedItemId, setSelectedItemId] = useState("");
  const [title, setTitle] = useState("");
  const [creating, setCreating] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);

  // Action form state.
  const [submitComment, setSubmitComment] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [commentBody, setCommentBody] = useState("");
  const [commentSending, setCommentSending] = useState(false);
  const [commentError, setCommentError] = useState<string | null>(null);
  const [responseBody, setResponseBody] = useState("");
  const [responseSending, setResponseSending] = useState(false);
  const [responseError, setResponseError] = useState<string | null>(null);

  // Load the application list.
  useEffect(() => {
    let cancelled = false;
    setListState({ status: "loading" });
    applicationsApi
      .list()
      .then((items) => {
        if (cancelled) {
          return;
        }
        setListState({ status: "ready", items });
        setSelectedAppId((current) => current ?? items[0]?.id ?? null);
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setListState({ status: "error", message: errorMessage(error) });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [listAttempt]);

  // Load businesses for the preparation form.
  useEffect(() => {
    if (!canPrepare) {
      return;
    }
    let cancelled = false;
    businessesApi
      .list()
      .then((items) => {
        if (cancelled) {
          return;
        }
        setBusinesses(items);
        setSelectedBusinessId((current) => {
          if (current && items.some((item) => item.id === current)) {
            return current;
          }
          const active = items.find((item) => item.status === "ACTIVE");
          return active?.id ?? items[0]?.id ?? "";
        });
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setCreateError(errorMessage(error));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [canPrepare]);

  // Load the checklist of the selected business.
  useEffect(() => {
    if (!canPrepare || !selectedBusinessId) {
      setChecklistState(null);
      return;
    }
    let cancelled = false;
    setChecklistState({ status: "loading" });
    setSelectedItemId("");
    checklistApi
      .get(selectedBusinessId)
      .then((checklist) => {
        if (cancelled) {
          return;
        }
        setChecklistState({ status: "ready", data: checklist });
        setSelectedItemId((current) => {
          if (current && checklist.items.some((item) => item.id === current)) {
            return current;
          }
          const withDocuments =
            checklist.items.find((item) => item.requiredDocuments.length > 0) ??
            checklist.items[0];
          return withDocuments?.id ?? "";
        });
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setChecklistState({ status: "error", message: errorMessage(error) });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [canPrepare, selectedBusinessId]);

  // Load the selected application, its validation report and its timeline.
  useEffect(() => {
    if (!selectedAppId) {
      return;
    }
    let cancelled = false;
    setDetailState({ status: "loading" });
    setReportState({ status: "loading" });
    setTimelineState({ status: "loading" });

    Promise.all([
      applicationsApi.detail(selectedAppId),
      applicationsApi.validationReport(selectedAppId),
      applicationsApi.timeline(selectedAppId),
    ])
      .then(([detail, report, timeline]) => {
        if (cancelled) {
          return;
        }
        setDetailState({ status: "ready", data: detail });
        setReportState({ status: "ready", data: report });
        setTimelineState({ status: "ready", data: timeline });
      })
      .catch((error: unknown) => {
        if (cancelled) {
          return;
        }
        const message = errorMessage(error);
        setDetailState({ status: "error", message });
        setReportState({ status: "error", message });
        setTimelineState({ status: "error", message });
      });

    return () => {
      cancelled = true;
    };
  }, [selectedAppId, refreshTick]);

  async function createDraft() {
    if (!selectedItemId) {
      setCreateError("Choose a checklist item first.");
      return;
    }
    setCreating(true);
    setCreateError(null);
    try {
      const detail = await applicationsApi.createFromChecklistItem({
        checklistItemId: selectedItemId,
        title: title.trim() ? title.trim() : undefined,
      });
      setTitle("");
      setSubmitComment("");
      setCommentBody("");
      setResponseBody("");
      setSubmitError(null);
      setCommentError(null);
      setResponseError(null);
      setSelectedAppId(detail.application.id);
      setRefreshTick((value) => value + 1);
      setListAttempt((value) => value + 1);
    } catch (error: unknown) {
      setCreateError(errorMessage(error));
    } finally {
      setCreating(false);
    }
  }

  async function submitApplication() {
    if (!selectedAppId) {
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      await applicationsApi.submit(
        selectedAppId,
        submitComment.trim() ? submitComment.trim() : undefined,
      );
      setSubmitComment("");
      setRefreshTick((value) => value + 1);
      setListAttempt((value) => value + 1);
    } catch (error: unknown) {
      setSubmitError(errorMessage(error));
    } finally {
      setSubmitting(false);
    }
  }

  async function addComment() {
    if (!selectedAppId) {
      return;
    }
    const body = commentBody.trim();
    if (!body) {
      setCommentError("Write a comment first.");
      return;
    }
    setCommentSending(true);
    setCommentError(null);
    try {
      await applicationsApi.addComment(selectedAppId, body);
      setCommentBody("");
      setRefreshTick((value) => value + 1);
    } catch (error: unknown) {
      setCommentError(errorMessage(error));
    } finally {
      setCommentSending(false);
    }
  }

  async function respondToQuery() {
    if (!selectedAppId) {
      return;
    }
    const body = responseBody.trim();
    if (!body) {
      setResponseError("Write a response first.");
      return;
    }
    setResponseSending(true);
    setResponseError(null);
    try {
      await applicationsApi.respondToQuery(selectedAppId, body);
      setResponseBody("");
      setRefreshTick((value) => value + 1);
    } catch (error: unknown) {
      setResponseError(errorMessage(error));
    } finally {
      setResponseSending(false);
    }
  }

  const applications = listState.status === "ready" ? listState.items : [];
  const checklistItems =
    checklistState?.status === "ready" ? checklistState.data.items : [];
  const selectedItem =
    checklistItems.find((item) => item.id === selectedItemId) ?? null;

  const detail = detailState.status === "ready" ? detailState.data : null;
  const report = reportState.status === "ready" ? reportState.data : null;
  const timeline = timelineState.status === "ready" ? timelineState.data : [];

  return (
    <div className="flex flex-col gap-6">
      {canPrepare ? (
        <section className="rounded-lg border bg-background p-5">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="text-sm font-semibold">Prepare an application</h2>
              <p className="mt-1 text-sm text-muted-foreground">
                Create a draft from a checklist item. Verified documents linked to
                that item are attached automatically.
              </p>
            </div>
          </div>

          {businesses.length === 0 ? (
            <div className="mt-4 rounded-md border border-dashed p-4 text-sm text-muted-foreground">
              Add a business and finish onboarding to prepare an application.{" "}
              <Link
                href="/dashboard/businesses/new"
                className="font-medium text-primary underline-offset-4 hover:underline"
              >
                Add a business
              </Link>
            </div>
          ) : (
            <>
              <div className="mt-4 grid gap-4 md:grid-cols-3">
                <div>
                  <Label htmlFor="application-business">Business</Label>
                  <Select
                    id="application-business"
                    className="mt-1.5"
                    value={selectedBusinessId}
                    onChange={(event) => {
                      setSelectedBusinessId(event.target.value);
                      setCreateError(null);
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

                <div>
                  <Label htmlFor="application-item">Checklist item</Label>
                  <Select
                    id="application-item"
                    className="mt-1.5"
                    value={selectedItemId}
                    disabled={
                      checklistState?.status !== "ready" ||
                      checklistItems.length === 0
                    }
                    onChange={(event) => {
                      setSelectedItemId(event.target.value);
                      setCreateError(null);
                    }}
                  >
                    {checklistItems.length === 0 ? (
                      <option value="">No checklist items</option>
                    ) : null}
                    {checklistItems.map((item) => (
                      <option key={item.id} value={item.id}>
                        {item.title ?? item.ruleCode ?? "Untitled item"}
                      </option>
                    ))}
                  </Select>
                  {checklistState?.status === "loading" ? (
                    <p className="mt-1 text-xs text-muted-foreground">
                      Loading checklist…
                    </p>
                  ) : null}
                  {checklistState?.status === "error" ? (
                    <p className="mt-1 text-xs text-destructive">
                      {checklistState.message}
                    </p>
                  ) : null}
                </div>

                <div>
                  <Label htmlFor="application-title">
                    Application title (optional)
                  </Label>
                  <Input
                    id="application-title"
                    className="mt-1.5"
                    value={title}
                    maxLength={200}
                    onChange={(event) => setTitle(event.target.value)}
                    placeholder={
                      selectedItem?.title ?? "Defaults to the checklist item title"
                    }
                  />
                </div>
              </div>

              {selectedItem && selectedItem.requiredDocuments.length > 0 ? (
                <p className="mt-3 text-xs text-muted-foreground">
                  Required documents: {selectedItem.requiredDocuments.join(", ")}
                </p>
              ) : null}

              <div className="mt-4 flex flex-wrap items-center gap-3">
                <Button
                  onClick={() => void createDraft()}
                  disabled={
                    creating ||
                    !selectedBusinessId ||
                    !selectedItemId ||
                    checklistState?.status !== "ready"
                  }
                >
                  {creating ? (
                    <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                  ) : (
                    <FileText className="mr-1.5 h-4 w-4" />
                  )}
                  Create draft application
                </Button>
                {createError ? (
                  <p
                    role="alert"
                    className="flex items-start gap-2 text-xs text-destructive"
                  >
                    <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                    {createError}
                  </p>
                ) : null}
              </div>
            </>
          )}
        </section>
      ) : null}

      <div className="grid gap-6 lg:grid-cols-[300px_1fr]">
        <aside className="flex flex-col gap-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold">
              Applications
              {listState.status === "ready" ? (
                <span className="ml-2 rounded-full bg-muted px-2 py-0.5 text-xs font-normal text-muted-foreground">
                  {applications.length}
                </span>
              ) : null}
            </h2>
            <Button
              variant="outline"
              size="sm"
              onClick={() => setListAttempt((value) => value + 1)}
            >
              <RefreshCw className="mr-1.5 h-3.5 w-3.5" />
              Refresh
            </Button>
          </div>

          {listState.status === "loading" ? (
            <div className="flex flex-col gap-2">
              {Array.from({ length: 3 }).map((_, index) => (
                <div
                  key={index}
                  className="h-20 animate-pulse rounded-lg border bg-background"
                />
              ))}
            </div>
          ) : listState.status === "error" ? (
            <ErrorPanel
              title="Could not load applications"
              message={listState.message}
              onRetry={() => setListAttempt((value) => value + 1)}
            />
          ) : applications.length === 0 ? (
            <EmptyState
              title="No applications yet"
              description={
                canPrepare
                  ? "Create a draft application from a checklist item above."
                  : "Applications prepared by the business will appear here."
              }
            />
          ) : (
            <ul className="flex flex-col gap-2">
              {applications.map((application) => {
                const active = application.id === selectedAppId;
                return (
                  <li key={application.id}>
                    <button
                      type="button"
                      onClick={() => {
                        setSelectedAppId(application.id);
                        setSubmitError(null);
                        setCommentError(null);
                        setResponseError(null);
                      }}
                      className={cn(
                        "flex w-full items-start gap-3 rounded-lg border bg-background px-3 py-3 text-left transition-colors",
                        active
                          ? "border-primary ring-1 ring-primary"
                          : "hover:bg-muted/40",
                      )}
                    >
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm font-medium">
                          {application.title}
                        </span>
                        <span className="mt-1 flex flex-wrap items-center gap-2">
                          <StateChip state={application.state} />
                          {application.slaOverdue ? (
                            <span className="inline-flex items-center gap-1 text-[11px] text-destructive">
                              <Clock className="h-3 w-3" />
                              SLA overdue
                            </span>
                          ) : null}
                        </span>
                        <span className="mt-1 block text-xs text-muted-foreground">
                          Updated {formatDateTime(application.updatedAt)}
                        </span>
                      </span>
                      <ChevronRight className="mt-1 h-4 w-4 shrink-0 text-muted-foreground" />
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </aside>

        <section className="flex min-w-0 flex-col gap-6">
          {!selectedAppId ? (
            <EmptyState
              title="Nothing selected"
              description="Choose an application from the list to see its validation report and tracker timeline."
            />
          ) : detailState.status === "loading" ? (
            <div className="flex flex-col gap-4">
              <div className="h-32 animate-pulse rounded-lg border bg-background" />
              <div className="h-56 animate-pulse rounded-lg border bg-background" />
              <div className="h-56 animate-pulse rounded-lg border bg-background" />
            </div>
          ) : detailState.status === "error" ? (
            <ErrorPanel
              title="Could not load the application"
              message={detailState.message}
              onRetry={() => setRefreshTick((value) => value + 1)}
            />
          ) : detail ? (
            <>
              <div className="rounded-lg border bg-background p-5">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <h2 className="text-lg font-semibold">{detail.application.title}</h2>
                      <StateChip state={detail.application.state} />
                      {detail.application.slaOverdue ? (
                        <span className="inline-flex items-center gap-1 text-xs text-destructive">
                          <Clock className="h-3.5 w-3.5" />
                          SLA overdue
                        </span>
                      ) : null}
                    </div>
                    <p className="mt-1 text-sm text-muted-foreground">
                      {detail.businessName ?? "Business"}
                      {detail.checklistItemTitle
                        ? ` · ${detail.checklistItemTitle}`
                        : ""}
                    </p>
                    <p className="mt-1 text-xs text-muted-foreground">
                      State entered {formatDateTime(detail.application.stateEnteredAt)}
                      {detail.application.slaDueAt
                        ? ` · SLA due ${formatDateTime(detail.application.slaDueAt)}`
                        : ""}
                    </p>
                  </div>
                </div>

                {canPrepare && canSubmitState(detail.application.state) ? (
                  <div className="mt-5 rounded-md border bg-muted/20 p-4">
                    <Label htmlFor="submit-comment">
                      {submitButtonLabel(detail.application.state)} — note (optional)
                    </Label>
                    <textarea
                      id="submit-comment"
                      className={cn(TEXTAREA_CLASS, "mt-1.5")}
                      value={submitComment}
                      maxLength={1000}
                      onChange={(event) => setSubmitComment(event.target.value)}
                      placeholder="Add a note for the reviewer"
                      disabled={submitting}
                    />
                    <div className="mt-3 flex flex-wrap items-center gap-3">
                      <Button
                        onClick={() => void submitApplication()}
                        disabled={
                          submitting ||
                          reportState.status !== "ready" ||
                          !report?.canSubmit
                        }
                      >
                        {submitting ? (
                          <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                        ) : (
                          <Send className="mr-1.5 h-4 w-4" />
                        )}
                        {submitButtonLabel(detail.application.state)}
                      </Button>
                      {reportState.status === "ready" && !report?.canSubmit ? (
                        <p className="text-xs text-muted-foreground">
                          Fix the failed checks in the validation report first.
                        </p>
                      ) : null}
                      {submitError ? (
                        <p
                          role="alert"
                          className="flex items-start gap-2 text-xs text-destructive"
                        >
                          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                          {submitError}
                        </p>
                      ) : null}
                    </div>
                  </div>
                ) : null}
              </div>

              <ValidationReportSection
                reportState={reportState}
                onRefresh={() => setRefreshTick((value) => value + 1)}
              />

              <div className="rounded-lg border bg-background p-5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h2 className="text-sm font-semibold">
                    Attached verified documents
                  </h2>
                  <span className="text-xs text-muted-foreground">
                    {detail.attachedDocuments.length} attached
                  </span>
                </div>
                {detail.attachedDocuments.length === 0 ? (
                  <p className="mt-3 text-sm text-muted-foreground">
                    No verified documents are attached yet. Verify documents in the
                    document vault; they are attached when you create the
                    application or submit again.
                  </p>
                ) : (
                  <ul className="mt-3 divide-y rounded-md border">
                    {detail.attachedDocuments.map((document) => (
                      <li
                        key={document.id}
                        className="flex flex-wrap items-center justify-between gap-2 px-3 py-2.5 text-sm"
                      >
                        <span className="flex min-w-0 items-center gap-2">
                          <FileText className="h-4 w-4 shrink-0 text-muted-foreground" />
                          <span className="min-w-0">
                            <span className="block truncate font-medium">
                              {document.filename}
                            </span>
                            <span className="block text-xs text-muted-foreground">
                              {document.type} · v{document.version}
                              {document.expiryDate
                                ? ` · expires ${document.expiryDate}`
                                : ""}
                            </span>
                          </span>
                        </span>
                        <span className="inline-flex items-center gap-1 rounded-full border border-emerald-200 bg-emerald-50 px-2 py-0.5 text-[11px] font-medium text-emerald-700">
                          <CheckCircle2 className="h-3 w-3" />
                          {document.verificationStatus}
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
              </div>

              <div className="rounded-lg border bg-background p-5">
                <div className="flex items-center gap-2">
                  <History className="h-4 w-4 text-muted-foreground" />
                  <h2 className="text-sm font-semibold">Tracker timeline</h2>
                </div>

                {timelineState.status === "loading" ? (
                  <div className="mt-4 space-y-3">
                    {Array.from({ length: 3 }).map((_, index) => (
                      <div
                        key={index}
                        className="h-16 animate-pulse rounded-md bg-muted"
                      />
                    ))}
                  </div>
                ) : timelineState.status === "error" ? (
                  <p role="alert" className="mt-3 text-sm text-destructive">
                    {timelineState.message}
                  </p>
                ) : timeline.length === 0 ? (
                  <p className="mt-3 text-sm text-muted-foreground">
                    No timeline entries yet.
                  </p>
                ) : (
                  <ol className="mt-4 flex flex-col gap-4">
                    {timeline.map((entry) => (
                      <TimelineItem key={`${entry.type}-${entry.id}`} entry={entry} />
                    ))}
                  </ol>
                )}

                <div className="mt-6 border-t pt-4">
                  <Label htmlFor="application-comment">Add a comment</Label>
                  <textarea
                    id="application-comment"
                    className={cn(TEXTAREA_CLASS, "mt-1.5")}
                    value={commentBody}
                    maxLength={2000}
                    onChange={(event) => setCommentBody(event.target.value)}
                    placeholder="Share a note about this application"
                    disabled={commentSending}
                  />
                  <div className="mt-3 flex flex-wrap items-center gap-3">
                    <Button
                      variant="outline"
                      onClick={() => void addComment()}
                      disabled={commentSending || !commentBody.trim()}
                    >
                      {commentSending ? (
                        <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                      ) : (
                        <MessageSquare className="mr-1.5 h-4 w-4" />
                      )}
                      Add comment
                    </Button>
                    {commentError ? (
                      <p
                        role="alert"
                        className="flex items-start gap-2 text-xs text-destructive"
                      >
                        <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                        {commentError}
                      </p>
                    ) : null}
                  </div>
                </div>

                {canPrepare && detail.application.state === "QUERY_RAISED" ? (
                  <div className="mt-4 rounded-md border border-amber-200 bg-amber-50/60 p-4">
                    <Label htmlFor="query-response">Respond to the query</Label>
                    <p className="mt-1 text-xs text-muted-foreground">
                      A reviewer raised a query. Send your response here, then
                      resubmit the application.
                    </p>
                    <textarea
                      id="query-response"
                      className={cn(TEXTAREA_CLASS, "mt-2")}
                      value={responseBody}
                      maxLength={2000}
                      onChange={(event) => setResponseBody(event.target.value)}
                      placeholder="Explain what changed or provide the requested details"
                      disabled={responseSending}
                    />
                    <div className="mt-3 flex flex-wrap items-center gap-3">
                      <Button
                        onClick={() => void respondToQuery()}
                        disabled={responseSending || !responseBody.trim()}
                      >
                        {responseSending ? (
                          <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                        ) : (
                          <Send className="mr-1.5 h-4 w-4" />
                        )}
                        Send query response
                      </Button>
                      {responseError ? (
                        <p
                          role="alert"
                          className="flex items-start gap-2 text-xs text-destructive"
                        >
                          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                          {responseError}
                        </p>
                      ) : null}
                    </div>
                  </div>
                ) : null}
              </div>
            </>
          ) : null}
        </section>
      </div>
    </div>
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

function TimelineItem({ entry }: { entry: TimelineEntry }) {
  const isStateChange = entry.type === "STATE_CHANGE";
  const isQueryResponse = entry.type === "QUERY_RESPONSE";
  return (
    <li className="flex gap-3">
      <span
        className={cn(
          "mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full border",
          isStateChange
            ? "border-indigo-200 bg-indigo-50 text-indigo-700"
            : isQueryResponse
              ? "border-amber-200 bg-amber-50 text-amber-700"
              : "border-slate-200 bg-slate-50 text-slate-700",
        )}
      >
        {isStateChange ? (
          <Circle className="h-3 w-3" />
        ) : isQueryResponse ? (
          <Send className="h-3.5 w-3.5" />
        ) : (
          <MessageSquare className="h-3.5 w-3.5" />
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
              {entry.transition ? (
                <span className="font-mono text-[11px]">
                  {entry.transition}
                </span>
              ) : null}
            </span>
          ) : null}
        </div>
        {entry.body ? (
          <p className="mt-1 whitespace-pre-wrap text-sm text-foreground">
            {entry.body}
          </p>
        ) : null}
        <p className="mt-1 text-xs text-muted-foreground">
          {entry.actorName ?? "System"} · {formatDateTime(entry.at)}
        </p>
      </div>
    </li>
  );
}

function ValidationReportSection({
  reportState,
  onRefresh,
}: {
  reportState: LoadState<ValidationReport>;
  onRefresh: () => void;
}) {
  if (reportState.status === "loading") {
    return (
      <div className="rounded-lg border bg-background p-5">
        <div className="h-5 w-48 animate-pulse rounded bg-muted" />
        <div className="mt-4 space-y-2">
          {Array.from({ length: 4 }).map((_, index) => (
            <div key={index} className="h-10 animate-pulse rounded bg-muted" />
          ))}
        </div>
      </div>
    );
  }
  if (reportState.status === "error") {
    return (
      <ErrorPanel
        title="Could not load the validation report"
        message={reportState.message}
        onRetry={onRefresh}
      />
    );
  }

  const report = reportState.data;
  return (
    <div className="rounded-lg border bg-background p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-sm font-semibold">Pre-submit validation report</h2>
          <p className="mt-1 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
            <span
              className={cn(
                "inline-flex items-center gap-1 rounded-full border px-2 py-0.5 font-medium",
                report.ready
                  ? "border-emerald-200 bg-emerald-50 text-emerald-700"
                  : "border-red-200 bg-red-50 text-red-700",
              )}
            >
              {report.ready ? (
                <CheckCircle2 className="h-3 w-3" />
              ) : (
                <XCircle className="h-3 w-3" />
              )}
              {report.ready ? "Ready to submit" : "Not ready to submit"}
            </span>
            <span>Generated {formatDateTime(report.generatedAt)}</span>
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={onRefresh}>
          <RefreshCw className="mr-1.5 h-3.5 w-3.5" />
          Re-run validation
        </Button>
      </div>

      <ul className="mt-4 space-y-2">
        {report.checks.map((check) => (
          <li
            key={check.code}
            className="flex items-start gap-2.5 rounded-md border px-3 py-2.5 text-sm"
          >
            {check.passed ? (
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
            ) : (
              <XCircle className="mt-0.5 h-4 w-4 shrink-0 text-destructive" />
            )}
            <span className="min-w-0">
              <span className="block font-medium">{check.label}</span>
              <span
                className={cn(
                  "block text-xs",
                  check.passed ? "text-muted-foreground" : "text-destructive",
                )}
              >
                {check.message}
              </span>
            </span>
          </li>
        ))}
      </ul>

      {report.requirements.length > 0 ? (
        <div className="mt-5">
          <h3 className="text-sm font-semibold">
            Required documents by checklist item
          </h3>
          <ul className="mt-2 divide-y rounded-md border">
            {report.requirements.map((requirement) => (
              <li key={requirement.checklistItemId} className="px-3 py-2.5 text-sm">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-medium">
                    {requirement.title ??
                      requirement.ruleCode ??
                      "Checklist item"}
                  </span>
                  <span
                    className={cn(
                      "inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-medium",
                      requirement.satisfied
                        ? "border-emerald-200 bg-emerald-50 text-emerald-700"
                        : "border-red-200 bg-red-50 text-red-700",
                    )}
                  >
                    {requirement.satisfied ? (
                      <CheckCircle2 className="h-3 w-3" />
                    ) : (
                      <XCircle className="h-3 w-3" />
                    )}
                    {requirement.satisfied
                      ? "Verified document found"
                      : "Missing verified document"}
                  </span>
                </div>
                <p className="mt-1 text-xs text-muted-foreground">
                  Needs: {requirement.requiredDocuments.join(", ")}
                </p>
                {requirement.verifiedDocuments.length > 0 ? (
                  <p className="mt-1 text-xs text-muted-foreground">
                    Verified:{" "}
                    {requirement.verifiedDocuments
                      .map((document) => document.filename)
                      .join(", ")}
                  </p>
                ) : null}
              </li>
            ))}
          </ul>
        </div>
      ) : (
        <p className="mt-4 text-xs text-muted-foreground">
          No checklist items for this business require documents.
        </p>
      )}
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
