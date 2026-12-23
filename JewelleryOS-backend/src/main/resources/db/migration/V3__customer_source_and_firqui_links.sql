-- Extend customers for ONLINE/OFFLINE source tracking and Firqui Jewels order linking

ALTER TABLE customers
    ADD COLUMN customer_source VARCHAR(20) NOT NULL DEFAULT 'OFFLINE',
    ADD COLUMN external_source VARCHAR(30),
    ADD COLUMN external_customer_id VARCHAR(100);

ALTER TABLE customers
    ADD CONSTRAINT chk_customers_source
        CHECK (customer_source IN ('ONLINE', 'OFFLINE'));

CREATE UNIQUE INDEX uq_customers_org_external_customer
    ON customers (organization_id, external_source, external_customer_id)
    WHERE external_customer_id IS NOT NULL AND external_customer_id <> '';

CREATE INDEX idx_customers_org_source
    ON customers (organization_id, customer_source, active);

CREATE TABLE customer_external_orders (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    customer_id BIGINT NOT NULL REFERENCES customers(id),
    external_source VARCHAR(30) NOT NULL DEFAULT 'FIRQUI',
    external_order_id VARCHAR(100) NOT NULL,
    external_order_number VARCHAR(100),
    external_customer_id VARCHAR(100),
    order_status VARCHAR(40),
    order_total NUMERIC(14,2),
    ordered_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_cust_ext_orders_org_source_order UNIQUE (organization_id, external_source, external_order_id)
);

CREATE INDEX idx_cust_ext_orders_customer
    ON customer_external_orders (organization_id, customer_id);
