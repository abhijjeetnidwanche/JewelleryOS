-- Create repairs and repair_sequences tables for the Repairs module

CREATE TABLE IF NOT EXISTS repair_sequences (
    organization_id BIGINT PRIMARY KEY REFERENCES organizations(id),
    next_seq BIGINT NOT NULL DEFAULT 1 CHECK (next_seq >= 1)
);

INSERT INTO repair_sequences (organization_id, next_seq)
SELECT id, 1 FROM organizations
ON CONFLICT (organization_id) DO NOTHING;

CREATE TABLE IF NOT EXISTS repairs (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    repair_number VARCHAR(40) NOT NULL,
    customer_id BIGINT REFERENCES customers(id),
    customer_name VARCHAR(150) NOT NULL,
    item_name VARCHAR(180) NOT NULL,
    issue_instructions TEXT,
    estimated_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00 CHECK (estimated_amount >= 0),
    promised_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'Received'
        CHECK (status IN ('Received', 'Estimated', 'In repair', 'Ready', 'Delivered')),
    idempotency_key VARCHAR(100),
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_repairs_org_number UNIQUE (organization_id, repair_number)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_repairs_org_idempotency
    ON repairs (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_repairs_org_branch_created
    ON repairs (organization_id, branch_id, created_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_repairs_org_customer
    ON repairs (organization_id, customer_id);
