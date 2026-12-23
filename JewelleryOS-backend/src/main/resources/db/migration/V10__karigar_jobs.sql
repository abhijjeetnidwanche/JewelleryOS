-- Create karigar_jobs and karigar_job_sequences tables for the Karigar Jobs module

CREATE TABLE IF NOT EXISTS karigar_job_sequences (
    organization_id BIGINT PRIMARY KEY REFERENCES organizations(id),
    next_seq BIGINT NOT NULL DEFAULT 1 CHECK (next_seq >= 1)
);

INSERT INTO karigar_job_sequences (organization_id, next_seq)
SELECT id, 1 FROM organizations
ON CONFLICT (organization_id) DO NOTHING;

CREATE TABLE IF NOT EXISTS karigar_jobs (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    job_number VARCHAR(40) NOT NULL,
    karigar_name VARCHAR(150) NOT NULL,
    design VARCHAR(300) NOT NULL,
    metal_issued NUMERIC(12,3) NOT NULL DEFAULT 0.000 CHECK (metal_issued >= 0),
    metal_received NUMERIC(12,3) NOT NULL DEFAULT 0.000 CHECK (metal_received >= 0),
    remaining_metal NUMERIC(12,3) NOT NULL DEFAULT 0.000,
    due_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'Issued'
        CHECK (status IN ('Issued', 'In work', 'Received', 'Completed', 'Closed')),
    idempotency_key VARCHAR(100),
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_karigar_jobs_org_number UNIQUE (organization_id, job_number)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_karigar_jobs_org_idempotency
    ON karigar_jobs (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_karigar_jobs_org_branch_created
    ON karigar_jobs (organization_id, branch_id, created_at DESC, id DESC);
