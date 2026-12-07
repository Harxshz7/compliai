import { RoleGuard } from "@/components/auth/role-guard";
import { EmptyState, PageHeader } from "@/components/dashboard/page-header";

const ALLOWED_ROLES = ["OFFICER", "DEPT_HEAD", "ADMIN"];

export default function ReportsPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-5xl flex-col gap-6">
        <PageHeader
          title="Reports"
          description="Operational reports for your workspace."
        />
        <EmptyState
          title="No reports yet"
          description="Report generation is not exposed by the API yet; this section is the shell for it."
        />
      </div>
    </RoleGuard>
  );
}
