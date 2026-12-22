-- State-machine workflow engine configured from database tables.
-- Definitions, states and transitions are global configuration. Applications
-- are tenant-scoped instances that move through the states.

CREATE TABLE workflow_definitions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code        TEXT NOT NULL,
    name        TEXT NOT NULL,
    description TEXT,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT workflow_definitions_code_key UNIQUE (code)
);

CREATE TRIGGER workflow_definitions_set_updated_at
    BEFORE UPDATE ON workflow_definitions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- states (per definition). sla_hours is the time allowed in the state;
-- terminal states have no SLA.
-- ---------------------------------------------------------------------------
CREATE TABLE states (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_definition_id UUID NOT NULL REFERENCES workflow_definitions (id) ON DELETE CASCADE,
    code                   TEXT NOT NULL,
    name                   TEXT NOT NULL,
    initial                BOOLEAN NOT NULL DEFAULT FALSE,
    terminal               BOOLEAN NOT NULL DEFAULT FALSE,
    sla_hours              INTEGER CHECK (sla_hours IS NULL OR sla_hours > 0),
    sort_order             INTEGER NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT states_definition_code_key UNIQUE (workflow_definition_id, code)
);

CREATE INDEX states_workflow_definition_id_idx ON states (workflow_definition_id);

CREATE TRIGGER states_set_updated_at
    BEFORE UPDATE ON states
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- transitions: allowed_roles and guards are arrays of codes configured per
-- edge. Every edge names the domain event it emits.
-- ---------------------------------------------------------------------------
CREATE TABLE transitions (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_definition_id UUID NOT NULL REFERENCES workflow_definitions (id) ON DELETE CASCADE,
    from_state_id          UUID NOT NULL REFERENCES states (id) ON DELETE CASCADE,
    to_state_id            UUID NOT NULL REFERENCES states (id) ON DELETE CASCADE,
    code                   TEXT NOT NULL,
    event_type             TEXT NOT NULL,
    allowed_roles          JSONB NOT NULL DEFAULT '[]'::jsonb,
    guards                 JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT transitions_definition_from_to_key
        UNIQUE (workflow_definition_id, from_state_id, to_state_id)
);

CREATE INDEX transitions_workflow_definition_id_idx ON transitions (workflow_definition_id);
CREATE INDEX transitions_from_state_id_idx ON transitions (from_state_id);
CREATE INDEX transitions_to_state_id_idx ON transitions (to_state_id);

CREATE TRIGGER transitions_set_updated_at
    BEFORE UPDATE ON transitions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- applications: tenant-scoped workflow instances.
