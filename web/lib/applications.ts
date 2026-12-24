const STATE_LABELS: Record<string, string> = {
  DRAFT: "Draft",
  SUBMITTED: "Submitted",
  UNDER_REVIEW: "Under review",
  QUERY_RAISED: "Query raised",
  RESUBMITTED: "Resubmitted",
  APPROVED: "Approved",
  REJECTED: "Rejected",
};

export function stateLabel(state: string): string {
  return (
    STATE_LABELS[state] ??
    state
      .toLowerCase()
      .split("_")
      .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
      .join(" ")
  );
}

export function stateChipClass(state: string): string {
  switch (state) {
    case "DRAFT":
      return "border-slate-200 bg-slate-50 text-slate-700";
    case "SUBMITTED":
    case "RESUBMITTED":
      return "border-amber-200 bg-amber-50 text-amber-800";
    case "UNDER_REVIEW":
      return "border-indigo-200 bg-indigo-50 text-indigo-700";
    case "QUERY_RAISED":
      return "border-red-200 bg-red-50 text-red-700";
    case "APPROVED":
      return "border-emerald-200 bg-emerald-50 text-emerald-700";
    case "REJECTED":
      return "border-destructive/30 bg-red-50 text-destructive";
    default:
      return "border-border bg-muted text-muted-foreground";
  }
}

const dateTimeFormat = new Intl.DateTimeFormat("en-GB", {
  day: "2-digit",
  month: "short",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
});

export function formatDateTime(value: string | null): string {
  if (!value) {
    return "—";
  }
  return dateTimeFormat.format(new Date(value));
}

export function timelineTypeLabel(type: string): string {
  switch (type) {
    case "STATE_CHANGE":
      return "State change";
    case "COMMENT":
      return "Comment";
    case "QUERY_RESPONSE":
      return "Query response";
    default:
      return type;
  }
}

export function canSubmitState(state: string): boolean {
  return state === "DRAFT" || state === "QUERY_RAISED";
}

export function submitButtonLabel(state: string): string {
  return state === "QUERY_RAISED" ? "Resubmit application" : "Submit application";
}
