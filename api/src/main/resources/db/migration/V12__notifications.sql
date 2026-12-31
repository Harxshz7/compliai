-- Notification service: per-user notification records, per-channel deliveries
-- with retry state, user channel preferences and unsubscribe tokens.
-- Also adds an optional phone number for the WhatsApp channel.

ALTER TABLE users ADD COLUMN phone TEXT;

CREATE TABLE notifications (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    event_type  TEXT NOT NULL,
    subject     TEXT NOT NULL,
    body        TEXT NOT NULL,
    link_path   TEXT,
    dedupe_key  TEXT,
    read_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT notifications_event_type_check
        CHECK (event_type IN ('REMINDER', 'STATUS_CHANGE', 'QUERY_RAISED'))
);

CREATE INDEX notifications_tenant_id_idx ON notifications (tenant_id);
CREATE INDEX notifications_user_idx ON notifications (tenant_id, user_id, created_at DESC);
CREATE UNIQUE INDEX notifications_user_dedupe_key
    ON notifications (user_id, dedupe_key) WHERE dedupe_key IS NOT NULL;

CREATE TRIGGER notifications_set_updated_at
    BEFORE UPDATE ON notifications
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE notification_deliveries (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    notification_id     UUID NOT NULL REFERENCES notifications (id) ON DELETE CASCADE,
    user_id             UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    channel             TEXT NOT NULL,
    status              TEXT NOT NULL DEFAULT 'PENDING',
    attempts            INTEGER NOT NULL DEFAULT 0,
    max_attempts        INTEGER NOT NULL DEFAULT 5,
    next_attempt_at     TIMESTAMPTZ,
    last_attempt_at     TIMESTAMPTZ,
    sent_at             TIMESTAMPTZ,
    last_error          TEXT,
    provider_message_id TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT notification_deliveries_channel_check
        CHECK (channel IN ('EMAIL', 'WHATSAPP', 'IN_APP')),
    CONSTRAINT notification_deliveries_status_check
        CHECK (status IN ('PENDING', 'SENT', 'RETRYING', 'FAILED', 'SKIPPED')),
    CONSTRAINT notification_deliveries_notification_channel_key
        UNIQUE (notification_id, channel)
);

CREATE INDEX notification_deliveries_tenant_id_idx ON notification_deliveries (tenant_id);
CREATE INDEX notification_deliveries_notification_idx
    ON notification_deliveries (tenant_id, notification_id);
CREATE INDEX notification_deliveries_due_idx
    ON notification_deliveries (status, next_attempt_at);

CREATE TRIGGER notification_deliveries_set_updated_at
    BEFORE UPDATE ON notification_deliveries
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE notification_preferences (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    event_type  TEXT NOT NULL,
    channel     TEXT NOT NULL,
    enabled     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT notification_preferences_event_type_check
        CHECK (event_type IN ('REMINDER', 'STATUS_CHANGE', 'QUERY_RAISED')),
    CONSTRAINT notification_preferences_channel_check
        CHECK (channel IN ('EMAIL', 'WHATSAPP', 'IN_APP')),
    CONSTRAINT notification_preferences_user_event_channel_key
        UNIQUE (user_id, event_type, channel)
);

CREATE INDEX notification_preferences_tenant_id_idx ON notification_preferences (tenant_id);

CREATE TRIGGER notification_preferences_set_updated_at
    BEFORE UPDATE ON notification_preferences
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE notification_unsubscribe_tokens (
    token       TEXT PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT notification_unsubscribe_tokens_user_key UNIQUE (user_id)
);

CREATE INDEX notification_unsubscribe_tokens_tenant_id_idx
    ON notification_unsubscribe_tokens (tenant_id);
