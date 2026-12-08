import { z } from "zod";

import {
  isValidGstin,
  isValidPan,
  isValidUdyam,
  panOf,
} from "@/lib/business/registrations";

/** All wizard fields live in one form, as strings, while the user types. */
export type BusinessFormValues = {
  name: string;
  legalType: string;
  sector: string;
  employeeCount: string;
  turnoverRange: string;
  state: string;
  district: string;
  gstin: string;
  pan: string;
  udyamNo: string;
};

export const EMPTY_BUSINESS_FORM: BusinessFormValues = {
  name: "",
  legalType: "",
  sector: "",
  employeeCount: "",
  turnoverRange: "",
  state: "",
  district: "",
  gstin: "",
  pan: "",
  udyamNo: "",
};

const optionalRegistration = (
  validate: (value: string) => boolean,
  message: string,
  example: string,
) =>
  z
    .string()
    .max(24)
    .refine(
      (value) => value.trim() === "" || validate(value.trim().toUpperCase()),
      `${message}, e.g. ${example}`,
    );

const nameField = z
  .string()
  .trim()
  .min(2, "Business name must be at least 2 characters")
  .max(160, "Business name must be 160 characters or fewer");

const employeeCountField = z
  .string()
  .trim()
  .min(1, "Enter the number of employees")
  .regex(/^\d+$/, "Use digits only")
  .refine(
    (value) => !/^\d+$/.test(value) || Number(value) <= 10_000_000,
    "That number looks too large",
  );

export const GSTIN_HINT = "15 characters ending in a check digit, e.g. 27AAPFU0939F1ZV";

/** One schema per step; only that step's fields are required. */
export const STEP_SCHEMAS = [
  z.object({
    name: nameField,
    legalType: z.string().min(1, "Choose a legal type"),
  }),
  z.object({
    sector: z.string().min(1, "Choose a sector"),
  }),
  z.object({
    employeeCount: employeeCountField,
    turnoverRange: z.string().min(1, "Choose a turnover range"),
  }),
  z.object({
    state: z.string().min(1, "Choose a state"),
    district: z.string().trim().min(2, "Enter the district").max(80, "District is too long"),
  }),
  z.object({
    gstin: optionalRegistration(isValidGstin, "Enter a valid GSTIN", "27AAPFU0939F1ZV"),
    pan: optionalRegistration(isValidPan, "Enter a valid PAN", "ABCDE1234F"),
    udyamNo: optionalRegistration(
      isValidUdyam,
      "Enter a valid Udyam number",
      "UDYAM-MH-01-1234567",
    ),
  }).superRefine((values, ctx) => {
    const gstin = values.gstin.trim().toUpperCase();
    const pan = values.pan.trim().toUpperCase();
    if (isValidGstin(gstin) && isValidPan(pan) && panOf(gstin) !== pan) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ["gstin"],
        message: "GSTIN does not contain this PAN",
      });
    }
  }),
] as const;

/** A short list of the wizard's steps, shared by the stepper and the save flow. */
export const WIZARD_STEPS = [
  {
    id: "basic",
    title: "Basic info",
    description: "The registered name and how the business is set up.",
    fields: ["name", "legalType"] as (keyof BusinessFormValues)[],
  },
  {
    id: "sector",
    title: "Sector",
    description: "Pick the sector the business mainly operates in.",
    fields: ["sector"] as (keyof BusinessFormValues)[],
  },
  {
    id: "size",
    title: "Size",
    description: "Headcount and annual turnover band.",
    fields: ["employeeCount", "turnoverRange"] as (keyof BusinessFormValues)[],
  },
  {
    id: "location",
    title: "Location",
    description: "Where the business is registered and operates.",
    fields: ["state", "district"] as (keyof BusinessFormValues)[],
  },
  {
    id: "registrations",
    title: "Registrations",
    description: "Statutory numbers, optional but format-checked.",
    fields: ["gstin", "pan", "udyamNo"] as (keyof BusinessFormValues)[],
  },
] as const;

export function stepOfField(field: string): number {
  const index = WIZARD_STEPS.findIndex((step) =>
    (step.fields as readonly string[]).includes(field),
  );
  return index < 0 ? 0 : index;
}
