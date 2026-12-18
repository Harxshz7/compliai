import { RoleGuard } from "@/components/auth/role-guard";
import { DocumentsPanel } from "@/components/dashboard/documents-panel";
import { PageHeader } from "@/components/dashboard/page-header";

const ALLOWED_ROLES = ["BUSINESS_OWNER", "ADMIN"];

export default function DocumentsPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-6xl flex-col gap-6">
        <PageHeader
          title="Document vault"
          description="Upload compliance documents, preview them, track versions and link them to checklist items."
        />
        <DocumentsPanel />
      </div>
    </RoleGuard>
  );
}
