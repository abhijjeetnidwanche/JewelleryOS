-- Add persistent product images table and Firqui Jewels synchronization tracking on products

ALTER TABLE products
    ADD COLUMN firqui_product_id VARCHAR(100),
    ADD COLUMN firqui_sync_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    ADD COLUMN firqui_last_synced_at TIMESTAMPTZ,
    ADD COLUMN firqui_last_error TEXT,
    ADD COLUMN firqui_sync_attempts INTEGER NOT NULL DEFAULT 0;

ALTER TABLE products
    ADD CONSTRAINT chk_products_firqui_sync_status
        CHECK (firqui_sync_status IN ('DRAFT', 'PENDING', 'SYNCED', 'FAILED'));

CREATE UNIQUE INDEX uq_products_org_firqui_id
    ON products (organization_id, firqui_product_id)
    WHERE firqui_product_id IS NOT NULL AND firqui_product_id <> '';

CREATE INDEX idx_products_org_firqui_sync
    ON products (organization_id, firqui_sync_status, active);

CREATE TABLE product_images (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    product_id BIGINT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    image_role VARCHAR(20) NOT NULL CHECK (image_role IN ('MAIN', 'REFERENCE')),
    sort_order INTEGER NOT NULL CHECK (sort_order >= 0 AND sort_order <= 4),
    storage_key VARCHAR(255) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size_bytes BIGINT NOT NULL CHECK (file_size_bytes > 0),
    sha256_checksum VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_product_images_slot UNIQUE (product_id, sort_order),
    CONSTRAINT uq_product_images_product_hash UNIQUE (product_id, sha256_checksum)
);

CREATE UNIQUE INDEX uq_product_images_main
    ON product_images (product_id)
    WHERE image_role = 'MAIN';

CREATE INDEX idx_product_images_product_order
    ON product_images (organization_id, product_id, sort_order);
