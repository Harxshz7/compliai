-- Business onboarding: drafts and the step a wizards resumes from.

ALTER TABLE businesses
    ADD COLUMN status TEXT NOT NULL DEFAULT 'DRAFT',
    ADD COLUMN onboarding_step INTEGER NOT NULL DEFAULT 1;

-- Rows created before the wizard existed are complete profiles.
UPDATE businesses SET status = 'ACTIVE', onboarding_step = 5;

ALTER TABLE businesses
    ADD CONSTRAINT businesses_status_check CHECK (status IN ('DRAFT', 'ACTIVE')),
    ADD CONSTRAINT businesses_onboarding_step_check CHECK (onboarding_step BETWEEN 1 AND 5);

CREATE INDEX businesses_tenant_status_idx ON businesses (tenant_id, status);