-- state_entered_at and sla_due_at are the per-state SLA timer.
-- ---------------------------------------------------------------------------
CREATE TABLE applications (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id              UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    workflow_definition_id UUID NOT NULL REFERENCES workflow_definitions (id),
    business_id            UUID REFERENCES businesses (id) ON DELETE SET NULL,
    title                  TEXT NOT NULL,
    current_state_id       UUID NOT NULL REFERENCES states (id),
    state_entered_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    sla_due_at             TIMESTAMPTZ,
    sla_breached_at        TIMESTAMPTZ,
    created_by             UUID,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX applications_tenant_id_idx ON applications (tenant_id);
CREATE INDEX applications_tenant_state_idx ON applications (tenant_id, current_state_id);
CREATE INDEX applications_sla_due_idx ON applications (sla_due_at)
    WHERE sla_due_at IS NOT NULL;

CREATE TRIGGER applications_set_updated_at
    BEFORE UPDATE ON applications
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Seed the default compliance application workflow:
-- DRAFT -> SUBMITTED -> UNDER_REVIEW -> QUERY_RAISED <-> RESUBMITTED
-- UNDER_REVIEW -> APPROVED | REJECTED
-- ---------------------------------------------------------------------------
INSERT INTO workflow_definitions (id, code, name, description)
VALUES (
    'f0000000-0000-0000-0000-000000000001',
    'APPLICATION',
    'Compliance application',
    'Default application review flow with query and resubmission cycle.'
);

INSERT INTO states (id, workflow_definition_id, code, name, initial, terminal, sla_hours, sort_order)
VALUES
    ('a0000000-0000-0000-0000-000000000001', 'f0000000-0000-0000-0000-000000000001', 'DRAFT', 'Draft', TRUE, FALSE, 168, 1),
    ('a0000000-0000-0000-0000-000000000002', 'f0000000-0000-0000-0000-000000000001', 'SUBMITTED', 'Submitted', FALSE, FALSE, 24, 2),
    ('a0000000-0000-0000-0000-000000000003', 'f0000000-0000-0000-0000-000000000001', 'UNDER_REVIEW', 'Under Review', FALSE, FALSE, 48, 3),
    ('a0000000-0000-0000-0000-000000000004', 'f0000000-0000-0000-0000-000000000001', 'QUERY_RAISED', 'Query Raised', FALSE, FALSE, 168, 4),
    ('a0000000-0000-0000-0000-000000000005', 'f0000000-0000-0000-0000-000000000001', 'RESUBMITTED', 'Resubmitted', FALSE, FALSE, 24, 5),
    ('a0000000-0000-0000-0000-000000000006', 'f0000000-0000-0000-0000-000000000001', 'APPROVED', 'Approved', FALSE, TRUE, NULL, 6),
    ('a0000000-0000-0000-0000-000000000007', 'f0000000-0000-0000-0000-000000000001', 'REJECTED', 'Rejected', FALSE, TRUE, NULL, 7);

INSERT INTO transitions (
    id, workflow_definition_id, from_state_id, to_state_id, code, event_type, allowed_roles, guards
) VALUES
    (
        'b0000000-0000-0000-0000-000000000001',
        'f0000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000002',
        'SUBMIT',
        'APPLICATION_SUBMITTED',
        '["BUSINESS_OWNER", "ADMIN"]'::jsonb,
        '["ALL_REQUIRED_DOCUMENTS_VERIFIED"]'::jsonb
    ),
    (
        'b0000000-0000-0000-0000-000000000002',
        'f0000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000002',
        'a0000000-0000-0000-0000-000000000003',
        'START_REVIEW',
        'APPLICATION_REVIEW_STARTED',
        '["OFFICER", "COMPLIANCE_MANAGER", "ADMIN"]'::jsonb,
        '[]'::jsonb
    ),
    (
        'b0000000-0000-0000-0000-000000000003',
        'f0000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000003',
        'a0000000-0000-0000-0000-000000000004',
        'RAISE_QUERY',
        'APPLICATION_QUERY_RAISED',
        '["OFFICER", "DEPT_HEAD", "ADMIN"]'::jsonb,
        '[]'::jsonb
    ),
    (
        'b0000000-0000-0000-0000-000000000004',
        'f0000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000003',
        'a0000000-0000-0000-0000-000000000006',
        'APPROVE',
        'APPLICATION_APPROVED',
        '["OFFICER", "DEPT_HEAD", "ADMIN"]'::jsonb,
        '["ALL_REQUIRED_DOCUMENTS_VERIFIED"]'::jsonb
    ),
    (
        'b0000000-0000-0000-0000-000000000005',
        'f0000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000003',
        'a0000000-0000-0000-0000-000000000007',
        'REJECT',
        'APPLICATION_REJECTED',
        '["OFFICER", "DEPT_HEAD", "ADMIN"]'::jsonb,
        '[]'::jsonb
    ),
    (
        'b0000000-0000-0000-0000-000000000006',
        'f0000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000004',
        'a0000000-0000-0000-0000-000000000005',
        'RESUBMIT',
        'APPLICATION_RESUBMITTED',
        '["BUSINESS_OWNER", "ADMIN"]'::jsonb,
        '["ALL_REQUIRED_DOCUMENTS_VERIFIED"]'::jsonb
    ),
    (
        'b0000000-0000-0000-0000-000000000007',
        'f0000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000005',
        'a0000000-0000-0000-0000-000000000003',
        'START_REVIEW',
        'APPLICATION_REVIEW_STARTED',
        '["OFFICER", "COMPLIANCE_MANAGER", "ADMIN"]'::jsonb,
        '[]'::jsonb
    );
