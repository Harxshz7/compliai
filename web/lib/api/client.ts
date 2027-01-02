import type {
  Application,
  ApplicationDetail,
  ApplicationMessage,
  Assignee,
  BulkAssignInput,
  BulkAssignResult,
  Business,
  BusinessInput,
  BusinessOptions,
  CalendarEvent,
  Checklist,
  ChecklistItem,
  ChecklistItemUpdate,
  CreateFromChecklistItemInput,
  CreateStaffInput,
  DepartmentOption,
  DocumentDownload,
  DocumentUploadInput,
  LoginInput,
  NotificationItem,
  OfficerActionInput,
  OfficerQueueItem,
  OfficerReview,
  ReasonTemplate,
  RegisterInput,
  Reminder,
  ReminderRunResult,
  StaffUser,
  TimelineEntry,
  TokenResponse,
  User,
  ValidationReport,
  VaultDocument,
} from "@/lib/api/types";
import {
  ACCESS_TOKEN_COOKIE,
  REFRESH_TOKEN_COOKIE,
  clearTokens,
  readCookie,
  storeTokens,
} from "@/lib/auth/cookies";

const API_BASE = (
  process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080"
).replace(/\/+$/, "");

export class ApiError extends Error {
  readonly status: number;
  readonly fields?: Record<string, string>;

  constructor(status: number, message: string, fields?: Record<string, string>) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.fields = fields;
  }
}

type ApiFetchOptions = {
  /** Send the access token and refresh on 401. Off for login/register. */
  auth?: boolean;
  /** Set to false while retrying, so a failed refresh cannot loop. */
  retryOnUnauthorized?: boolean;
};

export async function apiFetch<T>(
  path: string,
  init: RequestInit = {},
  options: ApiFetchOptions = {},
): Promise<T> {
  const { auth = true, retryOnUnauthorized = true } = options;

  const headers = new Headers(init.headers);
  if (init.body !== undefined && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  if (auth) {
    const accessToken = readCookie(ACCESS_TOKEN_COOKIE);
    if (accessToken) {
      headers.set("Authorization", `Bearer ${accessToken}`);
    }
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE}${path}`, {
      ...init,
      headers,
      cache: "no-store",
    });
  } catch {
    throw new ApiError(0, "Cannot reach the API. Is it running?");
  }

  if (response.status === 401 && auth && retryOnUnauthorized) {
    if (await refreshAccessToken()) {
      return apiFetch<T>(path, init, { auth, retryOnUnauthorized: false });
    }
    clearTokens();
    throw new ApiError(
      401,
      "Your session has expired. Please sign in again.",
    );
  }

  if (!response.ok) {
    throw await toApiError(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

let refreshInFlight: Promise<boolean> | null = null;

/**
 * Exchanges the stored refresh token for a new pair. Concurrent callers share
 * one request, so rotation is never attempted twice in parallel (the API
 * treats refresh-token reuse as theft).
 */
export function refreshAccessToken(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = performRefresh().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

async function performRefresh(): Promise<boolean> {
  const refreshToken = readCookie(REFRESH_TOKEN_COOKIE);
  if (!refreshToken) {
    return false;
  }

  try {
    const response = await fetch(`${API_BASE}/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken }),
      cache: "no-store",
    });
    if (!response.ok) {
      return false;
    }
    const tokens = (await response.json()) as TokenResponse;
    storeTokens(tokens);
    return true;
  } catch {
    return false;
  }
}

async function toApiError(response: Response): Promise<ApiError> {
  let body: unknown;
  try {
    body = await response.json();
  } catch {
    body = undefined;
  }

  const fields =
    isRecord(body) && isRecord(body.fields)
      ? (body.fields as Record<string, string>)
      : undefined;

  const message =
    isRecord(body) && typeof body.message === "string" && body.message
      ? body.message
      : defaultMessage(response.status);

  return new ApiError(response.status, message, fields);
}

