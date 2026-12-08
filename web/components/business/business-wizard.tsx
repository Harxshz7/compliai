"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  AlertCircle,
  ArrowLeft,
  ArrowRight,
  Check,
  Loader2,
  RefreshCw,
  Save,
} from "lucide-react";
import { useForm } from "react-hook-form";
import { type ZodError } from "zod";

import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Select } from "@/components/ui/select";
import { ApiError, businessesApi, errorMessage } from "@/lib/api/client";
import type { Business, BusinessInput, BusinessOptions } from "@/lib/api/types";
import {
  EMPTY_BUSINESS_FORM,
  STEP_SCHEMAS,
  WIZARD_STEPS,
  stepOfField,
  type BusinessFormValues,
} from "@/lib/business/schemas";
import { STATES } from "@/lib/business/states";
import { cn } from "@/lib/utils";

type LoadState =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready" };

const FIELD_NAMES = new Set<keyof BusinessFormValues>([
  "name",
  "legalType",
  "sector",
  "employeeCount",
  "turnoverRange",
  "state",
  "district",
  "gstin",
  "pan",
  "udyamNo",
]);

function isBusinessField(value: string): value is keyof BusinessFormValues {
  return FIELD_NAMES.has(value as keyof BusinessFormValues);
}

function toFormValues(business: Business): BusinessFormValues {
  return {
    name: business.name ?? "",
    legalType: business.legalType ?? "",
    sector: business.sector ?? "",
    employeeCount:
      business.employeeCount === null ? "" : String(business.employeeCount),
    turnoverRange: business.turnoverRange ?? "",
    state: business.state ?? "",
    district: business.district ?? "",
    gstin: business.gstin ?? "",
    pan: business.pan ?? "",
    udyamNo: business.udyamNo ?? "",
  };
}

function toInput(
  values: BusinessFormValues,
  onboardingStep: number,
  complete: boolean,
): BusinessInput {
  const text = (value: string) => value.trim() || null;
  return {
    name: values.name.trim(),
    legalType: text(values.legalType),
    sector: text(values.sector),
    employeeCount:
      values.employeeCount.trim() === "" ? null : Number(values.employeeCount),
    turnoverRange: text(values.turnoverRange),
    state: text(values.state),
    district: text(values.district),
    gstin: text(values.gstin.toUpperCase()),
    pan: text(values.pan.toUpperCase()),
    udyamNo: text(values.udyamNo.toUpperCase()),
    onboardingStep,
    complete,
  };
}

