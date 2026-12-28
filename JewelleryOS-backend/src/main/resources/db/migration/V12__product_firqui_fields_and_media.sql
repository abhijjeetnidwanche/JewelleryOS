-- Non-destructive addition of Firqui Jewels product fields, status/availability, and video media support

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS description TEXT,
    ADD COLUMN IF NOT EXISTS collection VARCHAR(120),
    ADD COLUMN IF NOT EXISTS material VARCHAR(200),
    ADD COLUMN IF NOT EXISTS gemstone VARCHAR(200),
    ADD COLUMN IF NOT EXISTS measurements_json TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN IF NOT EXISTS color VARCHAR(200),
    ADD COLUMN IF NOT EXISTS product_details_description TEXT,
    ADD COLUMN IF NOT EXISTS highlights_json TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN IF NOT EXISTS selling_price NUMERIC(14,2),
    ADD COLUMN IF NOT EXISTS compare_price NUMERIC(14,2),
    ADD COLUMN IF NOT EXISTS availability VARCHAR(30) NOT NULL DEFAULT 'In Stock',
    ADD COLUMN IF NOT EXISTS restock_date VARCHAR(20),
    ADD COLUMN IF NOT EXISTS tags VARCHAR(500),
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED';

UPDATE products
SET status = CASE WHEN active = FALSE THEN 'ARCHIVED' ELSE 'PUBLISHED' END;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_products_availability'
    ) THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_availability
                CHECK (availability IN ('In Stock', 'Arriving Soon', 'Out of Stock'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_products_status'
    ) THEN
        ALTER TABLE products
            ADD CONSTRAINT chk_products_status
                CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED'));
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_products_org_branch_status
    ON products (organization_id, branch_id, status, sku);

ALTER TABLE product_images
    ADD COLUMN IF NOT EXISTS media_type VARCHAR(20) NOT NULL DEFAULT 'image';

DO $$
DECLARE
    c RECORD;
BEGIN
    FOR c IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'product_images'::regclass
          AND contype = 'c'
          AND (
              pg_get_constraintdef(oid) ILIKE '%image_role%'
              OR pg_get_constraintdef(oid) ILIKE '%sort_order%'
          )
    LOOP
        EXECUTE format('ALTER TABLE product_images DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;

ALTER TABLE product_images
    ADD CONSTRAINT chk_product_images_role
        CHECK (image_role IN ('MAIN', 'REFERENCE', 'VIDEO')),
    ADD CONSTRAINT chk_product_images_sort_order
        CHECK (sort_order >= 0),
    ADD CONSTRAINT chk_product_images_media_type
        CHECK (media_type IN ('image', 'video'));
