-- Support safe product archiving (soft delete) and Firqui removal/unpublish tracking

ALTER TABLE products
    ADD COLUMN archived_at TIMESTAMPTZ;

ALTER TABLE products
    DROP CONSTRAINT chk_products_firqui_sync_status;

ALTER TABLE products
    ADD CONSTRAINT chk_products_firqui_sync_status
        CHECK (firqui_sync_status IN (
            'DRAFT', 'PENDING', 'SYNCED', 'FAILED',
            'PENDING_REMOVAL', 'REMOVED', 'REMOVAL_FAILED'
        ));

CREATE INDEX idx_products_org_branch_archived
    ON products (organization_id, branch_id, active, archived_at DESC);
