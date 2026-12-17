import { RoleGuard } from "@/components/auth/role-guard";
import { ChecklistPanel } from "@/components/dashboard/checklist-panel";
import { PageHeader } from "@/components/dashboard/page-header";

const ALLOWED_ROLES = ["BUSINESS_OWNER", "ADMIN"];

export default function ChecklistPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-5xl flex-col gap-6">
        <PageHeader
          title="Checklist"
          description="Track every compliance item for a business, grouped by authority."
        />
        <ChecklistPanel />
      </div>
    </RoleGuard>
  );
}
