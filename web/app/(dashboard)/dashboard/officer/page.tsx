import { RoleGuard } from "@/components/auth/role-guard";
import { OfficerQueuePanel } from "@/components/dashboard/officer-queue-panel";
import { PageHeader } from "@/components/dashboard/page-header";

const ALLOWED_ROLES = ["OFFICER", "DEPT_HEAD", "ADMIN"];

export default function OfficerQueuePage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-[1400px] flex-col gap-6">
        <PageHeader
          title="Officer queue"
          description="Work through applications assigned to your department. Approve, reject or raise a query with a templated reason."
        />
        <OfficerQueuePanel />
      </div>
    </RoleGuard>
  );
}
