-- Application preparation and tracking: applications can be created from a
-- checklist item, carry auto-attached verified documents, and keep comments
-- and query responses for the tracker timeline.

ALTER TABLE applications
    ADD COLUMN checklist_item_id UUID REFERENCES checklist_items (id) ON DELETE SET NULL;

CREATE INDEX applications_checklist_item_id_idx ON applications (checklist_item_id);

-- Verified documents attached to an application (auto-attached on creation or
-- refreshed before submit).
CREATE TABLE application_documents (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id      UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    application_id UUID NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    document_id    UUID NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
    auto_attached  BOOLEAN NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT application_documents_app_doc_key UNIQUE (application_id, document_id)
);

CREATE INDEX application_documents_tenant_id_idx ON application_documents (tenant_id);
CREATE INDEX application_documents_application_id_idx ON application_documents (application_id);
CREATE INDEX application_documents_document_id_idx ON application_documents (document_id);

-- Comments and responses to queries raised during review.
CREATE TABLE application_messages (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id      UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    application_id UUID NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    author_user_id UUID REFERENCES users (id) ON DELETE SET NULL,
    kind           TEXT NOT NULL,
    body           TEXT NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT application_messages_kind_check
        CHECK (kind IN ('COMMENT', 'QUERY_RESPONSE'))
);

CREATE INDEX application_messages_tenant_id_idx ON application_messages (tenant_id);
CREATE INDEX application_messages_application_id_idx ON application_messages (application_id);