function defaultMessage(status: number): string {
  switch (status) {
    case 400:
      return "Please check the details you entered.";
    case 401:
      return "Invalid email or password.";
    case 403:
      return "You do not have permission to do that.";
    case 409:
      return "That email is already registered.";
    case 429:
      return "Too many attempts. Please wait a moment and try again.";
    default:
      return status >= 500
        ? "The API is having trouble. Please try again."
        : "Something went wrong. Please try again.";
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.fields) {
      const first = Object.values(error.fields)[0];
      if (first) {
        return first;
      }
    }
    return error.message;
  }
  return "Something went wrong. Please try again.";
}

async function apiFetchText(
  path: string,
  init: RequestInit = {},
  retryOnUnauthorized = true,
): Promise<string> {
  const headers = new Headers(init.headers);
  const accessToken = readCookie(ACCESS_TOKEN_COOKIE);
  if (accessToken) {
    headers.set("Authorization", `Bearer ${accessToken}`);
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE}${path}`, {
      ...init,
      headers,
      cache: "no-store",
    });
  } catch {
    throw new ApiError(0, "Cannot reach the API. Is it running?");
  }

  if (response.status === 401 && retryOnUnauthorized) {
    if (await refreshAccessToken()) {
      return apiFetchText(path, init, false);
    }
    clearTokens();
    throw new ApiError(
      401,
      "Your session has expired. Please sign in again.",
    );
  }

  if (!response.ok) {
    throw await toApiError(response);
  }
  return response.text();
}

export const notificationsApi = {
  list(): Promise<NotificationItem[]> {
    return apiFetch<NotificationItem[]>("/notifications");
  },

  markRead(id: string): Promise<void> {
    return apiFetch<void>(`/notifications/${id}/read`, { method: "POST" });
  },

  markAllRead(): Promise<void> {
    return apiFetch<void>("/notifications/read-all", { method: "POST" });
  },
};

export const authApi = {
  register(input: RegisterInput): Promise<TokenResponse> {
    return apiFetch<TokenResponse>(
      "/auth/register",
      { method: "POST", body: JSON.stringify(input) },
      { auth: false },
    );
  },

  login(input: LoginInput): Promise<TokenResponse> {
    return apiFetch<TokenResponse>(
      "/auth/login",
      { method: "POST", body: JSON.stringify(input) },
      { auth: false },
    );
  },

  me(): Promise<User> {
    return apiFetch<User>("/me");
  },

  /** Best effort: the caller always clears local tokens afterwards. */
  async logout(): Promise<void> {
    const refreshToken = readCookie(REFRESH_TOKEN_COOKIE);
    if (!refreshToken) {
      return;
    }
    try {
      await apiFetch<void>("/auth/logout", {
        method: "POST",
        body: JSON.stringify({ refreshToken }),
      });
    } catch {
      // Already invalid or the API is unreachable; local sign-out still wins.
    }
  },
};

export const businessesApi = {
  list(): Promise<Business[]> {
    return apiFetch<Business[]>("/businesses");
  },

  get(id: string): Promise<Business> {
    return apiFetch<Business>(`/businesses/${id}`);
  },

  options(): Promise<BusinessOptions> {
    return apiFetch<BusinessOptions>("/businesses/options");
  },

  create(input: BusinessInput): Promise<Business> {
    return apiFetch<Business>("/businesses", {
      method: "POST",
      body: JSON.stringify(input),
    });
  },

  update(id: string, input: BusinessInput): Promise<Business> {
    return apiFetch<Business>(`/businesses/${id}`, {
      method: "PUT",
      body: JSON.stringify(input),
    });
  },
};

export const checklistApi = {
  get(businessId: string): Promise<Checklist> {
    return apiFetch<Checklist>(`/businesses/${businessId}/checklist`);
  },

  updateItem(
    itemId: string,
    input: ChecklistItemUpdate,
  ): Promise<ChecklistItem> {
    return apiFetch<ChecklistItem>(`/checklist-items/${itemId}`, {
      method: "PATCH",
      body: JSON.stringify(input),
    });
  },
};

export const applicationsApi = {
  list(): Promise<Application[]> {
    return apiFetch<Application[]>("/applications");
  },

  detail(id: string): Promise<ApplicationDetail> {
    return apiFetch<ApplicationDetail>(`/applications/${id}/detail`);
  },

  createFromChecklistItem(
    input: CreateFromChecklistItemInput,
  ): Promise<ApplicationDetail> {
    return apiFetch<ApplicationDetail>("/applications/from-checklist-item", {
      method: "POST",
      body: JSON.stringify(input),
    });
  },

  validationReport(id: string): Promise<ValidationReport> {
    return apiFetch<ValidationReport>(`/applications/${id}/validation-report`);
  },

  submit(id: string, comment?: string): Promise<Application> {
    return apiFetch<Application>(`/applications/${id}/submit`, {
      method: "POST",
      body: JSON.stringify(comment ? { comment } : {}),
    });
  },

  timeline(id: string): Promise<TimelineEntry[]> {
    return apiFetch<TimelineEntry[]>(`/applications/${id}/timeline`);
  },

  addComment(id: string, body: string): Promise<ApplicationMessage> {
    return apiFetch<ApplicationMessage>(`/applications/${id}/comments`, {
      method: "POST",
      body: JSON.stringify({ body }),
    });
  },

  respondToQuery(id: string, body: string): Promise<ApplicationMessage> {
    return apiFetch<ApplicationMessage>(`/applications/${id}/query-responses`, {
      method: "POST",
      body: JSON.stringify({ body }),
    });
  },
};

export const officerApi = {
  queue(): Promise<OfficerQueueItem[]> {
    return apiFetch<OfficerQueueItem[]>("/officer/queue");
  },

  review(id: string): Promise<OfficerReview> {
    return apiFetch<OfficerReview>(`/officer/applications/${id}/review`);
  },

  act(id: string, input: OfficerActionInput): Promise<Application> {
    return apiFetch<Application>(`/officer/applications/${id}/actions`, {
      method: "POST",
      body: JSON.stringify(input),
    });
  },

  assignees(): Promise<Assignee[]> {
    return apiFetch<Assignee[]>("/officer/assignees");
  },

  bulkAssign(input: BulkAssignInput): Promise<BulkAssignResult> {
    return apiFetch<BulkAssignResult>("/officer/applications/bulk-assign", {
      method: "POST",
      body: JSON.stringify(input),
    });
  },

  reasonTemplates(): Promise<ReasonTemplate[]> {
    return apiFetch<ReasonTemplate[]>("/officer/reason-templates");
  },
};

export const staffApi = {
  list(): Promise<StaffUser[]> {
    return apiFetch<StaffUser[]>("/staff");
  },

  create(input: CreateStaffInput): Promise<StaffUser> {
    return apiFetch<StaffUser>("/staff", {
      method: "POST",
      body: JSON.stringify(input),
    });
  },

  departments(): Promise<DepartmentOption[]> {
    return apiFetch<DepartmentOption[]>("/departments");
  },
};

export const remindersApi = {
  list(from: string, to: string): Promise<Reminder[]> {
    return apiFetch<Reminder[]>(
      `/reminders?${new URLSearchParams({ from, to }).toString()}`,
    );
  },

  run(): Promise<ReminderRunResult> {
    return apiFetch<ReminderRunResult>("/reminders/run", { method: "POST" });
  },

  events(from: string, to: string): Promise<CalendarEvent[]> {
    return apiFetch<CalendarEvent[]>(
      `/calendar/events?${new URLSearchParams({ from, to }).toString()}`,
    );
  },

  ical(from: string, to: string): Promise<string> {
    return apiFetchText(
      `/calendar.ics?${new URLSearchParams({ from, to }).toString()}`,
    );
  },
};

export const documentsApi = {
  list(params: {
    checklistItemId?: string;
    /** ACTIVE (default), SUPERSEDED or ALL (everything not deleted). */
    status?: "ACTIVE" | "SUPERSEDED" | "ALL";
  } = {}): Promise<VaultDocument[]> {
    const query = new URLSearchParams();
    if (params.checklistItemId) {
      query.set("checklistItemId", params.checklistItemId);
    }
    if (params.status) {
      query.set("status", params.status);
    }
    const suffix = query.toString();
    return apiFetch<VaultDocument[]>(`/documents${suffix ? `?${suffix}` : ""}`);
  },

  upload(
    file: File,
    input: DocumentUploadInput,
    onProgress?: (percent: number) => void,
  ): Promise<VaultDocument> {
    const form = new FormData();
    form.append("file", file);
    form.append("type", input.type);
    if (input.checklistItemId) {
      form.append("checklistItemId", input.checklistItemId);
    }
    if (input.expiryDate) {
      form.append("expiryDate", input.expiryDate);
    }
    return uploadWithProgress<VaultDocument>("/documents", form, onProgress);
  },

  download(id: string): Promise<DocumentDownload> {
    return apiFetch<DocumentDownload>(`/documents/${id}/download`);
  },

  preview(id: string): Promise<DocumentDownload> {
    return apiFetch<DocumentDownload>(`/documents/${id}/preview`);
  },

  versions(id: string): Promise<VaultDocument[]> {
    return apiFetch<VaultDocument[]>(`/documents/${id}/versions`);
  },

  link(id: string, checklistItemId: string | null): Promise<VaultDocument> {
    return apiFetch<VaultDocument>(`/documents/${id}`, {
      method: "PATCH",
      body: JSON.stringify({ checklistItemId }),
    });
  },

  remove(id: string): Promise<void> {
    return apiFetch<void>(`/documents/${id}`, { method: "DELETE" });
  },
};

/** Multipart upload through XHR so the UI can show real upload progress. */
function uploadWithProgress<T>(
  path: string,
  form: FormData,
  onProgress?: (percent: number) => void,
  retried = false,
): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open("POST", `${API_BASE}${path}`);
    const accessToken = readCookie(ACCESS_TOKEN_COOKIE);
    if (accessToken) {
      xhr.setRequestHeader("Authorization", `Bearer ${accessToken}`);
    }
    xhr.upload.onprogress = (event) => {
      if (event.lengthComputable && onProgress) {
        onProgress(Math.round((event.loaded / event.total) * 100));
      }
    };
    xhr.onerror = () => {
      reject(new ApiError(0, "Cannot reach the API. Is it running?"));
    };
    xhr.onload = () => {
      if (xhr.status >= 200 && xhr.status < 300) {
        try {
          resolve(JSON.parse(xhr.responseText) as T);
        } catch {
          reject(new ApiError(xhr.status, "Unexpected response from the API."));
        }
        return;
      }
      if (xhr.status === 401 && !retried) {
        void refreshAccessToken().then((refreshed) => {
          if (!refreshed) {
            clearTokens();
            reject(
              new ApiError(401, "Your session has expired. Please sign in again."),
            );
            return;
          }
          uploadWithProgress<T>(path, form, onProgress, true).then(resolve, reject);
        });
        return;
      }
      let body: unknown;
      try {
        body = JSON.parse(xhr.responseText);
      } catch {
        body = undefined;
      }
      const fields =
        isRecord(body) && isRecord(body.fields)
          ? (body.fields as Record<string, string>)
          : undefined;
      const message =
        isRecord(body) && typeof body.message === "string" && body.message
          ? body.message
          : defaultMessage(xhr.status);
      reject(new ApiError(xhr.status, message, fields));
    };
    xhr.send(form);
  });
}
