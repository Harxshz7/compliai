import type { OfficerDocument, OfficerQueueItem } from "@/lib/api/types";

export type SlaTone = "danger" | "warning" | "ok" | "none";

export type SlaStatus = {
  label: string;
  tone: SlaTone;
};

/** SLA badge for a queue item, measured from its deadline. */
export function slaStatus(item: OfficerQueueItem): SlaStatus {
  if (!item.slaDueAt) {
    return { label: "No SLA", tone: "none" };
  }
  if (item.slaOverdue) {
    return { label: "SLA overdue", tone: "danger" };
  }
  const minutes = Math.round((Date.parse(item.slaDueAt) - Date.now()) / 60_000);
  if (minutes <= 0) {
    return { label: "SLA overdue", tone: "danger" };
  }
  if (minutes < 60) {
    return { label: `Due in ${minutes}m`, tone: minutes <= 240 ? "warning" : "ok" };
  }
  const hours = Math.floor(minutes / 60);
  if (hours < 24) {
    return { label: `Due in ${hours}h`, tone: hours <= 4 ? "warning" : "ok" };
  }
  const days = Math.floor(hours / 24);
  return { label: `Due in ${days}d`, tone: "ok" };
}

export function slaBadgeClass(tone: SlaTone): string {
  switch (tone) {
    case "danger":
      return "border-destructive/30 bg-red-50 text-destructive";
    case "warning":
      return "border-amber-200 bg-amber-50 text-amber-800";
    case "ok":
      return "border-emerald-200 bg-emerald-50 text-emerald-700";
    default:
      return "border-border bg-muted text-muted-foreground";
  }
}

const ACTION_LABELS: Record<string, string> = {
  START_REVIEW: "Start review",
  APPROVE: "Approve",
  REJECT: "Reject",
  RAISE_QUERY: "Raise query",
};

export function actionLabel(action: string): string {
  return ACTION_LABELS[action] ?? action;
}

export function formatFieldLabel(key: string): string {
  return key
    .replace(/[_-]+/g, " ")
    .replace(/\b\w/g, (letter) => letter.toUpperCase());
}

export function formatFieldValue(value: unknown): string {
  if (value === null || value === undefined || value === "") {
    return "—";
  }
  if (Array.isArray(value)) {
    return value.map(String).join(", ");
  }
  if (typeof value === "object") {
    return JSON.stringify(value);
  }
  return String(value);
}

/** Corrected fields win over the extracted fields for display. */
export function fieldEntries(
  document: OfficerDocument,
): { key: string; value: unknown }[] {
  const fields = document.correctedFields ?? document.extractedFields ?? {};
  return Object.entries(fields).map(([key, value]) => ({ key, value }));
}

export function confidenceFor(
  document: OfficerDocument,
  key: string,
): number | null {
  const value = document.confidence?.[key];
  return typeof value === "number" ? value : null;
}

export function confidenceClass(value: number | null): string {
  if (value === null) {
    return "text-muted-foreground";
  }
  if (value >= 0.85) {
    return "text-emerald-700";
  }
  if (value >= 0.6) {
    return "text-amber-700";
  }
  return "text-destructive";
}
