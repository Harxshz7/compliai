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
  verificationStatus?: string;
  extractedFields?: Record<string, unknown> | null;
  confidence?: Record<string, number> | null;
  verificationReasons?: string[];
  reviewComment?: string | null;
  reviewedBy?: string | null;
  reviewedAt?: string | null;
  correctedFields?: Record<string, unknown> | null;
};

export type Application = {
  id: string;
  tenantId: string;
  workflowCode: string;
  businessId: string | null;
  checklistItemId: string | null;
  title: string;
  state: string;
  stateName: string;
  terminal: boolean;
  stateEnteredAt: string;
  slaDueAt: string | null;
  slaOverdue: boolean;
  slaBreachedAt: string | null;
  createdAt: string;
  updatedAt: string;
};

export type ApplicationAttachment = {
  id: string;
  documentId: string;
  type: string;
  filename: string;
  mime: string;
  verificationStatus: string;
  version: number;
  expiryDate: string | null;
  attachedAt: string;
  autoAttached: boolean;
};

export type ApplicationDetail = {
  application: Application;
  businessName: string | null;
  checklistItemTitle: string | null;
  checklistItemRuleCode: string | null;
  requiredDocuments: string[];
  attachedDocuments: ApplicationAttachment[];
};

export type ValidationCheck = {
  code: string;
  label: string;
  passed: boolean;
  message: string;
};

export type DocumentSummary = {
  id: string;
  filename: string;
  type: string;
  verificationStatus: string;
};

export type RequirementStatus = {
  checklistItemId: string;
  title: string | null;
  ruleCode: string | null;
  requiredDocuments: string[];
  satisfied: boolean;
  verifiedDocuments: DocumentSummary[];
};

export type ValidationReport = {
  applicationId: string;
  state: string;
  ready: boolean;
  canSubmit: boolean;
  generatedAt: string;
  checks: ValidationCheck[];
  requirements: RequirementStatus[];
};

export type TimelineEntry = {
  id: string;
  type: string;
  at: string;
  actorUserId: string | null;
  actorName: string | null;
  fromState: string | null;
  toState: string | null;
  transition: string | null;
  eventType: string | null;
  body: string | null;
};

export type ApplicationMessage = {
  id: string;
  kind: string;
  body: string;
  authorUserId: string | null;
  authorName: string | null;
  createdAt: string;
};

export type CreateFromChecklistItemInput = {
  checklistItemId: string;
  title?: string;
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

