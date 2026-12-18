"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import {
  AlertCircle,
  CalendarDays,
  CheckCircle2,
  Clock,
  Download,
  FileImage,
  FileText,
  History,
  LayoutGrid,
  Link2,
  List,
  Loader2,
  RefreshCw,
  Search,
  Trash2,
  Unlink,
  Upload,
  UploadCloud,
  X,
} from "lucide-react";

import { EmptyState } from "@/components/dashboard/page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Select } from "@/components/ui/select";
import {
  businessesApi,
  checklistApi,
  documentsApi,
  errorMessage,
} from "@/lib/api/client";
import type {
  Business,
  Checklist,
  VaultDocument,
  VaultDocumentStatus,
} from "@/lib/api/types";
import {
  ACCEPTED_MIME,
  EXPIRY_FILTERS,
  MAX_UPLOAD_BYTES,
  STATUS_FILTERS,
  expiryLabel,
  expiryState,
  fileKindLabel,
  formatBytes,
  formatDate,
  formatDateTime,
  indexChecklistItems,
  isImageMime,
  isPdfMime,
  linkedItemLabel,
  matchesExpiryFilter,
  matchesStatusFilter,
  type ExpiryFilter,
  type LinkedItemInfo,
  type StatusFilter,
} from "@/lib/documents";
import { cn } from "@/lib/utils";

type DocsState =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; items: VaultDocument[] };

type UploadQueueItem = {
  id: string;
  name: string;
  progress: number;
  state: "uploading" | "done" | "error";
  message?: string;
};

let queueCounter = 0;

