-- Compliance documents stored in S3 (MinIO) and linked to checklist items.

CREATE TABLE documents (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    checklist_item_id UUID REFERENCES checklist_items (id) ON DELETE SET NULL,
    type              TEXT NOT NULL,
    filename          TEXT NOT NULL,
    mime              TEXT NOT NULL,
    size              BIGINT NOT NULL CHECK (size > 0),
    sha256            VARCHAR(64) NOT NULL,
    storage_key       TEXT NOT NULL,
    status            TEXT NOT NULL DEFAULT 'ACTIVE',
    expiry_date       DATE,
    version           INTEGER NOT NULL DEFAULT 1 CHECK (version >= 1),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT documents_status_check
        CHECK (status IN ('ACTIVE', 'SUPERSEDED', 'DELETED')),
    CONSTRAINT documents_sha256_check
        CHECK (sha256 ~ '^[0-9a-f]{64}$')
);

CREATE INDEX documents_tenant_id_idx ON documents (tenant_id);
CREATE INDEX documents_checklist_item_id_idx ON documents (checklist_item_id);
CREATE INDEX documents_tenant_sha256_idx ON documents (tenant_id, sha256);
CREATE INDEX documents_storage_key_idx ON documents (storage_key);

CREATE TRIGGER documents_set_updated_at
    BEFORE UPDATE ON documents
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
