import { RoleGuard } from "@/components/auth/role-guard";
import { EmptyState, PageHeader } from "@/components/dashboard/page-header";

const ALLOWED_ROLES = ["COMPLIANCE_MANAGER", "ADMIN"];

export default function CompliancePage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-5xl flex-col gap-6">
        <PageHeader
          title="Compliance"
          description="Review items that need a compliance decision."
        />
        <EmptyState
          title="Nothing to review"
          description="Compliance items will appear here once the API exposes them for this tenant."
        />
      </div>
    </RoleGuard>
  );
}