export function DocumentsPanel() {
  const [docsState, setDocsState] = useState<DocsState>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [businesses, setBusinesses] = useState<Business[]>([]);
  const [checklists, setChecklists] = useState<Checklist[]>([]);

  const [type, setType] = useState("General");
  const [expiryDate, setExpiryDate] = useState("");
  const [uploadBusinessId, setUploadBusinessId] = useState("");
  const [uploadChecklistItemId, setUploadChecklistItemId] = useState("");
  const [queue, setQueue] = useState<UploadQueueItem[]>([]);
  const [dragActive, setDragActive] = useState(false);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const [query, setQuery] = useState("");
  const [typeFilter, setTypeFilter] = useState("ALL");
  const [statusFilter, setStatusFilter] = useState<StatusFilter>("ACTIVE");
  const [expiryFilter, setExpiryFilter] = useState<ExpiryFilter>("ALL");
  const [view, setView] = useState<"grid" | "list">("grid");

  const [selectedDocId, setSelectedDocId] = useState<string | null>(null);

  // Load documents (active and superseded, so the status filter works).
  useEffect(() => {
    let cancelled = false;
    setDocsState({ status: "loading" });

    documentsApi
      .list({ status: "ALL" })
      .then((items) => {
        if (!cancelled) {
          setDocsState({ status: "ready", items });
        }
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setDocsState({ status: "error", message: errorMessage(error) });
        }
      });

    return () => {
      cancelled = true;
    };
  }, [attempt]);

  // Load businesses and their checklists so documents can link to items.
  useEffect(() => {
    let cancelled = false;

    businessesApi
      .list()
      .then(async (list) => {
        if (cancelled) {
          return;
        }
        setBusinesses(list);
        setUploadBusinessId((current) => current || list[0]?.id || "");
        const loaded = await Promise.all(
          list.map((business) =>
            checklistApi.get(business.id).catch(() => null),
          ),
        );
        if (cancelled) {
          return;
        }
        setChecklists(
          loaded.filter((checklist): checklist is Checklist => checklist !== null),
        );
      })
      .catch(() => {
        // Upload and linking still work without the checklist names.
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const reload = useCallback(() => setAttempt((value) => value + 1), []);

  const docs = docsState.status === "ready" ? docsState.items : [];
  const linkedItems = useMemo(
    () => indexChecklistItems(businesses, checklists),
    [businesses, checklists],
  );

  const uploadChecklist =
    checklists.find((checklist) => checklist.businessId === uploadBusinessId) ??
    null;

  const typeOptions = useMemo(() => {
    const unique = new Set(docs.map((doc) => doc.type));
    return Array.from(unique).sort((a, b) => a.localeCompare(b));
  }, [docs]);

  const uploadedTypes = useMemo(() => {
    const unique = new Set(docs.map((doc) => doc.type));
    return Array.from(unique).sort((a, b) => a.localeCompare(b));
  }, [docs]);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    return docs.filter((doc) => {
      if (!matchesStatusFilter(doc, statusFilter)) {
        return false;
      }
      if (typeFilter !== "ALL" && doc.type !== typeFilter) {
        return false;
      }
      if (!matchesExpiryFilter(doc, expiryFilter)) {
        return false;
      }
      if (!needle) {
        return true;
      }
      const linked = doc.checklistItemId
        ? linkedItems.get(doc.checklistItemId)
        : undefined;
      const haystack = [
        doc.filename,
        doc.type,
        doc.status,
        linked ? linkedItemLabel(linked) : "",
        linked?.businessName ?? "",
      ]
        .join(" ")
        .toLowerCase();
      return haystack.includes(needle);
    });
  }, [docs, query, typeFilter, statusFilter, expiryFilter, linkedItems]);

  const selectedDoc =
    docs.find((doc) => doc.id === selectedDocId) ?? null;

  async function uploadFiles(fileList: FileList | File[]) {
    const files = Array.from(fileList);
    if (files.length === 0) {
      return;
    }
    const trimmedType = type.trim();
    if (!trimmedType) {
      setUploadError("Enter a document type before uploading.");
      return;
    }
    setUploadError(null);

    const targetItem = uploadChecklistItemId || null;
    const targetExpiry = expiryDate || null;

    for (const file of files) {
      const id = `upload-${++queueCounter}`;
      const invalid = validateFile(file);
      if (invalid) {
        setQueue((current) => [
          { id, name: file.name, progress: 0, state: "error", message: invalid },
          ...current,
        ]);
        continue;
      }

      setQueue((current) => [
        { id, name: file.name, progress: 0, state: "uploading" },
        ...current,
      ]);

      try {
        await documentsApi.upload(
          file,
          {
            type: trimmedType,
            checklistItemId: targetItem,
            expiryDate: targetExpiry,
          },
          (percent) => {
            setQueue((current) =>
              current.map((entry) =>
                entry.id === id ? { ...entry, progress: percent } : entry,
              ),
            );
          },
        );
        setQueue((current) =>
          current.map((entry) =>
            entry.id === id ? { ...entry, progress: 100, state: "done" } : entry,
          ),
        );
        reload();
      } catch (error: unknown) {
        setQueue((current) =>
          current.map((entry) =>
            entry.id === id
              ? { ...entry, state: "error", message: errorMessage(error) }
              : entry,
          ),
        );
      }
    }
    if (fileInputRef.current) {
      fileInputRef.current.value = "";
    }
  }

  const hasActiveFilters =
    query.trim() !== "" ||
    typeFilter !== "ALL" ||
    statusFilter !== "ACTIVE" ||
    expiryFilter !== "ALL";

  return (
    <div className="flex flex-col gap-6">
      <section
        aria-label="Upload documents"
        className="rounded-lg border bg-background p-5"
      >
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <div>
            <label
              htmlFor="upload-type"
              className="text-xs font-medium uppercase tracking-wide text-muted-foreground"
            >
              Document type
            </label>
            <Input
              id="upload-type"
              list="upload-type-options"
              className="mt-1.5"
              value={type}
              onChange={(event) => setType(event.target.value)}
              placeholder="e.g. GST Return"
            />
            <datalist id="upload-type-options">
              {uploadedTypes.map((option) => (
                <option key={option} value={option} />
              ))}
            </datalist>
          </div>
          <div>
            <label
              htmlFor="upload-expiry"
              className="text-xs font-medium uppercase tracking-wide text-muted-foreground"
            >
              Expiry date (optional)
            </label>
            <Input
              id="upload-expiry"
              type="date"
              className="mt-1.5"
              value={expiryDate}
              onChange={(event) => setExpiryDate(event.target.value)}
            />
          </div>
          <div>
            <label
              htmlFor="upload-business"
              className="text-xs font-medium uppercase tracking-wide text-muted-foreground"
            >
              Business (optional)
            </label>
            <Select
              id="upload-business"
              className="mt-1.5"
              value={uploadBusinessId}
              onChange={(event) => {
                setUploadBusinessId(event.target.value);
                setUploadChecklistItemId("");
              }}
            >
              <option value="">No business</option>
              {businesses.map((business) => (
                <option key={business.id} value={business.id}>
                  {business.name}
                </option>
              ))}
            </Select>
          </div>
          <div>
            <label
              htmlFor="upload-item"
              className="text-xs font-medium uppercase tracking-wide text-muted-foreground"
            >
              Checklist item (optional)
            </label>
            <Select
              id="upload-item"
              className="mt-1.5"
              value={uploadChecklistItemId}
              onChange={(event) => setUploadChecklistItemId(event.target.value)}
              disabled={!uploadChecklist || uploadChecklist.items.length === 0}
            >
              <option value="">
                {uploadChecklist
                  ? uploadChecklist.items.length === 0
                    ? "No checklist items"
                    : "Not linked"
                  : "Choose a business first"}
              </option>
              {uploadChecklist?.items.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.title ?? item.ruleCode ?? "Checklist item"}
                </option>
              ))}
            </Select>
          </div>
        </div>

        <div
          onDragOver={(event) => {
            event.preventDefault();
            setDragActive(true);
          }}
          onDragLeave={(event) => {
            event.preventDefault();
            setDragActive(false);
          }}
          onDrop={(event) => {
            event.preventDefault();
            setDragActive(false);
            void uploadFiles(event.dataTransfer.files);
          }}
          className={cn(
            "mt-4 rounded-lg border-2 border-dashed p-6 text-center transition-colors",
            dragActive
              ? "border-primary bg-primary/5"
              : "border-border bg-muted/20",
          )}
        >
          <UploadCloud className="mx-auto h-7 w-7 text-muted-foreground" />
          <p className="mt-2 text-sm font-medium">
            Drag and drop files here
          </p>
          <p className="mt-1 text-xs text-muted-foreground">
            PDF, JPG or PNG, up to 10 MB each. Files upload with the type and
            options above.
          </p>
          <input
            ref={fileInputRef}
            id="document-file-input"
            type="file"
            multiple
            accept={ACCEPTED_MIME.join(",")}
            className="sr-only"
            onChange={(event) => {
              if (event.target.files) {
                void uploadFiles(event.target.files);
              }
            }}
          />
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="mt-3"
            onClick={() => fileInputRef.current?.click()}
          >
            <Upload className="mr-1.5 h-4 w-4" />
            Choose files
          </Button>
        </div>

        {uploadError ? (
          <p
            role="alert"
            className="mt-3 flex items-start gap-2 rounded-md border border-destructive/30 bg-background px-3 py-2 text-xs text-destructive"
          >
            <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
            {uploadError}
          </p>
        ) : null}

        {queue.length > 0 ? (
          <ul className="mt-4 space-y-2" aria-label="Upload queue">
            {queue.map((entry) => (
              <li
                key={entry.id}
                className="rounded-md border bg-background px-3 py-2.5 text-sm"
              >
                <div className="flex items-center justify-between gap-3">
                  <span className="flex min-w-0 items-center gap-2">
                    {entry.state === "uploading" ? (
                      <Loader2 className="h-4 w-4 shrink-0 animate-spin text-muted-foreground" />
                    ) : entry.state === "done" ? (
                      <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
                    ) : (
                      <AlertCircle className="h-4 w-4 shrink-0 text-destructive" />
                    )}
                    <span className="truncate">{entry.name}</span>
                  </span>
                  <span className="flex shrink-0 items-center gap-2 text-xs text-muted-foreground">
                    {entry.state === "uploading"
                      ? `${entry.progress}%`
                      : entry.state === "done"
                        ? "Uploaded"
                        : "Failed"}
                    <button
                      type="button"
                      aria-label={`Dismiss ${entry.name}`}
                      onClick={() =>
                        setQueue((current) =>
                          current.filter((item) => item.id !== entry.id),
                        )
                      }
                      className="rounded p-0.5 hover:bg-muted hover:text-foreground"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </span>
                </div>
                {entry.state === "uploading" ? (
                  <div
                    role="progressbar"
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-valuenow={entry.progress}
                    aria-label={`Upload progress for ${entry.name}`}
                    className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-muted"
                  >
                    <div
                      className="h-full rounded-full bg-primary transition-all duration-200"
                      style={{ width: `${entry.progress}%` }}
                    />
                  </div>
                ) : null}
                {entry.state === "error" && entry.message ? (
                  <p className="mt-1 text-xs text-destructive">{entry.message}</p>
                ) : null}
              </li>
            ))}
          </ul>
        ) : null}
      </section>

      <div className="flex flex-col gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <div className="relative min-w-[200px] flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="Search files, types or checklist items"
              aria-label="Search documents"
              className="pl-9"
            />
          </div>
          <div className="w-full sm:w-44">
            <Select
              value={typeFilter}
              onChange={(event) => setTypeFilter(event.target.value)}
              aria-label="Filter by type"
            >
              <option value="ALL">All types</option>
              {typeOptions.map((option) => (
                <option key={option} value={option}>
                  {option}
                </option>
              ))}
            </Select>
          </div>
          <div className="w-full sm:w-40">
            <Select
              value={statusFilter}
              onChange={(event) =>
                setStatusFilter(event.target.value as StatusFilter)
              }
              aria-label="Filter by status"
            >
              {STATUS_FILTERS.map((entry) => (
                <option key={entry.key} value={entry.key}>
                  {entry.label}
                </option>
              ))}
            </Select>
          </div>
          <div className="w-full sm:w-52">
            <Select
              value={expiryFilter}
              onChange={(event) =>
                setExpiryFilter(event.target.value as ExpiryFilter)
              }
              aria-label="Filter by expiry"
            >
              {EXPIRY_FILTERS.map((entry) => (
                <option key={entry.key} value={entry.key}>
                  {entry.label}
                </option>
              ))}
            </Select>
          </div>
          <div
            className="inline-flex overflow-hidden rounded-md border"
            role="group"
            aria-label="View mode"
          >
            <button
              type="button"
              aria-pressed={view === "grid"}
              aria-label="Grid view"
              onClick={() => setView("grid")}
              className={cn(
                "inline-flex h-10 w-10 items-center justify-center transition-colors",
                view === "grid"
                  ? "bg-primary text-primary-foreground"
                  : "bg-background text-muted-foreground hover:bg-muted",
              )}
            >
              <LayoutGrid className="h-4 w-4" />
            </button>
            <button
              type="button"
              aria-pressed={view === "list"}
              aria-label="List view"
              onClick={() => setView("list")}
              className={cn(
                "inline-flex h-10 w-10 items-center justify-center border-l transition-colors",
                view === "list"
                  ? "bg-primary text-primary-foreground"
                  : "bg-background text-muted-foreground hover:bg-muted",
              )}
            >
              <List className="h-4 w-4" />
            </button>
          </div>
        </div>
      </div>

      {docsState.status === "loading" ? (
        <VaultSkeleton />
      ) : docsState.status === "error" ? (
        <ErrorPanel
          title="Could not load documents"
          message={docsState.message}
          onRetry={reload}
        />
      ) : docs.length === 0 ? (
        <EmptyState
          title="No documents yet"
          description="Drop a PDF, JPG or PNG above to add it to the vault."
        />
      ) : filtered.length === 0 ? (
        <EmptyState
          title="No documents match these filters"
          description="Change the search text, type, status or expiry filter to see more files."
          action={
            hasActiveFilters ? (
              <Button
                variant="outline"
                className="mt-4"
                onClick={() => {
                  setQuery("");
                  setTypeFilter("ALL");
                  setStatusFilter("ACTIVE");
                  setExpiryFilter("ALL");
                }}
              >
                Clear filters
              </Button>
            ) : undefined
          }
        />
      ) : view === "grid" ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {filtered.map((doc) => (
            <DocumentCard
              key={doc.id}
              doc={doc}
              linkedInfo={
                doc.checklistItemId
                  ? linkedItems.get(doc.checklistItemId)
                  : undefined
              }
              onOpen={() => setSelectedDocId(doc.id)}
            />
          ))}
        </div>
      ) : (
        <div className="overflow-hidden rounded-lg border bg-background">
          <ul className="divide-y">
            {filtered.map((doc) => (
              <DocumentRow
                key={doc.id}
                doc={doc}
                linkedInfo={
                  doc.checklistItemId
                    ? linkedItems.get(doc.checklistItemId)
                    : undefined
                }
                onOpen={() => setSelectedDocId(doc.id)}
              />
            ))}
          </ul>
        </div>
      )}

      {selectedDoc ? (
        <DocumentModal
          doc={selectedDoc}
          businesses={businesses}
          checklists={checklists}
          linkedItems={linkedItems}
          onClose={() => setSelectedDocId(null)}
          onChanged={reload}
          onDeleted={() => {
            setSelectedDocId(null);
            reload();
          }}
        />
      ) : null}
    </div>
  );
}

