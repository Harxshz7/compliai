-- Add SUBMITTED and APPROVED to the checklist item workflow.
-- COMPLETED and WAIVED stay valid so existing rows and clients keep working.

ALTER TABLE checklist_items
    DROP CONSTRAINT checklist_items_status_check;

ALTER TABLE checklist_items
    ADD CONSTRAINT checklist_items_status_check
    CHECK (status IN ('PENDING', 'IN_PROGRESS', 'SUBMITTED', 'APPROVED', 'COMPLETED', 'WAIVED'));
