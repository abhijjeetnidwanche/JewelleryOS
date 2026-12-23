-- Create custom_orders and custom_order_sequences tables for the Custom Orders module

CREATE TABLE IF NOT EXISTS custom_order_sequences (
    organization_id BIGINT PRIMARY KEY REFERENCES organizations(id),
    next_seq BIGINT NOT NULL DEFAULT 1 CHECK (next_seq >= 1)
);

INSERT INTO custom_order_sequences (organization_id, next_seq)
SELECT id, 1 FROM organizations
ON CONFLICT (organization_id) DO NOTHING;

CREATE TABLE IF NOT EXISTS custom_orders (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    order_number VARCHAR(40) NOT NULL,
    customer_id BIGINT REFERENCES customers(id),
    customer_name VARCHAR(150) NOT NULL,
    design_and_metal VARCHAR(300) NOT NULL,
    quoted_price NUMERIC(14,2) NOT NULL DEFAULT 0.00 CHECK (quoted_price >= 0),
    advance_received NUMERIC(14,2) NOT NULL DEFAULT 0.00 CHECK (advance_received >= 0),
    balance_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00 CHECK (balance_amount >= 0),
    promised_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'Quoted'
        CHECK (status IN ('Quoted', 'Advance taken', 'In production', 'Ready', 'Delivered')),
    order_source VARCHAR(20) NOT NULL DEFAULT 'OFFLINE'
        CHECK (order_source IN ('OFFLINE', 'FIRQUI')),
    external_order_id VARCHAR(100),
    idempotency_key VARCHAR(100),
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_custom_orders_org_number UNIQUE (organization_id, order_number)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_custom_orders_org_external_order
    ON custom_orders (organization_id, order_source, external_order_id)
    WHERE external_order_id IS NOT NULL AND external_order_id <> '';

CREATE UNIQUE INDEX IF NOT EXISTS uq_custom_orders_org_idempotency
    ON custom_orders (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_custom_orders_org_branch_created
    ON custom_orders (organization_id, branch_id, created_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_custom_orders_org_customer
    ON custom_orders (organization_id, customer_id);
