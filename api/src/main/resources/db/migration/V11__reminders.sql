-- Reminders for rule due dates and document renewals.
-- One row per source, due date and lead time (30/15/7/1 days before).
-- The unique constraint makes a re-run of the scheduler idempotent.

CREATE TABLE reminders (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    source_type TEXT NOT NULL,
    source_id   UUID NOT NULL,
    business_id UUID REFERENCES businesses (id) ON DELETE CASCADE,
    title       TEXT NOT NULL,
    due_date    DATE NOT NULL,
    remind_on   DATE NOT NULL,
    days_before INTEGER NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT reminders_source_type_check
        CHECK (source_type IN ('RULE_DUE', 'DOCUMENT_EXPIRY')),
    CONSTRAINT reminders_days_before_check
        CHECK (days_before IN (30, 15, 7, 1)),
    CONSTRAINT reminders_source_key
        UNIQUE (tenant_id, source_type, source_id, due_date, days_before)
);

CREATE INDEX reminders_tenant_id_idx ON reminders (tenant_id);
CREATE INDEX reminders_tenant_remind_on_idx ON reminders (tenant_id, remind_on);
CREATE INDEX reminders_source_idx ON reminders (tenant_id, source_type, source_id);

CREATE TRIGGER reminders_set_updated_at
    BEFORE UPDATE ON reminders
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
