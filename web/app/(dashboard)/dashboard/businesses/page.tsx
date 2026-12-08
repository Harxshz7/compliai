import Link from "next/link";
import { Plus } from "lucide-react";

import { RoleGuard } from "@/components/auth/role-guard";
import { BusinessesPanel } from "@/components/dashboard/businesses-panel";
import { PageHeader } from "@/components/dashboard/page-header";
import { Button } from "@/components/ui/button";

const ALLOWED_ROLES = ["BUSINESS_OWNER", "ADMIN"];

export default function BusinessesPage() {
  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-5xl flex-col gap-6">
        <PageHeader
          title="Businesses"
          description="Every business registered under your workspace."
          action={
            <Button asChild>
              <Link href="/dashboard/businesses/new">
                <Plus className="mr-1.5 h-4 w-4" />
                Add business
              </Link>
            </Button>
          }
        />
        <BusinessesPanel />
      </div>
    </RoleGuard>
  );
}
