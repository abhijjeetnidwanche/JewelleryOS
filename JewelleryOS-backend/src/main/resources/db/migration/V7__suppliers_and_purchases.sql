-- Create suppliers and purchases tables for Suppliers and Purchases modules

CREATE TABLE suppliers (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT REFERENCES branches(id),
    name VARCHAR(150) NOT NULL,
    phone VARCHAR(20),
    gstin VARCHAR(20),
    balance_due NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    idempotency_key VARCHAR(100),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_suppliers_org_name_active
    ON suppliers (organization_id, LOWER(name))
    WHERE active = TRUE;

CREATE UNIQUE INDEX uq_suppliers_org_phone_active
    ON suppliers (organization_id, phone)
    WHERE phone IS NOT NULL AND phone <> '' AND active = TRUE;

CREATE UNIQUE INDEX uq_suppliers_org_gstin_active
    ON suppliers (organization_id, UPPER(gstin))
    WHERE gstin IS NOT NULL AND gstin <> '' AND active = TRUE;

CREATE UNIQUE INDEX uq_suppliers_org_idempotency
    ON suppliers (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_suppliers_org_active_name
    ON suppliers (organization_id, active, LOWER(name));

CREATE TABLE purchases (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    supplier_id BIGINT NOT NULL REFERENCES suppliers(id),
    product_id BIGINT NOT NULL REFERENCES products(id),
    quantity INTEGER NOT NULL CHECK (quantity >= 1),
    cost_per_item NUMERIC(14,2) NOT NULL CHECK (cost_per_item > 0),
    total_amount NUMERIC(14,2) NOT NULL CHECK (total_amount > 0),
    paid_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00 CHECK (paid_amount >= 0),
    balance_amount NUMERIC(14,2) NOT NULL CHECK (balance_amount >= 0),
    supplier_bill_number VARCHAR(80),
    purchase_date TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    idempotency_key VARCHAR(100),
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_purchases_org_idempotency
    ON purchases (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_purchases_org_branch_date
    ON purchases (organization_id, branch_id, purchase_date DESC, id DESC);

CREATE INDEX idx_purchases_org_supplier
    ON purchases (organization_id, supplier_id, purchase_date DESC);

CREATE INDEX idx_purchases_org_product
    ON purchases (organization_id, product_id, purchase_date DESC);
