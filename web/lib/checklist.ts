import type { ChecklistItem, ChecklistItemStatus } from "@/lib/api/types";

/** Days before the due date when an open item is flagged as expiring. */
export const EXPIRING_DAYS = 7;

/** Authorities shown on the page, keyed by rule code from the rules catalogue. */
export const RULE_AUTHORITY: Record<string, string> = {
  GST_RETURNS: "GST Authority",
  TDS_RETURNS: "Income Tax Department",
  PF_REGISTRATION: "EPFO",
  ESI_REGISTRATION: "ESIC",
  FACTORY_LICENSE: "Factory Inspectorate",
  POLLUTION_CONSENT: "Pollution Control Board",
  MSME_UDYAM: "Ministry of MSME",
  FIRE_SAFETY: "Fire Department",
  COMPANIES_ANNUAL_FILING: "Ministry of Corporate Affairs",
  PROFESSIONAL_TAX: "State Professional Tax Authority",
  IMPORT_EXPORT_CODE: "DGFT",
  TRADE_LICENSE: "Municipal Corporation",
  FSSAI_LICENSE: "FSSAI",
  DRUG_LICENSE: "State Drug Controller",
};

export const OTHER_AUTHORITY = "Other authorities";

export function authorityFor(ruleCode: string | null): string {
  if (!ruleCode) {
    return OTHER_AUTHORITY;
  }
  return RULE_AUTHORITY[ruleCode] ?? OTHER_AUTHORITY;
}

const STATUS_LABELS: Record<ChecklistItemStatus, string> = {
  PENDING: "Pending",
  IN_PROGRESS: "In progress",
  SUBMITTED: "Submitted",
  APPROVED: "Approved",
  COMPLETED: "Approved",
  WAIVED: "Waived",
};

export function statusLabel(status: ChecklistItemStatus): string {
  return STATUS_LABELS[status] ?? status;
}

/** Statuses a user can choose in the detail drawer. */
export const EDITABLE_STATUSES: ChecklistItemStatus[] = [
  "PENDING",
  "IN_PROGRESS",
  "SUBMITTED",
  "APPROVED",
  "WAIVED",
];

export function isDone(status: ChecklistItemStatus): boolean {
  return status === "APPROVED" || status === "COMPLETED";
}

/** Whole days from today (UTC date) to the due date. Negative means overdue. */
export function daysUntilDue(dueDate: string): number {
  const due = Date.parse(`${dueDate}T00:00:00Z`);
  const now = new Date();
  const today = Date.UTC(
    now.getUTCFullYear(),
    now.getUTCMonth(),
    now.getUTCDate(),
  );
  return Math.round((due - today) / 86_400_000);
}

export function isExpiring(item: ChecklistItem): boolean {
  if (!item.dueDate || isDone(item.status) || item.status === "WAIVED") {
    return false;
  }
  return daysUntilDue(item.dueDate) <= EXPIRING_DAYS;
}

const dateFormat = new Intl.DateTimeFormat("en-GB", {
  day: "2-digit",
  month: "short",
  year: "numeric",
  timeZone: "UTC",
});

export function formatDate(value: string | null): string {
  if (!value) {
    return "No due date";
  }
  const date = value.length === 10 ? `${value}T00:00:00Z` : value;
  return dateFormat.format(new Date(date));
}

export function dueText(item: ChecklistItem): string {
  if (!item.dueDate) {
    return "No due date";
  }
  if (isDone(item.status) || item.status === "WAIVED") {
    return `Due ${formatDate(item.dueDate)}`;
  }
  const days = daysUntilDue(item.dueDate);
  if (days < 0) {
    return `Overdue by ${Math.abs(days)} day${Math.abs(days) === 1 ? "" : "s"}`;
  }
  if (days === 0) {
    return "Due today";
  }
  return `Due in ${days} day${days === 1 ? "" : "s"}`;
}

export type StatusChipKey =
  | "ALL"
  | "PENDING"
  | "IN_PROGRESS"
  | "SUBMITTED"
  | "APPROVED"
  | "EXPIRING"
  | "WAIVED";

export const STATUS_CHIPS: { key: StatusChipKey; label: string }[] = [
  { key: "ALL", label: "All" },
  { key: "PENDING", label: "Pending" },
  { key: "IN_PROGRESS", label: "In progress" },
  { key: "SUBMITTED", label: "Submitted" },
  { key: "APPROVED", label: "Approved" },
  { key: "EXPIRING", label: "Expiring" },
  { key: "WAIVED", label: "Waived" },
];

export function matchesChip(
  item: ChecklistItem,
  chip: StatusChipKey,
): boolean {
  switch (chip) {
    case "ALL":
      return true;
    case "PENDING":
      return item.status === "PENDING";
    case "IN_PROGRESS":
      return item.status === "IN_PROGRESS";
    case "SUBMITTED":
      return item.status === "SUBMITTED";
    case "APPROVED":
      return isDone(item.status);
    case "EXPIRING":
      return isExpiring(item);
    case "WAIVED":
      return item.status === "WAIVED";
  }
}

export type SortKey = "due_asc" | "due_desc";

export function sortByDueDate(
  items: ChecklistItem[],
  sort: SortKey,
): ChecklistItem[] {
  const direction = sort === "due_asc" ? 1 : -1;
  return [...items].sort((a, b) => {
    if (!a.dueDate && !b.dueDate) {
      return (a.title ?? "").localeCompare(b.title ?? "");
    }
    if (!a.dueDate) {
      return 1;
    }
    if (!b.dueDate) {
      return -1;
    }
    const diff = a.dueDate.localeCompare(b.dueDate) * direction;
    return diff !== 0 ? diff : (a.title ?? "").localeCompare(b.title ?? "");
  });
}

/** Approved (or legacy completed) items over all items, as a 0-100 value. */
export function progressPercent(items: ChecklistItem[]): number {
  if (items.length === 0) {
    return 0;
  }
  const done = items.filter((item) => isDone(item.status)).length;
  return Math.round((done / items.length) * 100);
}
