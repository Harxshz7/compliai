import type {
  ChecklistItem,
  VaultDocument,
  VaultDocumentStatus,
} from "@/lib/api/types";

/** Days before expiry when a document is flagged as expiring soon. */
export const EXPIRING_DAYS = 30;

export const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;

export const ACCEPTED_MIME = [
  "application/pdf",
  "image/jpeg",
  "image/png",
] as const;

export type ExpiryFilter = "ALL" | "EXPIRED" | "EXPIRING" | "VALID" | "NONE";
export type StatusFilter = "ALL" | VaultDocumentStatus;

export const EXPIRY_FILTERS: { key: ExpiryFilter; label: string }[] = [
  { key: "ALL", label: "All expiry dates" },
  { key: "EXPIRED", label: "Expired" },
  { key: "EXPIRING", label: "Expiring within 30 days" },
  { key: "VALID", label: "Valid" },
  { key: "NONE", label: "No expiry date" },
];

export const STATUS_FILTERS: { key: StatusFilter; label: string }[] = [
  { key: "ALL", label: "All statuses" },
  { key: "ACTIVE", label: "Active" },
  { key: "SUPERSEDED", label: "Superseded" },
];

export function formatBytes(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`;
  }
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

const dateFormat = new Intl.DateTimeFormat("en-GB", {
  day: "2-digit",
  month: "short",
  year: "numeric",
  timeZone: "UTC",
});

const dateTimeFormat = new Intl.DateTimeFormat("en-GB", {
  day: "2-digit",
  month: "short",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
});

export function formatDate(value: string | null): string {
  if (!value) {
    return "—";
  }
  const iso = value.length === 10 ? `${value}T00:00:00Z` : value;
  return dateFormat.format(new Date(iso));
}

export function formatDateTime(value: string): string {
  return dateTimeFormat.format(new Date(value));
}

/** Whole days from today (UTC date) to the expiry date. Negative means expired. */
export function daysUntilExpiry(expiryDate: string): number {
  const expiry = Date.parse(`${expiryDate}T00:00:00Z`);
  const now = new Date();
  const today = Date.UTC(
    now.getUTCFullYear(),
    now.getUTCMonth(),
    now.getUTCDate(),
  );
  return Math.round((expiry - today) / 86_400_000);
}

export type ExpiryState = "EXPIRED" | "EXPIRING" | "VALID" | "NONE";

export function expiryState(doc: VaultDocument): ExpiryState {
  if (!doc.expiryDate) {
    return "NONE";
  }
  const days = daysUntilExpiry(doc.expiryDate);
  if (days < 0) {
    return "EXPIRED";
  }
  if (days <= EXPIRING_DAYS) {
    return "EXPIRING";
  }
  return "VALID";
}

export function expiryLabel(doc: VaultDocument): string {
  if (!doc.expiryDate) {
    return "No expiry date";
  }
  const days = daysUntilExpiry(doc.expiryDate);
  if (days < 0) {
    return `Expired ${formatDate(doc.expiryDate)}`;
  }
  if (days === 0) {
    return `Expires today`;
  }
  if (days <= EXPIRING_DAYS) {
    return `Expires in ${days} day${days === 1 ? "" : "s"}`;
  }
  return `Valid until ${formatDate(doc.expiryDate)}`;
}

export function matchesExpiryFilter(
  doc: VaultDocument,
  filter: ExpiryFilter,
): boolean {
  if (filter === "ALL") {
    return true;
  }
  return expiryState(doc) === filter;
}

export function matchesStatusFilter(
  doc: VaultDocument,
  filter: StatusFilter,
): boolean {
  return filter === "ALL" || doc.status === filter;
}

export function isImageMime(mime: string): boolean {
  return mime === "image/jpeg" || mime === "image/png";
}

export function isPdfMime(mime: string): boolean {
  return mime === "application/pdf";
}

export function fileKindLabel(mime: string): string {
  if (isPdfMime(mime)) {
    return "PDF";
  }
  if (mime === "image/jpeg") {
    return "JPG";
  }
  if (mime === "image/png") {
    return "PNG";
  }
  return mime;
}

export type LinkedItemInfo = {
  item: ChecklistItem;
  businessId: string;
  businessName: string;
};

/** Index checklist items by id so a document can show its linked item name. */
export function indexChecklistItems(
  businesses: { id: string; name: string }[],
  checklists: { businessId: string; items: ChecklistItem[] }[],
): Map<string, LinkedItemInfo> {
  const names = new Map(businesses.map((b) => [b.id, b.name]));
  const map = new Map<string, LinkedItemInfo>();
  for (const checklist of checklists) {
    const businessName = names.get(checklist.businessId) ?? "Business";
    for (const item of checklist.items) {
      map.set(item.id, {
        item,
        businessId: checklist.businessId,
        businessName,
      });
    }
  }
  return map;
}

export function linkedItemLabel(info: LinkedItemInfo): string {
  return info.item.title ?? info.item.ruleCode ?? "Checklist item";
}