function validateFile(file: File): string | null {
  if (!(ACCEPTED_MIME as readonly string[]).includes(file.type)) {
    return "Only PDF, JPG and PNG files are allowed.";
  }
  if (file.size === 0) {
    return "The file is empty.";
  }
  if (file.size > MAX_UPLOAD_BYTES) {
    return "File must be 10 MB or smaller.";
  }
  return null;
}

function FileBadge({ mime }: { mime: string }) {
  return (
    <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-md border bg-muted/40 text-muted-foreground">
      {isImageMime(mime) ? (
        <FileImage className="h-5 w-5" />
      ) : (
        <FileText className="h-5 w-5" />
      )}
    </span>
  );
}

function StatusChip({ status }: { status: VaultDocumentStatus }) {
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1 whitespace-nowrap rounded-full border px-2 py-0.5 text-[11px] font-medium",
        status === "ACTIVE"
          ? "border-emerald-200 bg-emerald-50 text-emerald-700"
          : status === "SUPERSEDED"
            ? "border-slate-200 bg-slate-50 text-slate-700"
            : "border-border bg-muted text-muted-foreground",
      )}
    >
      {status === "ACTIVE" ? <CheckCircle2 className="h-3 w-3" /> : null}
      {status.charAt(0) + status.slice(1).toLowerCase()}
    </span>
  );
}