export function BusinessWizard({ businessId }: { businessId?: string }) {
  const router = useRouter();
  const [load, setLoad] = useState<LoadState>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [options, setOptions] = useState<BusinessOptions | null>(null);
  const [business, setBusiness] = useState<Business | null>(null);
  const [id, setId] = useState<string | null>(businessId ?? null);
  const [step, setStep] = useState(0);
  const [serverError, setServerError] = useState<string | null>(null);
  const [saving, setSaving] = useState<"continue" | "exit" | null>(null);

  const form = useForm<BusinessFormValues>({
    defaultValues: EMPTY_BUSINESS_FORM,
  });
  const { register, formState, reset } = form;
  const { errors } = formState;

  useEffect(() => {
    let cancelled = false;
    setLoad({ status: "loading" });

    (async () => {
      try {
        const loadedOptions = await businessesApi.options();
        const existing = businessId ? await businessesApi.get(businessId) : null;
        if (cancelled) {
          return;
        }
        setOptions(loadedOptions);
        setBusiness(existing);
        if (existing) {
          setId(existing.id);
          reset(toFormValues(existing));
          // Drafts resume where they stopped; active profiles edit from the top.
          const resumeAt =
            existing.status === "ACTIVE"
              ? 1
              : Math.min(
                  Math.max(existing.onboardingStep ?? 1, 1),
                  WIZARD_STEPS.length,
                );
          setStep(resumeAt - 1);
        }
        setLoad({ status: "ready" });
      } catch (error) {
        if (!cancelled) {
          setLoad({ status: "error", message: errorMessage(error) });
        }
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [businessId, attempt, reset]);

  const applyIssues = useCallback(
    (error: ZodError<unknown>) => {
      for (const issue of error.issues) {
        const field = issue.path[0];
        if (typeof field === "string" && isBusinessField(field)) {
          form.setError(field, { type: "validation", message: issue.message });
        }
      }
    },
    [form],
  );

  const persist = useCallback(
    async (
      onboardingStep: number,
      complete: boolean,
    ): Promise<Business | null> => {
      setServerError(null);
      const payload = toInput(form.getValues(), onboardingStep, complete);
      try {
        const saved = id
          ? await businessesApi.update(id, payload)
          : await businessesApi.create(payload);
        setId(saved.id);
        setBusiness(saved);
        return saved;
      } catch (error) {
        if (error instanceof ApiError && error.fields) {
          let owner = Number.POSITIVE_INFINITY;
          for (const [field, message] of Object.entries(error.fields)) {
            if (isBusinessField(field)) {
              form.setError(field, { type: "server", message });
              owner = Math.min(owner, stepOfField(field));
            }
          }
          if (Number.isFinite(owner)) {
            setStep(owner);
          }
        }
        // Field messages sit next to the inputs, so the banner carries the
        // request-level summary instead of repeating the first field error.
        setServerError(
          error instanceof ApiError && error.fields
            ? error.message
            : errorMessage(error),
        );
        return null;
      }
    },
    [form, id],
  );

  async function handleContinue() {
    const parsed = STEP_SCHEMAS[step].safeParse(form.getValues());
    if (!parsed.success) {
      applyIssues(parsed.error);
      return;
    }
    form.clearErrors([...WIZARD_STEPS[step].fields]);

    const isLast = step === WIZARD_STEPS.length - 1;
    const wasNew = id === null;
    setSaving("continue");
    const saved = await persist(isLast ? WIZARD_STEPS.length : step + 2, isLast);
    setSaving(null);
    if (!saved) {
      return;
    }

    if (isLast) {
      router.push("/dashboard/businesses");
      router.refresh();
      return;
    }
    if (wasNew) {
      // The draft exists now; move to its own URL so a refresh resumes it.
      router.replace(`/dashboard/businesses/${saved.id}/edit`);
      return;
    }
    setStep(step + 1);
  }

  async function handleSaveAndExit() {
    if (form.getValues("name").trim().length < 2) {
      form.setError("name", {
        type: "validation",
        message: "Business name must be at least 2 characters",
      });
      setStep(0);
      return;
    }
    setSaving("exit");
    const saved = await persist(step + 1, false);
    setSaving(null);
    if (!saved) {
      return;
    }
    router.push("/dashboard/businesses");
    router.refresh();
  }

  if (load.status === "loading") {
    return <WizardSkeleton />;
  }

  if (load.status === "error") {
    return (
      <div className="mx-auto max-w-xl rounded-lg border bg-background p-8 text-center">
        <AlertCircle className="mx-auto h-5 w-5 text-destructive" />
        <h1 className="mt-3 text-lg font-semibold">Could not open the business</h1>
        <p className="mt-1 text-sm text-muted-foreground">{load.message}</p>
        <div className="mt-5 flex justify-center gap-2">
          <Button onClick={() => setAttempt((current) => current + 1)}>
            <RefreshCw className="mr-1.5 h-4 w-4" />
            Try again
          </Button>
          <Button asChild variant="outline">
            <Link href="/dashboard/businesses">Back to businesses</Link>
          </Button>
        </div>
      </div>
    );
  }

  const current = WIZARD_STEPS[step];
  const isLast = step === WIZARD_STEPS.length - 1;
  const busy = saving !== null;
  const progress = ((step + 1) / WIZARD_STEPS.length) * 100;

  return (
    <div className="mx-auto flex max-w-3xl flex-col gap-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-xs font-medium uppercase tracking-widest text-muted-foreground">
            Businesses
          </p>
          <h1 className="mt-1 text-2xl font-semibold tracking-tight">
            {business ? business.name : "Add a business"}
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">
            {business
              ? "Update the profile, or pick up where you left off."
              : "Five short steps. Each step saves so you can come back later."}
          </p>
        </div>
        <span
          className={cn(
            "rounded-full px-2.5 py-1 text-xs font-medium",
            business?.status === "ACTIVE"
              ? "bg-accent text-accent-foreground"
              : "border bg-muted text-muted-foreground",
          )}
        >
          {business?.status === "ACTIVE" ? "Active" : "Draft"}
        </span>
      </div>

      <ol className="grid grid-cols-5 gap-1" aria-label="Onboarding steps">
        {WIZARD_STEPS.map((entry, index) => {
          const done = index < step;
          const active = index === step;
          return (
            <li key={entry.id}>
              <button
                type="button"
                onClick={() => index < step && setStep(index)}
                disabled={index >= step || busy}
                aria-current={active ? "step" : undefined}
                className={cn(
                  "flex w-full flex-col items-start gap-1.5 rounded-md p-2 text-left transition-colors",
                  index < step ? "hover:bg-muted" : "cursor-default",
                )}
              >
                <span
                  className={cn(
                    "flex h-6 w-6 items-center justify-center rounded-full border text-xs font-medium",
                    done && "border-primary bg-primary text-primary-foreground",
                    active && "border-primary text-primary",
                    !done && !active && "text-muted-foreground",
                  )}
                >
                  {done ? <Check className="h-3.5 w-3.5" /> : index + 1}
                </span>
                <span
                  className={cn(
                    "hidden text-xs sm:block",
                    active ? "font-medium text-foreground" : "text-muted-foreground",
                  )}
                >
                  {entry.title}
                </span>
              </button>
            </li>
          );
        })}
      </ol>

      <div
        className="h-1.5 w-full overflow-hidden rounded-full bg-muted"
        role="progressbar"
        aria-valuemin={1}
        aria-valuemax={WIZARD_STEPS.length}
        aria-valuenow={step + 1}
        aria-label="Onboarding progress"
      >
        <div
          className="h-full rounded-full bg-primary transition-all"
          style={{ width: `${progress}%` }}
        />
      </div>

      <Card>
        <CardHeader>
          <div className="flex items-baseline justify-between gap-3">
            <CardTitle className="text-base">{current.title}</CardTitle>
            <span className="text-xs text-muted-foreground">
              Step {step + 1} of {WIZARD_STEPS.length}
            </span>
          </div>
          <CardDescription>{current.description}</CardDescription>
        </CardHeader>

        <form
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            void handleContinue();
          }}
        >
          <CardContent className="space-y-5">
            {serverError ? (
              <div
                role="alert"
                className="flex items-start gap-2 rounded-md border border-destructive/30 bg-destructive/5 px-3 py-2 text-sm text-destructive"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                <span>{serverError}</span>
              </div>
            ) : null}

            {step === 0 ? (
              <>
                <Field
                  id="name"
                  label="Registered name"
                  error={errors.name?.message}
                >
                  <Input
                    id="name"
                    autoComplete="organization"
                    placeholder="Acme Traders Pvt Ltd"
                    aria-invalid={!!errors.name}
                    {...register("name")}
                  />
                </Field>
                <Field
                  id="legalType"
                  label="Legal structure"
                  error={errors.legalType?.message}
                >
                  <Select
                    id="legalType"
                    aria-invalid={!!errors.legalType}
                    {...register("legalType")}
                  >
                    <option value="">Select a legal structure</option>
                    {options?.legalTypes.map((value) => (
                      <option key={value} value={value}>
                        {value}
                      </option>
                    ))}
                  </Select>
                </Field>
              </>
            ) : null}

            {step === 1 ? (
              <Field
                id="sector"
                label="Sector"
                hint="Pick the sector the business mainly operates in."
                error={errors.sector?.message}
              >
                <Select
                  id="sector"
                  aria-invalid={!!errors.sector}
                  {...register("sector")}
                >
                  <option value="">Select a sector</option>
                  {options?.sectors.map((value) => (
                    <option key={value} value={value}>
                      {value}
                    </option>
                  ))}
                </Select>
              </Field>
            ) : null}

            {step === 2 ? (
              <>
                <Field
                  id="employeeCount"
                  label="Employees"
                  hint="Total people employed, including the owner."
                  error={errors.employeeCount?.message}
                >
                  <Input
                    id="employeeCount"
                    inputMode="numeric"
                    placeholder="24"
                    aria-invalid={!!errors.employeeCount}
                    {...register("employeeCount")}
                  />
                </Field>
                <Field
                  id="turnoverRange"
                  label="Annual turnover"
                  hint="Choose the band that fits the last financial year."
                  error={errors.turnoverRange?.message}
                >
                  <Select
                    id="turnoverRange"
                    aria-invalid={!!errors.turnoverRange}
                    {...register("turnoverRange")}
                  >
                    <option value="">Select a turnover range</option>
                    {options?.turnoverRanges.map((value) => (
                      <option key={value} value={value}>
                        {value}
                      </option>
                    ))}
                  </Select>
                </Field>
              </>
            ) : null}

            {step === 3 ? (
              <>
                <Field
                  id="state"
                  label="State"
                  error={errors.state?.message}
                >
                  <Select
                    id="state"
                    aria-invalid={!!errors.state}
                    {...register("state")}
                  >
                    <option value="">Select a state</option>
                    {STATES.map((value) => (
                      <option key={value} value={value}>
                        {value}
                      </option>
                    ))}
                  </Select>
                </Field>
                <Field
                  id="district"
                  label="District"
                  hint="The district the business is registered in."
                  error={errors.district?.message}
                >
                  <Input
                    id="district"
                    placeholder="Pune"
                    aria-invalid={!!errors.district}
                    {...register("district")}
                  />
                </Field>
              </>
            ) : null}

            {step === 4 ? (
              <>
                <Field
                  id="gstin"
                  label="GSTIN"
                  hint="15 characters, ending in a check digit."
                  error={errors.gstin?.message}
                >
                  <Input
                    id="gstin"
                    autoComplete="off"
                    spellCheck={false}
                    placeholder="27AAPFU0939F1ZV"
                    className="uppercase"
                    aria-invalid={!!errors.gstin}
                    {...register("gstin")}
                  />
                </Field>
                <Field
                  id="pan"
                  label="PAN"
                  hint="Ten characters, e.g. ABCDE1234F."
                  error={errors.pan?.message}
                >
                  <Input
                    id="pan"
                    autoComplete="off"
                    spellCheck={false}
                    placeholder="ABCDE1234F"
                    className="uppercase"
                    aria-invalid={!!errors.pan}
                    {...register("pan")}
                  />
                </Field>
                <Field
                  id="udyamNo"
                  label="Udyam registration"
                  hint="Format UDYAM-XX-00-0000000."
                  error={errors.udyamNo?.message}
                >
                  <Input
                    id="udyamNo"
                    autoComplete="off"
                    spellCheck={false}
                    placeholder="UDYAM-MH-01-1234567"
                    className="uppercase"
                    aria-invalid={!!errors.udyamNo}
                    {...register("udyamNo")}
                  />
                </Field>
                <p className="text-xs text-muted-foreground">
                  All three are optional, but anything you enter is validated
                  before it is saved.
                </p>
              </>
            ) : null}
          </CardContent>

          <div className="flex flex-wrap items-center justify-between gap-3 border-t px-6 py-4">
            {step === 0 ? (
              <Button asChild variant="ghost" type="button">
                <Link href="/dashboard/businesses">
                  <ArrowLeft className="mr-1.5 h-4 w-4" />
                  Cancel
                </Link>
              </Button>
            ) : (
              <Button
                type="button"
                variant="ghost"
                onClick={() => setStep(step - 1)}
                disabled={busy}
              >
                <ArrowLeft className="mr-1.5 h-4 w-4" />
                Back
              </Button>
            )}

            <div className="flex flex-wrap items-center gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => void handleSaveAndExit()}
                disabled={busy}
              >
                {saving === "exit" ? (
                  <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                ) : (
                  <Save className="mr-1.5 h-4 w-4" />
                )}
                Save and exit
              </Button>
              <Button type="submit" disabled={busy}>
                {saving === "continue" ? (
                  <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                ) : null}
                {isLast ? "Finish" : "Save and continue"}
                {!busy && !isLast ? (
                  <ArrowRight className="ml-1.5 h-4 w-4" />
                ) : null}
              </Button>
            </div>
          </div>
        </form>
      </Card>

      <p className="text-xs text-muted-foreground">
        {business?.status === "ACTIVE"
          ? "Changes are saved when you continue or exit."
          : "Your progress is saved as a draft; open it again from the businesses list."}
      </p>
    </div>
  );
}

function Field({
  id,
  label,
  hint,
  error,
  children,
}: {
  id: string;
  label: string;
  hint?: string;
  error?: string;
  children: React.ReactNode;
}) {
  return (
    <div className="space-y-2">
      <Label htmlFor={id}>{label}</Label>
      {children}
      {error ? (
        <p className="text-xs text-destructive">{error}</p>
      ) : hint ? (
        <p className="text-xs text-muted-foreground">{hint}</p>
      ) : null}
    </div>
  );
}

function WizardSkeleton() {
  return (
    <div className="mx-auto flex max-w-3xl flex-col gap-6">
      <div className="space-y-2">
        <div className="h-3 w-24 animate-pulse rounded bg-muted" />
        <div className="h-7 w-64 animate-pulse rounded bg-muted" />
      </div>
      <div className="grid grid-cols-5 gap-1">
        {Array.from({ length: 5 }).map((_, index) => (
          <div key={index} className="h-14 animate-pulse rounded-md bg-muted" />
        ))}
      </div>
      <div className="h-1.5 w-full animate-pulse rounded-full bg-muted" />
      <div className="space-y-4 rounded-lg border bg-background p-6">
        <div className="h-5 w-32 animate-pulse rounded bg-muted" />
        <div className="h-10 w-full animate-pulse rounded-md bg-muted" />
        <div className="h-10 w-full animate-pulse rounded-md bg-muted" />
      </div>
    </div>
  );
}
