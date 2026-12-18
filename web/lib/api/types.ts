export type User = {
  id: string;
  tenantId: string;
  email: string;
  fullName: string;
  roles: string[];
};

export type TokenResponse = {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: User;
};

export type BusinessStatus = "DRAFT" | "ACTIVE";

export type Business = {
  id: string;
  name: string;
  legalType: string | null;
  sector: string | null;
  employeeCount: number | null;
  turnoverRange: string | null;
  state: string | null;
  district: string | null;
  gstin: string | null;
  pan: string | null;
  udyamNo: string | null;
  status: BusinessStatus;
  onboardingStep: number;
  createdAt: string;
  updatedAt: string;
};

/** Body of POST /businesses and PUT /businesses/{id}. */
export type BusinessInput = {
  name: string;
  legalType?: string | null;
  sector?: string | null;
  employeeCount?: number | null;
  turnoverRange?: string | null;
  state?: string | null;
  district?: string | null;
  gstin?: string | null;
  pan?: string | null;
  udyamNo?: string | null;
  onboardingStep?: number;
  complete?: boolean;
};

export type BusinessOptions = {
  legalTypes: string[];
  sectors: string[];
  turnoverRanges: string[];
};

export type ChecklistItemStatus =
  | "PENDING"
  | "IN_PROGRESS"
  | "SUBMITTED"
  | "APPROVED"
  | "COMPLETED"
  | "WAIVED";

export type ChecklistItem = {
  id: string;
  ruleId: string;
  ruleCode: string | null;
  title: string | null;
  description: string | null;
  status: ChecklistItemStatus;
  dueDate: string | null;
  requiredDocuments: string[];
  completedAt: string | null;
  createdAt: string;
  updatedAt: string;
};

export type Checklist = {
  id: string;
  businessId: string;
  createdAt: string;
  updatedAt: string;
  items: ChecklistItem[];
};

export type ChecklistItemUpdate = {
  status?: ChecklistItemStatus;
  dueDate?: string | null;
};

export type VaultDocumentStatus = "ACTIVE" | "SUPERSEDED" | "DELETED";

export type VaultDocument = {
  id: string;
  checklistItemId: string | null;
  type: string;
  filename: string;
  mime: string;
  size: number;
  sha256: string;
  status: VaultDocumentStatus;
  expiryDate: string | null;
  version: number;
  createdAt: string;
  updatedAt: string;
};

export type DocumentDownload = {
  url: string;
  expiresAt: string;
  expiresInSeconds: number;
  filename: string;
  mime: string;
};

export type DocumentUploadInput = {
  type: string;
  checklistItemId?: string | null;
  expiryDate?: string | null;
};

export type LoginInput = {
  email: string;
  password: string;
};

export type RegisterInput = {
  tenantName: string;
  fullName: string;
  email: string;
  password: string;
};
