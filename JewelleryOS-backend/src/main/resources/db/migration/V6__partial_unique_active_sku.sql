-- Allow archived (soft-deleted) SKUs to be reused by enforcing uniqueness only across active products

ALTER TABLE products
    DROP CONSTRAINT uq_products_org_sku;

CREATE UNIQUE INDEX uq_products_org_sku
    ON products (organization_id, LOWER(sku))
    WHERE active = TRUE;
