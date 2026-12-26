-- Officer dashboard: staff carry a department, applications carry the
-- department that reviews them and the officer they are assigned to.

ALTER TABLE users ADD COLUMN department TEXT;

ALTER TABLE applications ADD COLUMN department TEXT;

ALTER TABLE applications
    ADD COLUMN assigned_officer_id UUID REFERENCES users (id) ON DELETE SET NULL;

ALTER TABLE applications ADD COLUMN assigned_at TIMESTAMPTZ;

CREATE INDEX users_tenant_department_idx ON users (tenant_id, department);
CREATE INDEX applications_tenant_department_idx ON applications (tenant_id, department);
CREATE INDEX applications_tenant_assigned_idx
    ON applications (tenant_id, assigned_officer_id);

-- Backfill the department of applications that were prepared from a rule.
UPDATE applications a
SET department = CASE r.code
    WHEN 'GST_RETURNS' THEN 'GST'
    WHEN 'TDS_RETURNS' THEN 'INCOME_TAX'
    WHEN 'PF_REGISTRATION' THEN 'EPFO'
    WHEN 'ESI_REGISTRATION' THEN 'ESIC'
    WHEN 'FACTORY_LICENSE' THEN 'FACTORY'
    WHEN 'POLLUTION_CONSENT' THEN 'POLLUTION'
    WHEN 'MSME_UDYAM' THEN 'MSME'
    WHEN 'FIRE_SAFETY' THEN 'FIRE'
    WHEN 'COMPANIES_ANNUAL_FILING' THEN 'MCA'
    WHEN 'PROFESSIONAL_TAX' THEN 'PROFESSIONAL_TAX'
    WHEN 'IMPORT_EXPORT_CODE' THEN 'DGFT'
    WHEN 'TRADE_LICENSE' THEN 'MUNICIPAL'
    WHEN 'FSSAI_LICENSE' THEN 'FSSAI'
    WHEN 'DRUG_LICENSE' THEN 'DRUGS'
END
FROM checklist_items ci
JOIN rules r ON r.id = ci.rule_id
WHERE a.checklist_item_id = ci.id
  AND r.code IN (
    'GST_RETURNS', 'TDS_RETURNS', 'PF_REGISTRATION', 'ESI_REGISTRATION',
    'FACTORY_LICENSE', 'POLLUTION_CONSENT', 'MSME_UDYAM', 'FIRE_SAFETY',
    'COMPANIES_ANNUAL_FILING', 'PROFESSIONAL_TAX', 'IMPORT_EXPORT_CODE',
    'TRADE_LICENSE', 'FSSAI_LICENSE', 'DRUG_LICENSE'
  );