function ExpiryChip({ doc }: { doc: VaultDocument }) {
  const state = expiryState(doc);
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1 whitespace-nowrap rounded-full border px-2 py-0.5 text-[11px] font-medium",
        state === "EXPIRED"
          ? "border-red-200 bg-red-50 text-red-700"
          : state === "EXPIRING"
            ? "border-amber-200 bg-amber-50 text-amber-800"
            : state === "VALID"
              ? "border-emerald-200 bg-emerald-50 text-emerald-700"
              : "border-border bg-muted text-muted-foreground",
      )}
    >
      {state === "EXPIRED" || state === "EXPIRING" ? (
        <Clock className="h-3 w-3" />
      ) : state === "VALID" ? (
        <CalendarDays className="h-3 w-3" />
      ) : null}
      {expiryLabel(doc)}
    </span>
  );
}

function DocumentCard({
  doc,
  linkedInfo,
  onOpen,
}: {
  doc: VaultDocument;
  linkedInfo?: LinkedItemInfo;
  onOpen: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onOpen}
      className="flex flex-col gap-3 rounded-lg border bg-background p-4 text-left transition-colors hover:bg-muted/30"
    >
      <span className="flex items-start gap-3">
        <FileBadge mime={doc.mime} />
        <span className="min-w-0 flex-1">
          <span className="block truncate text-sm font-medium">
            {doc.filename}
          </span>
          <span className="mt-0.5 block truncate text-xs text-muted-foreground">
            {doc.type} · v{doc.version} · {formatBytes(doc.size)} ·{" "}
            {fileKindLabel(doc.mime)}
          </span>
        </span>
      </span>
      <span className="flex flex-wrap items-center gap-1.5">
        <StatusChip status={doc.status} />
        <ExpiryChip doc={doc} />
      </span>
      <span className="text-xs text-muted-foreground">
        {linkedInfo ? (
          <span className="inline-flex items-center gap-1">
            <Link2 className="h-3.5 w-3.5" />
            {linkedItemLabel(linkedInfo)}
          </span>
        ) : (
          "Not linked to a checklist item"
        )}
      </span>
      <span className="text-xs text-muted-foreground">
        Uploaded {formatDate(doc.createdAt)}
      </span>
    </button>
  );
}

