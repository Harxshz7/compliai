import { RoleGuard } from "@/components/auth/role-guard";
import { StaffPanel } from "@/components/dashboard/staff-panel";

const ALLOWED_ROLES = ["BUSINESS_OWNER", "ADMIN"];

export default function StaffPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <StaffPanel />
    </RoleGuard>
  );
}
