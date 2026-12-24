import { RoleGuard } from "@/components/auth/role-guard";
import { ApplicationsPanel } from "@/components/dashboard/applications-panel";
import { PageHeader } from "@/components/dashboard/page-header";

const ALLOWED_ROLES = [
  "BUSINESS_OWNER",
  "ADMIN",
  "OFFICER",
  "DEPT_HEAD",
  "COMPLIANCE_MANAGER",
];

export default function ApplicationsPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-6xl flex-col gap-6">
        <PageHeader
          title="Applications"
          description="Prepare an application from a checklist item, check it before submit, and track its progress."
        />
        <ApplicationsPanel />
      </div>
    </RoleGuard>
  );
}
