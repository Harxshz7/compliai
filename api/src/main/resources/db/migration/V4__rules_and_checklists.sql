-- Compliance rules and per-business checklists.

-- ---------------------------------------------------------------------------
-- rules (global catalogue; conditions are JSON expressions evaluated by
-- RuleEvaluator against a business profile)
-- ---------------------------------------------------------------------------
CREATE TABLE rules (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code               TEXT NOT NULL,
    title              TEXT NOT NULL,
    description        TEXT,
    condition          JSONB NOT NULL,
    due_days           INTEGER NOT NULL CHECK (due_days >= 0),
    required_documents JSONB NOT NULL DEFAULT '[]'::jsonb,
    active             BOOLEAN NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT rules_code_key UNIQUE (code)
);

CREATE TRIGGER rules_set_updated_at
    BEFORE UPDATE ON rules
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- checklists (one per business)
-- ---------------------------------------------------------------------------
CREATE TABLE checklists (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES businesses (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT checklists_business_key UNIQUE (business_id)
);

CREATE INDEX checklists_tenant_id_idx ON checklists (tenant_id);
CREATE INDEX checklists_business_id_idx ON checklists (business_id);

CREATE TRIGGER checklists_set_updated_at
    BEFORE UPDATE ON checklists
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- checklist_items
-- ---------------------------------------------------------------------------
CREATE TABLE checklist_items (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id          UUID NOT NULL REFERENCES tenants (id) ON DELETE CASCADE,
    checklist_id       UUID NOT NULL REFERENCES checklists (id) ON DELETE CASCADE,
    rule_id            UUID NOT NULL REFERENCES rules (id),
    status             TEXT NOT NULL DEFAULT 'PENDING',
    due_date           DATE,
    required_documents JSONB NOT NULL DEFAULT '[]'::jsonb,
    completed_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT checklist_items_status_check
        CHECK (status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED', 'WAIVED')),
    CONSTRAINT checklist_items_checklist_rule_key UNIQUE (checklist_id, rule_id)
);

CREATE INDEX checklist_items_tenant_id_idx ON checklist_items (tenant_id);
CREATE INDEX checklist_items_checklist_id_idx ON checklist_items (checklist_id);
CREATE INDEX checklist_items_rule_id_idx ON checklist_items (rule_id);

CREATE TRIGGER checklist_items_set_updated_at
    BEFORE UPDATE ON checklist_items
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Seed rules
-- ---------------------------------------------------------------------------
INSERT INTO rules (code, title, description, condition, due_days, required_documents) VALUES
    ('GST_RETURNS',
     'File monthly GST returns',
     'File GSTR-1 and GSTR-3B every month and pay the tax due.',
     '{"field":"gstin","operator":"exists"}'::jsonb,
     30,
     '["GSTIN registration certificate","Monthly sales and purchase invoices"]'::jsonb),

    ('TDS_RETURNS',
     'Deduct and file TDS',
     'Deduct tax at source and file Form 26Q every quarter.',
     '{"all":[{"field":"employeeCount","operator":"gte","value":20},{"field":"turnoverMinCr","operator":"gte","value":5}]}'::jsonb,
     45,
     '["TAN registration","Salary and vendor payment records"]'::jsonb),

    ('PF_REGISTRATION',
     'Register for Provident Fund (PF)',
     'Register with EPFO and deposit employee PF contributions.',
     '{"field":"employeeCount","operator":"gte","value":20}'::jsonb,
     30,
     '["EPFO employer registration","Employee KYC records"]'::jsonb),

    ('ESI_REGISTRATION',
     'Register for Employee State Insurance (ESI)',
     'Register with ESIC and deposit employee contributions.',
     '{"field":"employeeCount","operator":"gte","value":10}'::jsonb,
     30,
     '["ESIC employer registration","Employee list with wages"]'::jsonb),

    ('FACTORY_LICENSE',
     'Obtain a factory licence',
     'Get a factory licence from the state factory inspectorate.',
     '{"all":[{"field":"sector","operator":"eq","value":"Manufacturing"},{"field":"employeeCount","operator":"gte","value":10}]}'::jsonb,
     60,
     '["Factory layout plan","Land ownership or lease deed","Safety management plan"]'::jsonb),

    ('POLLUTION_CONSENT',
     'Obtain pollution consent (CTE/CTO)',
     'Apply to the state pollution control board for consent to establish and operate.',
     '{"any":[{"field":"sector","operator":"in","value":["Manufacturing","Pharmaceuticals","Textiles"]},{"all":[{"field":"sector","operator":"eq","value":"Utilities"},{"field":"employeeCount","operator":"gte","value":50}]}]}'::jsonb,
     60,
     '["Site layout plan","Pollution control equipment details"]'::jsonb),

    ('MSME_UDYAM',
     'Complete Udyam (MSME) registration',
     'Register on the Udyam portal if the business is eligible and not yet registered.',
     '{"all":[{"field":"turnoverMinCr","operator":"lt","value":50},{"not":{"field":"udyamNo","operator":"exists"}}]}'::jsonb,
     30,
     '["Aadhaar of proprietor","Bank account details"]'::jsonb),

    ('FIRE_SAFETY',
     'Obtain a fire safety NOC',
     'Get a no-objection certificate from the local fire department.',
     '{"all":[{"field":"sector","operator":"in","value":["Manufacturing","Hospitality","Healthcare","Retail"]},{"field":"employeeCount","operator":"gte","value":10}]}'::jsonb,
     45,
     '["Building plan","Fire safety equipment list"]'::jsonb),

    ('COMPANIES_ANNUAL_FILING',
     'File annual returns with the MCA',
     'File annual accounts and returns with the Registrar of Companies.',
     '{"field":"legalType","operator":"in","value":["Private Limited Company","Public Limited Company","One Person Company","Limited Liability Partnership"]}'::jsonb,
     90,
     '["Audited financial statements","Board resolution"]'::jsonb),

    ('PROFESSIONAL_TAX',
     'Register for professional tax',
     'Register with the state professional tax authority and deduct employee tax.',
     '{"all":[{"field":"state","operator":"in","value":["Maharashtra","Karnataka","West Bengal","Tamil Nadu"]},{"field":"employeeCount","operator":"gte","value":1}]}'::jsonb,
     30,
     '["Employee salary register","Registration application"]'::jsonb),

    ('IMPORT_EXPORT_CODE',
     'Register for an import/export code (IEC)',
     'Get an IEC from the DGFT for cross-border trade.',
     '{"all":[{"field":"sector","operator":"in","value":["Wholesale","Manufacturing"]},{"field":"turnoverMinCr","operator":"gte","value":5}]}'::jsonb,
     45,
     '["PAN card","Bank certificate"]'::jsonb),

    ('TRADE_LICENSE',
     'Obtain a trade licence',
     'Get a trade licence from the local municipal body.',
     '{"field":"sector","operator":"in","value":["Retail","Hospitality","Food & Beverage","Wholesale"]}'::jsonb,
     30,
     '["Property tax receipt","Lease agreement"]'::jsonb),

    ('FSSAI_LICENSE',
     'Obtain an FSSAI food licence',
     'Register with FSSAI to handle food products.',
     '{"field":"sector","operator":"eq","value":"Food & Beverage"}'::jsonb,
     30,
     '["Food safety plan","Premises layout"]'::jsonb),

    ('DRUG_LICENSE',
     'Obtain a drug licence',
     'Apply to the state drug controller for a manufacturing or sales licence.',
     '{"field":"sector","operator":"eq","value":"Pharmaceuticals"}'::jsonb,
     60,
     '["Premises layout","Qualified person certificate"]'::jsonb);
