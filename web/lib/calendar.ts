import type { CalendarEvent, CalendarEventStatus } from "@/lib/api/types";

export const WEEKDAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];

type StatusStyle = {
  label: string;
  dot: string;
  chip: string;
};

/** Colours for each calendar status. Shared by the month and list views. */
export const STATUS_STYLES: Record<CalendarEventStatus, StatusStyle> = {
  OVERDUE: {
    label: "Overdue",
    dot: "bg-red-500",
    chip: "border-red-200 bg-red-50 text-red-700",
  },
  DUE_TODAY: {
    label: "Due today",
    dot: "bg-orange-500",
    chip: "border-orange-200 bg-orange-50 text-orange-700",
  },
  DUE_SOON: {
    label: "Due soon",
    dot: "bg-amber-500",
    chip: "border-amber-200 bg-amber-50 text-amber-800",
  },
  UPCOMING: {
    label: "Upcoming",
    dot: "bg-indigo-500",
    chip: "border-indigo-200 bg-indigo-50 text-indigo-700",
  },
  COMPLETED: {
    label: "Completed",
    dot: "bg-emerald-500",
    chip: "border-emerald-200 bg-emerald-50 text-emerald-700",
  },
};

export const STATUS_ORDER: CalendarEventStatus[] = [
  "OVERDUE",
  "DUE_TODAY",
  "DUE_SOON",
  "UPCOMING",
  "COMPLETED",
];

export function kindLabel(kind: CalendarEvent["kind"]): string {
  return kind === "DOCUMENT_EXPIRY" ? "Document renewal" : "Rule due date";
}

/** Parses a YYYY-MM-DD value at UTC midnight so the calendar day never shifts. */
export function parseDateKey(value: string): Date {
  return new Date(`${value}T00:00:00Z`);
}

export function toDateKey(date: Date): string {
  return date.toISOString().slice(0, 10);
}

export function firstOfMonth(date: Date): Date {
  return new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), 1));
}

export function addMonths(date: Date, months: number): Date {
  return new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + months, 1));
}

export function addDays(date: Date, days: number): Date {
  return new Date(date.getTime() + days * 86_400_000);
}

const monthFormat = new Intl.DateTimeFormat("en-GB", {
  month: "long",
  year: "numeric",
  timeZone: "UTC",
});

export function monthLabel(date: Date): string {
  return monthFormat.format(date);
}

const dayFormat = new Intl.DateTimeFormat("en-GB", {
  weekday: "short",
  day: "2-digit",
  month: "short",
  year: "numeric",
  timeZone: "UTC",
});

export function formatDateKey(value: string): string {
  return dayFormat.format(parseDateKey(value));
}

/** A six-week Sunday-first grid that covers the month of {@code date}. */
export function monthGrid(date: Date): Date[] {
  const first = firstOfMonth(date);
  const start = addDays(first, -first.getUTCDay());
  return Array.from({ length: 42 }, (_, index) => addDays(start, index));
}

/** Range to request for a month: the whole visible grid. */
export function monthRange(date: Date): { from: string; to: string } {
  const grid = monthGrid(date);
  return { from: toDateKey(grid[0]), to: toDateKey(grid[grid.length - 1]) };
}

export function groupByDate(events: CalendarEvent[]): [string, CalendarEvent[]][] {
  const groups = new Map<string, CalendarEvent[]>();
  for (const event of events) {
    const list = groups.get(event.date) ?? [];
    list.push(event);
    groups.set(event.date, list);
  }
  return Array.from(groups.entries()).sort(([a], [b]) => a.localeCompare(b));
}

export function dueText(event: CalendarEvent): string {
  if (event.status === "COMPLETED") {
    return "Completed";
  }
  if (event.daysUntil === 0) {
    return "Due today";
  }
  if (event.daysUntil === 1) {
    return "Due tomorrow";
  }
  if (event.daysUntil > 1) {
    return `Due in ${event.daysUntil} days`;
  }
  if (event.daysUntil === -1) {
    return "Overdue by 1 day";
  }
  return `Overdue by ${Math.abs(event.daysUntil)} days`;
}
