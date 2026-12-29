import { RoleGuard } from "@/components/auth/role-guard";
import { CalendarPanel } from "@/components/dashboard/calendar-panel";
import { PageHeader } from "@/components/dashboard/page-header";

const ALLOWED_ROLES = ["BUSINESS_OWNER", "ADMIN"];

export default function CalendarPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-6xl flex-col gap-6">
        <PageHeader
          title="Calendar"
          description="Rule due dates and document renewals, with reminders 30, 15, 7 and 1 day before. Dates use Asia/Kolkata time."
        />
        <CalendarPanel />
      </div>
    </RoleGuard>
  );
}
