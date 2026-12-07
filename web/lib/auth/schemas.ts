import { z } from "zod";

export const loginSchema = z.object({
  email: z
    .string()
    .min(1, "Email is required")
    .email("Enter a valid email address")
    .max(254, "Email is too long"),
  password: z.string().min(1, "Password is required"),
});

export const registerSchema = z.object({
  tenantName: z
    .string()
    .min(2, "Workspace name must be at least 2 characters")
    .max(120, "Workspace name must be 120 characters or fewer"),
  fullName: z
    .string()
    .min(2, "Your name must be at least 2 characters")
    .max(120, "Your name must be 120 characters or fewer"),
  email: z
    .string()
    .min(1, "Email is required")
    .email("Enter a valid email address")
    .max(254, "Email is too long"),
  password: z
    .string()
    .min(8, "Use at least 8 characters")
    .max(100, "Use 100 characters or fewer"),
});

export type LoginValues = z.infer<typeof loginSchema>;
export type RegisterValues = z.infer<typeof registerSchema>;
