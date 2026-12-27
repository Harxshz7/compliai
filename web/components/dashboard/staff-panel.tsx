"use client";

import { useEffect, useState } from "react";
import { AlertCircle, CheckCircle2, Loader2, RefreshCw, UserPlus } from "lucide-react";

import { PageHeader } from "@/components/dashboard/page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Select } from "@/components/ui/select";
import { errorMessage, staffApi } from "@/lib/api/client";
import type { DepartmentOption, StaffUser } from "@/lib/api/types";
import { roleLabel } from "@/lib/navigation";

const STAFF_ROLES = ["OFFICER", "DEPT_HEAD", "COMPLIANCE_MANAGER", "ADMIN"];

export function StaffPanel() {
  const [staff, setStaff] = useState<StaffUser[]>([]);
  const [departments, setDepartments] = useState<DepartmentOption[]>([]);
  const [loading, setLoading] = useState(true);
  const [attempt, setAttempt] = useState(0);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [role, setRole] = useState("OFFICER");
  const [department, setDepartment] = useState("");
  const [creating, setCreating] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const needsDepartment = role === "OFFICER" || role === "DEPT_HEAD";

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setLoadError(null);
    Promise.all([staffApi.list(), staffApi.departments()])
      .then(([users, options]) => {
        if (cancelled) {
          return;
        }
        setStaff(users);
        setDepartments(options);
        setDepartment((current) => current || options[0]?.code || "");
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setLoadError(errorMessage(error));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [attempt]);

  async function createStaff() {
    setCreateError(null);
    setNotice(null);
    if (!fullName.trim() || !email.trim() || !password) {
      setCreateError("Fill in the name, email and password.");
      return;
    }
    if (needsDepartment && !department) {
      setCreateError("Choose a department for this role.");
      return;
    }
    setCreating(true);
    try {
      const created = await staffApi.create({
        fullName: fullName.trim(),
        email: email.trim(),
        password,
        role,
        department: needsDepartment ? department : null,
      });
      setNotice(`Account created for ${created.fullName}. They can sign in now.`);
      setFullName("");
      setEmail("");
      setPassword("");
      setAttempt((value) => value + 1);
    } catch (error: unknown) {
      setCreateError(errorMessage(error));
    } finally {
      setCreating(false);
    }
  }

  const departmentLabels = new Map(
    departments.map((option) => [option.code, option.label]),
  );

  return (
    <div className="mx-auto flex max-w-5xl flex-col gap-6">
      <PageHeader
        title="Staff"
        description="Create officer and department head accounts. Officers need a department before they can use the queue."
      />

      <section className="rounded-lg border bg-background p-5">
        <h2 className="text-sm font-semibold">New staff account</h2>
        <div className="mt-4 grid gap-4 md:grid-cols-2">
          <div>
            <Label htmlFor="staff-name">Full name</Label>
            <Input
              id="staff-name"
              className="mt-1.5"
              value={fullName}
              onChange={(event) => setFullName(event.target.value)}
              placeholder="Riya Sharma"
            />
          </div>
          <div>
            <Label htmlFor="staff-email">Email</Label>
            <Input
              id="staff-email"
              className="mt-1.5"
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              placeholder="riya.sharma@example.com"
            />
          </div>
          <div>
            <Label htmlFor="staff-password">Temporary password</Label>
            <Input
              id="staff-password"
              className="mt-1.5"
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              placeholder="At least 8 characters"
            />
          </div>
          <div>
            <Label htmlFor="staff-role">Role</Label>
            <Select
              id="staff-role"
              className="mt-1.5"
              value={role}
              onChange={(event) => setRole(event.target.value)}
            >
              {STAFF_ROLES.map((value) => (
                <option key={value} value={value}>
                  {roleLabel(value)}
                </option>
              ))}
            </Select>
          </div>
          {needsDepartment ? (
            <div>
              <Label htmlFor="staff-department">Department</Label>
              <Select
                id="staff-department"
                className="mt-1.5"
                value={department}
                onChange={(event) => setDepartment(event.target.value)}
              >
                {departments.map((option) => (
                  <option key={option.code} value={option.code}>
                    {option.label}
                  </option>
                ))}
              </Select>
            </div>
          ) : null}
        </div>
        <div className="mt-4 flex flex-wrap items-center gap-3">
          <Button onClick={() => void createStaff()} disabled={creating}>
            {creating ? (
              <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
            ) : (
              <UserPlus className="mr-1.5 h-4 w-4" />
            )}
            Create account
          </Button>
          {notice ? (
            <p className="flex items-center gap-1.5 text-xs text-emerald-700">
              <CheckCircle2 className="h-3.5 w-3.5" />
              {notice}
            </p>
          ) : null}
          {createError ? (
            <p role="alert" className="flex items-center gap-1.5 text-xs text-destructive">
              <AlertCircle className="h-3.5 w-3.5" />
              {createError}
            </p>
          ) : null}
        </div>
      </section>

      <section className="rounded-lg border bg-background p-5">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold">
            Accounts
            {!loading ? (
              <span className="ml-2 rounded-full bg-muted px-2 py-0.5 text-xs font-normal text-muted-foreground">
                {staff.length}
              </span>
            ) : null}
          </h2>
          <Button
            variant="outline"
            size="sm"
            onClick={() => setAttempt((value) => value + 1)}
          >
            <RefreshCw className="mr-1.5 h-3.5 w-3.5" />
            Refresh
          </Button>
        </div>

        {loading ? (
          <p className="mt-4 text-sm text-muted-foreground">Loading staff…</p>
        ) : loadError ? (
          <p role="alert" className="mt-4 text-sm text-destructive">
            {loadError}
          </p>
        ) : staff.length === 0 ? (
          <p className="mt-4 text-sm text-muted-foreground">No accounts yet.</p>
        ) : (
          <ul className="mt-4 divide-y rounded-md border">
            {staff.map((user) => (
              <li
                key={user.id}
                className="flex flex-wrap items-center justify-between gap-2 px-3 py-2.5"
              >
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium">{user.fullName}</p>
                  <p className="truncate text-xs text-muted-foreground">
                    {user.email}
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-1.5 text-xs">
                  {user.roles.map((value) => (
                    <span
                      key={value}
                      className="rounded-full border bg-muted px-2 py-0.5"
                    >
                      {roleLabel(value)}
                    </span>
                  ))}
                  {user.department ? (
                    <span className="rounded-full border px-2 py-0.5 text-muted-foreground">
                      {departmentLabels.get(user.department) ?? user.department}
                    </span>
                  ) : null}
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