function DocumentRow({
  doc,
  linkedInfo,
  onOpen,
}: {
  doc: VaultDocument;
  linkedInfo?: LinkedItemInfo;
  onOpen: () => void;
}) {
  return (
    <li>
      <button
        type="button"
        onClick={onOpen}
        className="flex w-full flex-wrap items-center gap-3 px-4 py-3 text-left transition-colors hover:bg-muted/30"
      >
        <FileBadge mime={doc.mime} />
        <span className="min-w-0 flex-1">
          <span className="block truncate text-sm font-medium">
            {doc.filename}
          </span>
          <span className="mt-0.5 block truncate text-xs text-muted-foreground">
            {doc.type} · v{doc.version} · {formatBytes(doc.size)}
          </span>
        </span>
        <span className="hidden min-w-0 max-w-[180px] flex-1 truncate text-xs text-muted-foreground md:block">
          {linkedInfo ? linkedItemLabel(linkedInfo) : "Not linked"}
        </span>
        <span className="flex flex-wrap items-center gap-1.5">
          <StatusChip status={doc.status} />
          <ExpiryChip doc={doc} />
        </span>
        <span className="w-full text-xs text-muted-foreground sm:w-auto">
          {formatDate(doc.createdAt)}
        </span>
      </button>
    </li>
  );
}

