"use client";

import { RoleGuard } from "@/components/auth/role-guard";
import { useSession } from "@/components/auth/session-provider";
import { PageHeader } from "@/components/dashboard/page-header";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { roleLabel } from "@/lib/navigation";

const ALLOWED_ROLES = ["ADMIN"];

export default function SettingsPage() {
  const { user } = useSession();

  return (
    <RoleGuard allow={ALLOWED_ROLES}>
      <div className="mx-auto flex max-w-5xl flex-col gap-6">
        <PageHeader
          title="Settings"
          description="Workspace and account settings."
        />

        {user ? (
          <Card>
            <CardHeader>
              <CardTitle className="text-base">Account</CardTitle>
              <CardDescription>
                Details returned by <code>GET /me</code> for this session.
              </CardDescription>
            </CardHeader>
            <CardContent>
              <dl className="grid gap-3 text-sm sm:grid-cols-3">
                <div>
                  <dt className="text-xs uppercase tracking-wide text-muted-foreground">
                    Name
                  </dt>
                  <dd className="mt-0.5">{user.fullName}</dd>
                </div>
                <div>
                  <dt className="text-xs uppercase tracking-wide text-muted-foreground">
                    Email
                  </dt>
                  <dd className="mt-0.5">{user.email}</dd>
                </div>
                <div>
                  <dt className="text-xs uppercase tracking-wide text-muted-foreground">
                    Roles
                  </dt>
                  <dd className="mt-0.5">
                    {user.roles.map(roleLabel).join(", ") || "None"}
                  </dd>
                </div>
              </dl>
            </CardContent>
          </Card>
        ) : null}
      </div>
    </RoleGuard>
  );
}
