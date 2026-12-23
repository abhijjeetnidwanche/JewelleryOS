-- Create gold_schemes and gold_scheme_sequences tables for the Gold Schemes module

CREATE TABLE IF NOT EXISTS gold_scheme_sequences (
    organization_id BIGINT PRIMARY KEY REFERENCES organizations(id),
    next_seq BIGINT NOT NULL DEFAULT 1 CHECK (next_seq >= 1)
);

INSERT INTO gold_scheme_sequences (organization_id, next_seq)
SELECT id, 1 FROM organizations
ON CONFLICT (organization_id) DO NOTHING;

CREATE TABLE IF NOT EXISTS gold_schemes (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    scheme_number VARCHAR(40) NOT NULL,
    customer_id BIGINT REFERENCES customers(id),
    customer_name VARCHAR(150) NOT NULL,
    plan_name VARCHAR(200) NOT NULL,
    monthly_instalment NUMERIC(14,2) NOT NULL CHECK (monthly_instalment > 0),
    instalments_paid INTEGER NOT NULL DEFAULT 0 CHECK (instalments_paid >= 0),
    total_instalments INTEGER NOT NULL CHECK (total_instalments > 0),
    remaining_instalments INTEGER NOT NULL DEFAULT 0 CHECK (remaining_instalments >= 0),
    total_scheme_amount NUMERIC(16,2) NOT NULL CHECK (total_scheme_amount > 0),
    total_paid_amount NUMERIC(16,2) NOT NULL DEFAULT 0.00 CHECK (total_paid_amount >= 0),
    remaining_balance NUMERIC(16,2) NOT NULL DEFAULT 0.00 CHECK (remaining_balance >= 0),
    status VARCHAR(30) NOT NULL DEFAULT 'Active'
        CHECK (status IN ('Active', 'Completed')),
    idempotency_key VARCHAR(100),
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_gold_schemes_paid_lte_total CHECK (instalments_paid <= total_instalments),
    CONSTRAINT uq_gold_schemes_org_number UNIQUE (organization_id, scheme_number)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_gold_schemes_org_idempotency
    ON gold_schemes (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_gold_schemes_org_branch_created
    ON gold_schemes (organization_id, branch_id, created_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_gold_schemes_org_customer
    ON gold_schemes (organization_id, customer_id);