function DocumentModal({
  doc,
  businesses,
  checklists,
  linkedItems,
  onClose,
  onChanged,
  onDeleted,
}: {
  doc: VaultDocument;
  businesses: Business[];
  checklists: Checklist[];
  linkedItems: Map<string, LinkedItemInfo>;
  onClose: () => void;
  onChanged: () => void;
  onDeleted: () => void;
}) {
  const [viewedDoc, setViewedDoc] = useState<VaultDocument>(doc);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [previewError, setPreviewError] = useState<string | null>(null);
  const [previewLoading, setPreviewLoading] = useState(true);
  const [versions, setVersions] = useState<VaultDocument[]>([]);
  const [versionsError, setVersionsError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [downloading, setDownloading] = useState(false);

  const [linkBusinessId, setLinkBusinessId] = useState(
    doc.checklistItemId
      ? (linkedItems.get(doc.checklistItemId)?.businessId ??
          businesses[0]?.id ??
          "")
      : (businesses[0]?.id ?? ""),
  );
  const [linkItemId, setLinkItemId] = useState(doc.checklistItemId ?? "");
  const [linking, setLinking] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const linkedInfo = viewedDoc.checklistItemId
    ? linkedItems.get(viewedDoc.checklistItemId)
    : undefined;

  useEffect(() => {
    setViewedDoc(doc);
    setLinkBusinessId(
      doc.checklistItemId
        ? (linkedItems.get(doc.checklistItemId)?.businessId ??
            businesses[0]?.id ??
            "")
        : (businesses[0]?.id ?? ""),
    );
    setLinkItemId(doc.checklistItemId ?? "");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [doc.id]);

  // Close on Escape.
  useEffect(() => {
    function onKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        onClose();
      }
    }
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [onClose]);

  // Fetch a signed preview URL for the viewed version.
  useEffect(() => {
    let cancelled = false;
    setPreviewLoading(true);
    setPreviewError(null);
    setPreviewUrl(null);

    documentsApi
      .preview(viewedDoc.id)
      .then((result) => {
        if (!cancelled) {
          setPreviewUrl(result.url);
          setPreviewLoading(false);
        }
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setPreviewError(errorMessage(error));
          setPreviewLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [viewedDoc.id]);

  // Fetch the version history for this document family.
  const loadVersions = useCallback(() => {
    let cancelled = false;
    setVersionsError(null);
    documentsApi
      .versions(doc.id)
      .then((items) => {
        if (!cancelled) {
          setVersions(items);
        }
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setVersionsError(errorMessage(error));
        }
      });
    return () => {
      cancelled = true;
    };
  }, [doc.id]);

  useEffect(() => loadVersions(), [loadVersions]);

  async function download() {
    setActionError(null);
    setDownloading(true);
    try {
      const result = await documentsApi.download(viewedDoc.id);
      window.open(result.url, "_blank", "noopener");
    } catch (error: unknown) {
      setActionError(errorMessage(error));
    } finally {
      setDownloading(false);
    }
  }

  async function linkToItem(checklistItemId: string | null) {
    setActionError(null);
    setLinking(true);
    try {
      const updated = await documentsApi.link(doc.id, checklistItemId);
      setViewedDoc((current) => ({
        ...current,
        checklistItemId: updated.checklistItemId,
      }));
      if (checklistItemId) {
        const info = linkedItems.get(checklistItemId);
        if (info) {
          setLinkBusinessId(info.businessId);
        }
        setLinkItemId(checklistItemId);
      } else {
        setLinkItemId("");
      }
      onChanged();
      loadVersions();
    } catch (error: unknown) {
      setActionError(errorMessage(error));
    } finally {
      setLinking(false);
    }
  }

  async function remove() {
    if (deleting) {
      return;
    }
    setActionError(null);
    setDeleting(true);
    try {
      await documentsApi.remove(doc.id);
      onDeleted();
    } catch (error: unknown) {
      setActionError(errorMessage(error));
      setDeleting(false);
    }
  }

  const linkChecklist =
    checklists.find((checklist) => checklist.businessId === linkBusinessId) ??
    null;

  return (
    <div className="fixed inset-0 z-40 flex items-center justify-center p-4">
      <button
        type="button"
        aria-label="Close document preview"
        onClick={onClose}
        className="absolute inset-0 bg-black/40 backdrop-blur-[1px]"
      />
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="document-modal-title"
        className="relative z-50 flex max-h-[92vh] w-full max-w-5xl flex-col overflow-hidden rounded-lg border bg-background shadow-xl"
      >
        <header className="flex items-start justify-between gap-3 border-b px-5 py-4">
          <div className="min-w-0">
            <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
              {viewedDoc.type} · version {viewedDoc.version}
            </p>
            <h2
              id="document-modal-title"
              className="mt-1 truncate text-base font-semibold"
            >
              {viewedDoc.filename}
            </h2>
            <div className="mt-2 flex flex-wrap items-center gap-1.5">
              <StatusChip status={viewedDoc.status} />
              <ExpiryChip doc={viewedDoc} />
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="rounded-md p-1 text-muted-foreground hover:bg-muted hover:text-foreground"
          >
            <X className="h-4 w-4" />
          </button>
        </header>

        <div className="grid flex-1 gap-0 overflow-y-auto md:grid-cols-[1.4fr_1fr]">
          <section
            aria-label="Preview"
            className="flex min-h-[320px] flex-col border-b bg-muted/20 md:border-b-0 md:border-r"
          >
            <div className="flex items-center justify-between gap-2 border-b bg-background px-4 py-2.5">
              <span className="text-sm font-medium">Preview</span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => void download()}
                disabled={downloading}
              >
                {downloading ? (
                  <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                ) : (
                  <Download className="mr-1.5 h-4 w-4" />
                )}
                Download
              </Button>
            </div>
            <div className="flex flex-1 items-center justify-center p-3">
              {previewLoading ? (
                <div className="flex flex-col items-center gap-2 py-12 text-sm text-muted-foreground">
                  <Loader2 className="h-5 w-5 animate-spin" />
                  Loading preview
                </div>
              ) : previewError ? (
                <div
                  role="alert"
                  className="max-w-sm rounded-md border border-destructive/30 bg-background p-4 text-center text-sm text-destructive"
                >
                  <AlertCircle className="mx-auto mb-2 h-5 w-5" />
                  {previewError}
                </div>
              ) : previewUrl && isImageMime(viewedDoc.mime) ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={previewUrl}
                  alt={`Preview of ${viewedDoc.filename}`}
                  className="max-h-[56vh] w-auto max-w-full rounded-md border bg-background object-contain"
                />
              ) : previewUrl && isPdfMime(viewedDoc.mime) ? (
                <iframe
                  src={previewUrl}
                  title={`Preview of ${viewedDoc.filename}`}
                  className="h-[56vh] w-full rounded-md border bg-background"
                />
              ) : (
                <div className="py-12 text-sm text-muted-foreground">
                  Preview is not available for this file type.
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    className="mt-3"
                    onClick={() => void download()}
                  >
                    <Download className="mr-1.5 h-4 w-4" />
                    Download file
                  </Button>
                </div>
              )}
            </div>
          </section>

          <section className="flex flex-col gap-5 p-5">
            <dl className="grid grid-cols-2 gap-3 rounded-lg border bg-muted/20 p-4 text-sm">
              <div>
                <dt className="text-xs text-muted-foreground">Size</dt>
                <dd className="mt-0.5 font-medium">
                  {formatBytes(viewedDoc.size)}
                </dd>
              </div>
              <div>
                <dt className="text-xs text-muted-foreground">Format</dt>
                <dd className="mt-0.5 font-medium">
                  {fileKindLabel(viewedDoc.mime)}
                </dd>
              </div>
              <div>
                <dt className="text-xs text-muted-foreground">Expiry</dt>
                <dd className="mt-0.5 font-medium">
                  {viewedDoc.expiryDate
                    ? formatDate(viewedDoc.expiryDate)
                    : "No expiry date"}
                </dd>
              </div>
              <div>
                <dt className="text-xs text-muted-foreground">Version</dt>
                <dd className="mt-0.5 font-medium">v{viewedDoc.version}</dd>
              </div>
              <div className="col-span-2">
                <dt className="text-xs text-muted-foreground">Uploaded</dt>
                <dd className="mt-0.5 font-medium">
                  {formatDateTime(viewedDoc.createdAt)}
                </dd>
              </div>
            </dl>

            <section>
              <h3 className="flex items-center gap-1.5 text-sm font-semibold">
                <Link2 className="h-4 w-4" />
                Linked checklist item
              </h3>
              {linkedInfo ? (
                <p className="mt-2 rounded-md border bg-background px-3 py-2 text-sm">
                  <span className="block font-medium">
                    {linkedItemLabel(linkedInfo)}
                  </span>
                  <span className="mt-0.5 block text-xs text-muted-foreground">
                    {linkedInfo.businessName}
                  </span>
                </p>
              ) : (
                <p className="mt-2 text-sm text-muted-foreground">
                  This document is not linked to a checklist item.
                </p>
              )}

              {businesses.length === 0 ? (
                <p className="mt-3 text-xs text-muted-foreground">
                  Add a business with a checklist to link documents.
                </p>
              ) : (
                <div className="mt-3 space-y-2">
                  <div>
                    <label
                      htmlFor="link-business"
                      className="text-xs font-medium text-muted-foreground"
                    >
                      Business
                    </label>
                    <Select
                      id="link-business"
                      className="mt-1"
                      value={linkBusinessId}
                      onChange={(event) => {
                        setLinkBusinessId(event.target.value);
                        setLinkItemId("");
                      }}
                    >
                      {businesses.map((business) => (
                        <option key={business.id} value={business.id}>
                          {business.name}
                        </option>
                      ))}
                    </Select>
                  </div>
                  <div>
                    <label
                      htmlFor="link-item"
                      className="text-xs font-medium text-muted-foreground"
                    >
                      Checklist item
                    </label>
                    <Select
                      id="link-item"
                      className="mt-1"
                      value={linkItemId}
                      onChange={(event) => setLinkItemId(event.target.value)}
                      disabled={
                        !linkChecklist || linkChecklist.items.length === 0
                      }
                    >
                      <option value="">
                        {linkChecklist
                          ? linkChecklist.items.length === 0
                            ? "No checklist items"
                            : "Choose an item"
                          : "Loading checklist"}
                      </option>
                      {linkChecklist?.items.map((item) => (
                        <option key={item.id} value={item.id}>
                          {item.title ?? item.ruleCode ?? "Checklist item"}
                        </option>
                      ))}
                    </Select>
                  </div>
                  <div className="flex flex-wrap gap-2">
                    <Button
                      type="button"
                      size="sm"
                      disabled={!linkItemId || linking}
                      onClick={() => void linkToItem(linkItemId)}
                    >
                      {linking ? (
                        <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                      ) : (
                        <Link2 className="mr-1.5 h-4 w-4" />
                      )}
                      Link to item
                    </Button>
                    {viewedDoc.checklistItemId ? (
                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        disabled={linking}
                        onClick={() => void linkToItem(null)}
                      >
                        <Unlink className="mr-1.5 h-4 w-4" />
                        Unlink
                      </Button>
                    ) : null}
                  </div>
                </div>
              )}
            </section>

            <section>
              <h3 className="flex items-center gap-1.5 text-sm font-semibold">
                <History className="h-4 w-4" />
                Version history
              </h3>
              {versionsError ? (
                <p role="alert" className="mt-2 text-xs text-destructive">
                  {versionsError}
                </p>
              ) : versions.length === 0 ? (
                <p className="mt-2 text-sm text-muted-foreground">
                  Loading versions
                </p>
              ) : (
                <ul className="mt-2 space-y-1.5">
                  {versions.map((version) => {
                    const viewing = version.id === viewedDoc.id;
                    return (
                      <li key={version.id}>
                        <button
                          type="button"
                          onClick={() => setViewedDoc(version)}
                          aria-pressed={viewing}
                          className={cn(
                            "flex w-full items-center justify-between gap-3 rounded-md border px-3 py-2 text-left text-sm transition-colors",
                            viewing
                              ? "border-primary bg-primary/5"
                              : "bg-background hover:bg-muted/40",
                          )}
                        >
                          <span className="min-w-0">
                            <span className="block font-medium">
                              Version {version.version}
                              {version.id === doc.id ? " (latest)" : ""}
                            </span>
                            <span className="block truncate text-xs text-muted-foreground">
                              {version.filename} ·{" "}
                              {formatDateTime(version.createdAt)}
                            </span>
                          </span>
                          <StatusChip status={version.status} />
                        </button>
                      </li>
                    );
                  })}
                </ul>
              )}
              <p className="mt-2 text-xs text-muted-foreground">
                Upload a new file with the same type{" "}
                {doc.checklistItemId ? "and checklist item" : "and no checklist item"}{" "}
                to create the next version.
              </p>
            </section>

            {actionError ? (
              <p
                role="alert"
                className="flex items-start gap-2 rounded-md border border-destructive/30 bg-background px-3 py-2 text-xs text-destructive"
              >
                <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                {actionError}
              </p>
            ) : null}

            <div className="mt-auto flex items-center justify-between gap-2 border-t pt-4">
              <Button asChild variant="outline" size="sm">
                <Link href="/dashboard/checklist">Open checklist</Link>
              </Button>
              <Button
                type="button"
                variant="destructive"
                size="sm"
                disabled={deleting}
                onClick={() => void remove()}
              >
                {deleting ? (
                  <Loader2 className="mr-1.5 h-4 w-4 animate-spin" />
                ) : (
                  <Trash2 className="mr-1.5 h-4 w-4" />
                )}
                Delete
              </Button>
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}

function ErrorPanel({
  title,
  message,
  onRetry,
}: {
  title: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div
      role="alert"
      className="rounded-lg border border-destructive/30 bg-background p-8 text-center"
    >
      <AlertCircle className="mx-auto h-5 w-5 text-destructive" />
      <p className="mt-3 text-sm font-medium">{title}</p>
      <p className="mt-1 text-sm text-muted-foreground">{message}</p>
      {onRetry ? (
        <Button variant="outline" className="mt-4" onClick={onRetry}>
          <RefreshCw className="mr-1.5 h-4 w-4" />
          Try again
        </Button>
      ) : null}
    </div>
  );
}

function VaultSkeleton() {
  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {Array.from({ length: 6 }).map((_, index) => (
        <div
          key={index}
          className="flex flex-col gap-3 rounded-lg border bg-background p-4"
        >
          <div className="flex gap-3">
            <div className="h-10 w-10 animate-pulse rounded-md bg-muted" />
            <div className="flex-1 space-y-2">
              <div className="h-4 w-3/4 animate-pulse rounded bg-muted" />
              <div className="h-3 w-1/2 animate-pulse rounded bg-muted" />
            </div>
          </div>
          <div className="h-5 w-28 animate-pulse rounded-full bg-muted" />
          <div className="h-3 w-2/3 animate-pulse rounded bg-muted" />
        </div>
      ))}
    </div>
  );
}
