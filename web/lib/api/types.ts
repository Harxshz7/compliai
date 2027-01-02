export type User = {
  id: string;
  tenantId: string;
  email: string;
  fullName: string;
  roles: string[];
  department?: string | null;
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
  department?: string | null;
  assignedOfficerId?: string | null;
  assignedAt?: string | null;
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

export type OfficerQueueItem = {
  id: string;
  title: string;
  businessName: string | null;
  department: string | null;
  departmentLabel: string;
  checklistItemTitle: string | null;
  state: string;
  stateName: string;
  stateEnteredAt: string;
  slaDueAt: string | null;
  slaOverdue: boolean;
  minutesRemaining: number | null;
  assignedOfficerId: string | null;
  assignedOfficerName: string | null;
  assignedAt: string | null;
  documentCount: number;
  updatedAt: string;
};

export type OfficerDocument = {
  id: string;
  documentId: string;
  type: string;
  filename: string;
  mime: string;
  verificationStatus: string;
  version: number;
  expiryDate: string | null;
  autoAttached: boolean;
  previewUrl: string | null;
  previewExpiresAt: string | null;
  extractedFields: Record<string, unknown> | null;
  correctedFields: Record<string, unknown> | null;
  confidence: Record<string, number> | null;
  verificationReasons: string[];
  reviewComment: string | null;
};

export type OfficerReview = {
  application: Application;
  businessName: string | null;
  businessSector: string | null;
  businessGstin: string | null;
  businessPan: string | null;
  businessState: string | null;
  businessDistrict: string | null;
  checklistItemTitle: string | null;
  checklistItemRuleCode: string | null;
  requiredDocuments: string[];
  documents: OfficerDocument[];
  timeline: TimelineEntry[];
  availableActions: string[];
};

export type OfficerAction = "START_REVIEW" | "APPROVE" | "REJECT" | "RAISE_QUERY";

export type OfficerActionInput = {
  action: OfficerAction;
  reasonCode?: string | null;
  comment?: string | null;
};

export type ReasonTemplate = {
  code: string;
  label: string;
  text: string;
};

export type Assignee = {
  id: string;
  fullName: string;
  email: string;
  department: string | null;
  departmentLabel: string;
};

export type BulkAssignInput = {
  applicationIds: string[];
  officerId: string;
};

export type BulkAssignResult = {
  assignedCount: number;
  officerId: string;
  officerName: string;
  applicationIds: string[];
};

export type DepartmentOption = {
  code: string;
  label: string;
};

export type StaffUser = {
  id: string;
  email: string;
  fullName: string;
  roles: string[];
  department: string | null;
  status: string;
};

export type CreateStaffInput = {
  email: string;
  fullName: string;
  password: string;
  role: string;
  department?: string | null;
};

export type ReminderSourceType = "RULE_DUE" | "DOCUMENT_EXPIRY";

export type ReminderStatus =
  | "OVERDUE"
  | "DUE_TODAY"
  | "DUE_SOON"
  | "UPCOMING";

export type CalendarEventStatus = ReminderStatus | "COMPLETED";

export type Reminder = {
  id: string;
  sourceType: ReminderSourceType;
  sourceId: string;
  businessId: string | null;
  title: string;
  dueDate: string;
  remindOn: string;
  daysBefore: number;
  status: ReminderStatus;
};

export type CalendarEvent = {
  id: string;
  kind: ReminderSourceType;
  sourceId: string;
  businessId: string | null;
  businessName: string | null;
  title: string;
  date: string;
  status: CalendarEventStatus;
  daysUntil: number;
};

export type ReminderRunResult = {
  tenantId: string;
  asOf: string;
  sources: number;
  created: number;
  removed: number;
};

export type NotificationDeliveryStatus =
  | "PENDING"
  | "SENT"
  | "RETRYING"
  | "FAILED"
  | "SKIPPED";

export type NotificationDelivery = {
  id: string;
  channel: "EMAIL" | "WHATSAPP" | "IN_APP";
  status: NotificationDeliveryStatus;
  attempts: number;
  maxAttempts: number;
  nextAttemptAt: string | null;
  lastAttemptAt: string | null;
  sentAt: string | null;
  lastError: string | null;
  providerMessageId: string | null;
};

export type NotificationItem = {
  id: string;
  eventType: "REMINDER" | "STATUS_CHANGE" | "QUERY_RAISED";
  subject: string;
  body: string;
  linkPath: string | null;
  read: boolean;
  readAt: string | null;
  createdAt: string;
  deliveries: NotificationDelivery[];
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

