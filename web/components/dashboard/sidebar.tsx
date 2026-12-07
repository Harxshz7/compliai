"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { Boxes } from "lucide-react";

import type { User } from "@/lib/api/types";
import { roleLabel, visibleNavItems } from "@/lib/navigation";
import { cn } from "@/lib/utils";

export function Sidebar({ user }: { user: User }) {
  const pathname = usePathname();
  const items = visibleNavItems(user.roles);

  return (
    <aside className="hidden w-64 shrink-0 flex-col border-r bg-background md:flex">
      <div className="flex h-16 items-center gap-2.5 border-b px-5">
        <span className="flex h-8 w-8 items-center justify-center rounded-md bg-primary text-primary-foreground">
          <Boxes className="h-4 w-4" />
        </span>
        <div className="leading-tight">
          <p className="text-sm font-semibold">Monorepo</p>
          <p className="text-xs text-muted-foreground">Workspace</p>
        </div>
      </div>

      <nav className="flex-1 space-y-1 p-3">
        {items.map((item) => {
          const active =
            item.href === "/dashboard"
              ? pathname === item.href
              : pathname.startsWith(item.href);
          return (
            <Link
              key={item.href}
              href={item.href}
              aria-current={active ? "page" : undefined}
              className={cn(
                "flex items-center gap-2.5 rounded-md px-3 py-2 text-sm transition-colors",
                active
                  ? "bg-accent font-medium text-accent-foreground"
                  : "text-muted-foreground hover:bg-muted hover:text-foreground",
              )}
            >
              <item.icon className="h-4 w-4" />
              {item.label}
            </Link>
          );
        })}
      </nav>

      <div className="space-y-2 border-t p-4">
        <p className="text-xs font-medium uppercase tracking-wider text-muted-foreground">
          Your access
        </p>
        <div className="flex flex-wrap gap-1.5">
          {user.roles.length === 0 ? (
            <span className="text-xs text-muted-foreground">No roles assigned</span>
          ) : (
            user.roles.map((role) => (
              <span
                key={role}
                className="rounded-full bg-accent px-2 py-0.5 text-xs font-medium text-accent-foreground"
              >
                {roleLabel(role)}
              </span>
            ))
          )}
        </div>
        <p className="truncate pt-1 text-xs text-muted-foreground">
          Workspace {user.tenantId.slice(0, 8)}
        </p>
      </div>
    </aside>
  );
}

export function MobileNav({ user }: { user: User }) {
  const pathname = usePathname();
  const items = visibleNavItems(user.roles);

  return (
    <nav className="flex gap-1 overflow-x-auto border-b bg-background px-2 py-2 md:hidden">
      {items.map((item) => {
        const active =
          item.href === "/dashboard"
            ? pathname === item.href
            : pathname.startsWith(item.href);
        return (
          <Link
            key={item.href}
            href={item.href}
            aria-current={active ? "page" : undefined}
            className={cn(
              "flex items-center gap-1.5 whitespace-nowrap rounded-md px-3 py-1.5 text-sm",
              active
                ? "bg-accent font-medium text-accent-foreground"
                : "text-muted-foreground",
            )}
          >
            <item.icon className="h-4 w-4" />
            {item.label}
          </Link>
        );
      })}
    </nav>
  );
}
