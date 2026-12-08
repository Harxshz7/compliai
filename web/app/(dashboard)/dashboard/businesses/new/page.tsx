import { RoleGuard } from "@/components/auth/role-guard";
import { BusinessWizard } from "@/components/business/business-wizard";

const ALLOWED_ROLES = ["BUSINESS_OWNER", "ADMIN"];

export default function NewBusinessPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <BusinessWizard />
    </RoleGuard>
  );
}
