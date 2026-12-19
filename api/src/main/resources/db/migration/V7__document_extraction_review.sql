-- Async document extraction, verification results and human review labels.

ALTER TABLE documents
    ADD COLUMN verification_status TEXT NOT NULL DEFAULT 'PENDING',
    ADD COLUMN extracted_fields JSONB,
    ADD COLUMN confidence JSONB,
    ADD COLUMN verification_reasons JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN review_comment TEXT,
    ADD COLUMN reviewed_by UUID,
    ADD COLUMN reviewed_at TIMESTAMPTZ,
    ADD COLUMN corrected_fields JSONB;

ALTER TABLE documents
    ADD CONSTRAINT documents_verification_status_check
        CHECK (verification_status IN
            ('PENDING', 'PROCESSING', 'VERIFIED', 'NEEDS_REVIEW', 'APPROVED', 'REJECTED'));

CREATE INDEX documents_tenant_verification_status_idx
    ON documents (tenant_id, verification_status);

-- Every correct review action stores the corrected fields as labelled data.
CREATE TABLE document_labels (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    document_id      UUID NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
    doc_type         TEXT NOT NULL,
    labelled_fields  JSONB NOT NULL,
    original_fields  JSONB,
    confidence       JSONB,
    comment          TEXT,
    labelled_by      UUID,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX document_labels_tenant_idx ON document_labels (tenant_id);
CREATE INDEX document_labels_document_idx ON document_labels (document_id);
