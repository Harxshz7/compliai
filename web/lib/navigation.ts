import {
  Building2,
  CalendarDays,
  ClipboardCheck,
  ClipboardList,
  FileBarChart,
  FolderOpen,
  Inbox,
  LayoutDashboard,
  Settings,
  ShieldCheck,
  Users,
  type LucideIcon,
} from "lucide-react";

export type NavItem = {
  href: string;
  label: string;
  icon: LucideIcon;
  /** Roles allowed to see and open the section; null means every role. */
  roles: string[] | null;
};

export const NAV_ITEMS: NavItem[] = [
  {
    href: "/dashboard",
    label: "Overview",
    icon: LayoutDashboard,
    roles: null,
  },
  {
    href: "/dashboard/businesses",
    label: "Businesses",
    icon: Building2,
    roles: ["BUSINESS_OWNER", "ADMIN"],
  },
  {
    href: "/dashboard/checklist",
    label: "Checklist",
    icon: ClipboardList,
    roles: ["BUSINESS_OWNER", "ADMIN"],
  },
  {
    href: "/dashboard/documents",
    label: "Documents",
    icon: FolderOpen,
    roles: ["BUSINESS_OWNER", "ADMIN"],
  },
  {
    href: "/dashboard/calendar",
    label: "Calendar",
    icon: CalendarDays,
    roles: ["BUSINESS_OWNER", "ADMIN"],
  },
  {
    href: "/dashboard/applications",
    label: "Applications",
    icon: ClipboardCheck,
    roles: null,
  },
  {
    href: "/dashboard/officer",
    label: "Officer queue",
    icon: Inbox,
    roles: ["OFFICER", "DEPT_HEAD", "ADMIN"],
  },
  {
    href: "/dashboard/compliance",
    label: "Compliance",
    icon: ShieldCheck,
    roles: ["COMPLIANCE_MANAGER", "ADMIN"],
  },
  {
    href: "/dashboard/reports",
    label: "Reports",
    icon: FileBarChart,
    roles: ["OFFICER", "DEPT_HEAD", "ADMIN"],
  },
  {
    href: "/dashboard/staff",
    label: "Staff",
    icon: Users,
    roles: ["BUSINESS_OWNER", "ADMIN"],
  },
  {
    href: "/dashboard/settings",
    label: "Settings",
    icon: Settings,
    roles: ["ADMIN"],
  },
];

export function visibleNavItems(roles: string[]): NavItem[] {
  return NAV_ITEMS.filter(
    (item) => item.roles === null || item.roles.some((role) => roles.includes(role)),
  );
}

export function roleLabel(role: string): string {
  return role
    .toLowerCase()
    .split("_")
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(" ");
}
