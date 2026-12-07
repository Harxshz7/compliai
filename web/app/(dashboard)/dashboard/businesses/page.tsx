import { RoleGuard } from "@/components/auth/role-guard";
import { EmptyState, PageHeader } from "@/components/dashboard/page-header";

const ALLOWED_ROLES = ["BUSINESS_OWNER", "ADMIN"];

export default function BusinessesPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-5xl flex-col gap-6">
        <PageHeader
          title="Businesses"
          description="Every business registered under your workspace."
        />
        <EmptyState
          title="No businesses yet"
          description="Business records live in the API's tenant-scoped businesses table. This section is ready for the listing endpoint."
        />
      </div>
    </RoleGuard>
  );
}
