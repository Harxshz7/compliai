import { RoleGuard } from "@/components/auth/role-guard";
import { BusinessWizard } from "@/components/business/business-wizard";

const ALLOWED_ROLES = ["BUSINESS_OWNER", "ADMIN"];

export default function EditBusinessPage({
  params,
}: {
  params: { id: string };
}) {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <BusinessWizard businessId={params.id} />
    </RoleGuard>
  );
}
