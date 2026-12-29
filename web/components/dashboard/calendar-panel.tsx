"use client";

import { useEffect, useMemo, useState } from "react";
import {
  AlertCircle,
  CalendarDays,
  ChevronLeft,
  ChevronRight,
  Download,
  LayoutGrid,
  List,
  Loader2,
  RefreshCw,
} from "lucide-react";

import { Button } from "@/components/ui/button";
import { remindersApi, errorMessage } from "@/lib/api/client";
import type { CalendarEvent } from "@/lib/api/types";
import {
  STATUS_ORDER,
  STATUS_STYLES,
  WEEKDAYS,
  addMonths,
  dueText,
  firstOfMonth,
  formatDateKey,
  groupByDate,
  kindLabel,
  monthGrid,
  monthLabel,
  monthRange,
  toDateKey,
} from "@/lib/calendar";
import { cn } from "@/lib/utils";

type ViewMode = "month" | "list";

type EventsState =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; events: CalendarEvent[] };

const countFormat = new Intl.NumberFormat("en-GB");

function todayKey(): string {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
  return parts;
}

export function CalendarPanel() {
  const [view, setView] = useState<ViewMode>("month");
  const [cursor, setCursor] = useState<Date>(() => firstOfMonth(new Date()));
  const [state, setState] = useState<EventsState>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [exporting, setExporting] = useState(false);
  const [exportError, setExportError] = useState<string | null>(null);

  const range = useMemo(() => monthRange(cursor), [cursor]);
  const grid = useMemo(() => monthGrid(cursor), [cursor]);
  const today = todayKey();

  useEffect(() => {
    let cancelled = false;
    setState({ status: "loading" });

    remindersApi
      .events(range.from, range.to)
      .then((events) => {
        if (!cancelled) {
          setState({ status: "ready", events });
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
  }, [range.from, range.to, attempt]);

  const events = state.status === "ready" ? state.events : [];
  const byDate = useMemo(() => {
    const map = new Map<string, CalendarEvent[]>();
    for (const event of events) {
      const list = map.get(event.date) ?? [];
      list.push(event);
      map.set(event.date, list);
    }
    return map;
  }, [events]);

  const statusCounts = useMemo(() => {
    const counts = new Map<string, number>();
    for (const event of events) {
      counts.set(event.status, (counts.get(event.status) ?? 0) + 1);
    }
    return counts;
  }, [events]);

  async function exportIcal() {
    setExporting(true);
    setExportError(null);
    try {
      const ical = await remindersApi.ical(range.from, range.to);
      const blob = new Blob([ical], { type: "text/calendar;charset=utf-8" });
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = url;
      anchor.download = "compliance-calendar.ics";
      document.body.appendChild(anchor);
      anchor.click();
      anchor.remove();
      URL.revokeObjectURL(url);
    } catch (error: unknown) {
      setExportError(errorMessage(error));
    } finally {
      setExporting(false);
    }
  }

  return (
    <div className="flex flex-col gap-5">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border bg-background p-4">
        <div className="flex items-center gap-2">
          <Button
            variant="outline"
            size="sm"
            aria-label="Previous month"
            onClick={() => setCursor((current) => addMonths(current, -1))}
          >
            <ChevronLeft className="h-4 w-4" />
          </Button>
          <h2 className="min-w-[10rem] text-center text-base font-semibold">
            {monthLabel(cursor)}
          </h2>
          <Button
            variant="outline"
            size="sm"
            aria-label="Next month"
            onClick={() => setCursor((current) => addMonths(current, 1))}
          >
            <ChevronRight className="h-4 w-4" />
          </Button>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => setCursor(firstOfMonth(new Date()))}
          >
            Today
          </Button>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div
            role="group"
            aria-label="Calendar view"
            className="inline-flex rounded-md border bg-muted/40 p-0.5"
          >
            <ViewButton
              active={view === "month"}
              label="Month"
              icon={<LayoutGrid className="h-3.5 w-3.5" />}
              onClick={() => setView("month")}
            />
            <ViewButton
              active={view === "list"}
              label="List"
              icon={<List className="h-3.5 w-3.5" />}
              onClick={() => setView("list")}
            />
          </div>
          <Button
            variant="outline"
            size="sm"
            onClick={() => setAttempt((value) => value + 1)}
          >
            <RefreshCw className="mr-1.5 h-4 w-4" />
            Refresh
          </Button>
          <Button size="sm" onClick={() => void exportIcal()} disabled={exporting}>
            {exporting ? (
              <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
            ) : (
              <Download className="mr-1.5 h-4 w-4" />
            )}
            Export iCal
          </Button>
        </div>
      </div>

      {exportError ? (
        <p
          role="alert"
          className="flex items-start gap-2 rounded-md border border-destructive/30 bg-background px-3 py-2 text-xs text-destructive"
        >
          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
          {exportError}
        </p>
      ) : null}

      <div className="flex flex-wrap items-center gap-4 rounded-lg border bg-background px-4 py-3 text-xs text-muted-foreground">
        {STATUS_ORDER.map((status) => (
          <span key={status} className="inline-flex items-center gap-1.5">
            <span
              className={cn("h-2 w-2 rounded-full", STATUS_STYLES[status].dot)}
            />
            {STATUS_STYLES[status].label}
            {statusCounts.has(status) ? (
              <span className="text-foreground">
                {countFormat.format(statusCounts.get(status) ?? 0)}
              </span>
            ) : null}
          </span>
        ))}
      </div>

      {state.status === "loading" ? (
        <CalendarSkeleton />
      ) : state.status === "error" ? (
        <div
          role="alert"
          className="rounded-lg border border-destructive/30 bg-background p-10 text-center"
        >
          <AlertCircle className="mx-auto h-5 w-5 text-destructive" />
          <p className="mt-3 text-sm font-medium">Could not load the calendar</p>
          <p className="mt-1 text-sm text-muted-foreground">{state.message}</p>
          <Button
            variant="outline"
            className="mt-4"
            onClick={() => setAttempt((value) => value + 1)}
          >
            <RefreshCw className="mr-1.5 h-4 w-4" />
            Try again
          </Button>
        </div>
      ) : view === "month" ? (
        <MonthView cursor={cursor} grid={grid} today={today} byDate={byDate} />
      ) : (
        <ListView events={events} />
      )}
    </div>
  );
}

function ViewButton({
  active,
  label,
  icon,
  onClick,
}: {
  active: boolean;
  label: string;
  icon: React.ReactNode;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      aria-pressed={active}
      onClick={onClick}
      className={cn(
        "inline-flex items-center gap-1.5 rounded px-2.5 py-1.5 text-xs font-medium transition-colors",
        active
          ? "bg-background text-foreground shadow-sm"
          : "text-muted-foreground hover:text-foreground",
      )}
    >
      {icon}
      {label}
    </button>
  );
}

function MonthView({
  cursor,
  grid,
  today,
  byDate,
}: {
  cursor: Date;
  grid: Date[];
  today: string;
  byDate: Map<string, CalendarEvent[]>;
}) {
  return (
    <div className="overflow-hidden rounded-lg border bg-background">
      <div className="grid grid-cols-7 border-b bg-muted/40 text-center text-xs font-medium uppercase tracking-wide text-muted-foreground">
        {WEEKDAYS.map((day) => (
          <div key={day} className="px-2 py-2">
            {day}
          </div>
        ))}
      </div>
      <div className="grid grid-cols-7">
        {grid.map((date) => {
          const key = toDateKey(date);
          const inMonth = date.getUTCMonth() === cursor.getUTCMonth();
          const dayEvents = byDate.get(key) ?? [];
          const visible = dayEvents.slice(0, 3);
          const hidden = dayEvents.length - visible.length;
          return (
            <div
              key={key}
              className={cn(
                "min-h-[7rem] border-b border-r p-1.5 last:border-r-0",
                !inMonth && "bg-muted/20 text-muted-foreground",
              )}
            >
              <div className="mb-1 flex items-center justify-between px-0.5">
                <span
                  className={cn(
                    "inline-flex h-6 min-w-6 items-center justify-center rounded-full px-1 text-xs",
                    key === today
                      ? "bg-primary font-semibold text-primary-foreground"
                      : inMonth
                        ? "font-medium text-foreground"
                        : "text-muted-foreground",
                  )}
                >
                  {date.getUTCDate()}
                </span>
                {dayEvents.length > 0 ? (
                  <span className="text-[10px] text-muted-foreground">
                    {dayEvents.length}
                  </span>
                ) : null}
              </div>
              <div className="flex flex-col gap-1">
                {visible.map((event) => (
                  <span
                    key={event.id}
                    title={`${event.title} — ${kindLabel(event.kind)} — ${STATUS_STYLES[event.status].label}`}
                    className={cn(
                      "flex items-center gap-1 truncate rounded border px-1.5 py-1 text-[10px] font-medium",
                      STATUS_STYLES[event.status].chip,
                    )}
                  >
                    <span
                      className={cn(
                        "h-1.5 w-1.5 shrink-0 rounded-full",
                        STATUS_STYLES[event.status].dot,
                      )}
                    />
                    <span className="truncate">{event.title}</span>
                  </span>
                ))}
                {hidden > 0 ? (
                  <span className="px-1 text-[10px] text-muted-foreground">
                    +{hidden} more
                  </span>
                ) : null}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}

function ListView({ events }: { events: CalendarEvent[] }) {
  if (events.length === 0) {
    return (
      <div className="rounded-lg border border-dashed bg-background p-10 text-center">
        <CalendarDays className="mx-auto h-5 w-5 text-muted-foreground" />
        <p className="mt-3 text-sm font-medium">No due dates this month</p>
        <p className="mx-auto mt-1 max-w-md text-sm text-muted-foreground">
          Add a business or upload a document with an expiry date. Its due dates
          and renewals will appear here.
        </p>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-5">
      {groupByDate(events).map(([date, dayEvents]) => (
        <section
          key={date}
          aria-label={formatDateKey(date)}
          className="overflow-hidden rounded-lg border bg-background"
        >
          <header className="flex items-center justify-between gap-3 border-b bg-muted/40 px-4 py-2.5">
            <h2 className="text-sm font-semibold">{formatDateKey(date)}</h2>
            <span className="rounded-full bg-background px-2 py-0.5 text-xs text-muted-foreground">
              {dayEvents.length} item{dayEvents.length === 1 ? "" : "s"}
            </span>
          </header>
          <ul className="divide-y">
            {dayEvents.map((event) => (
              <li
                key={event.id}
                className="flex flex-wrap items-center gap-x-3 gap-y-1.5 px-4 py-3"
              >
                <span
                  className={cn(
                    "inline-flex items-center gap-1.5 rounded-full border px-2 py-0.5 text-[11px] font-medium",
                    STATUS_STYLES[event.status].chip,
                  )}
                >
                  <span
                    className={cn(
                      "h-1.5 w-1.5 rounded-full",
                      STATUS_STYLES[event.status].dot,
                    )}
                  />
                  {STATUS_STYLES[event.status].label}
                </span>
                <span className="min-w-0 flex-1 truncate text-sm font-medium">
                  {event.title}
                </span>
                <span className="text-xs text-muted-foreground">
                  {kindLabel(event.kind)}
                  {event.businessName ? ` · ${event.businessName}` : ""}
                </span>
                <span
                  className={cn(
                    "text-xs",
                    event.status === "OVERDUE"
                      ? "font-medium text-destructive"
                      : "text-muted-foreground",
                  )}
                >
                  {dueText(event)}
                </span>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}

function CalendarSkeleton() {
  return (
    <div className="overflow-hidden rounded-lg border bg-background">
      <div className="grid grid-cols-7 border-b bg-muted/40">
        {WEEKDAYS.map((day) => (
          <div key={day} className="px-2 py-2 text-center text-xs text-muted-foreground">
            {day}
          </div>
        ))}
      </div>
      <div className="grid grid-cols-7">
        {Array.from({ length: 35 }).map((_, index) => (
          <div key={index} className="min-h-[7rem] border-b border-r p-2">
            <div className="h-4 w-5 animate-pulse rounded bg-muted" />
            {index % 3 === 0 ? (
              <div className="mt-2 h-4 w-full animate-pulse rounded bg-muted" />
            ) : null}
          </div>
        ))}
      </div>
    </div>
  );
}
