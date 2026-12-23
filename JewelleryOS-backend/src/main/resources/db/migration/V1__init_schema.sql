-- JewelleryOS Initial PostgreSQL Schema (New Sale & Core Dependencies)

CREATE TABLE organizations (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    legal_name VARCHAR(200),
    gstin VARCHAR(20),
    phone VARCHAR(20),
    email VARCHAR(120),
    address TEXT,
    logo_url TEXT,
    gst_rate_pct NUMERIC(5,2) NOT NULL DEFAULT 3.00 CHECK (gst_rate_pct >= 0 AND gst_rate_pct <= 100),
    invoice_prefix VARCHAR(20) NOT NULL DEFAULT 'INV',
    invoice_terms TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE branches (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    name VARCHAR(120) NOT NULL,
    code VARCHAR(30) NOT NULL,
    address TEXT,
    phone VARCHAR(20),
    gstin VARCHAR(20),
    state_code VARCHAR(10),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_branch_org_code UNIQUE (organization_id, code)
);

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    username VARCHAR(80) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    role VARCHAR(30) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE invoice_sequences (
    organization_id BIGINT PRIMARY KEY REFERENCES organizations(id),
    next_seq BIGINT NOT NULL DEFAULT 1 CHECK (next_seq >= 1)
);

CREATE TABLE gold_rates (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    metal_type VARCHAR(20) NOT NULL,
    purity_code VARCHAR(20) NOT NULL,
    touch_per_mille INTEGER NOT NULL CHECK (touch_per_mille > 0 AND touch_per_mille <= 1000),
    rate_per_gram NUMERIC(12,2) NOT NULL CHECK (rate_per_gram >= 0),
    effective_date DATE NOT NULL,
    is_current BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_gold_rates_current
    ON gold_rates (organization_id, purity_code)
    WHERE is_current = TRUE;

CREATE INDEX idx_gold_rates_org_date
    ON gold_rates (organization_id, effective_date DESC);

CREATE TABLE customers (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT REFERENCES branches(id),
    name VARCHAR(150) NOT NULL,
    mobile VARCHAR(20),
    email VARCHAR(120),
    address TEXT,
    gstin VARCHAR(20),
    balance NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    total_spent NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    is_walk_in BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_customers_org_mobile
    ON customers (organization_id, mobile)
    WHERE mobile IS NOT NULL AND mobile <> '';

CREATE INDEX idx_customers_org_name
    ON customers (organization_id, LOWER(name));

CREATE TABLE products (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    sku VARCHAR(60) NOT NULL,
    barcode VARCHAR(80),
    name VARCHAR(180) NOT NULL,
    category VARCHAR(80),
    metal_type VARCHAR(20) NOT NULL,
    purity_code VARCHAR(20) NOT NULL,
    gross_weight NUMERIC(12,3) NOT NULL CHECK (gross_weight >= 0),
    stone_weight NUMERIC(12,3) NOT NULL DEFAULT 0.000 CHECK (stone_weight >= 0 AND stone_weight <= gross_weight),
    net_weight NUMERIC(12,3) NOT NULL CHECK (net_weight >= 0),
    available_qty INTEGER NOT NULL DEFAULT 0 CHECK (available_qty >= 0),
    reorder_level INTEGER NOT NULL DEFAULT 1 CHECK (reorder_level >= 0),
    making_charge_per_gram NUMERIC(12,2) NOT NULL DEFAULT 0.00 CHECK (making_charge_per_gram >= 0),
    wastage_percent NUMERIC(6,2) NOT NULL DEFAULT 0.00 CHECK (wastage_percent >= 0),
    stone_charges NUMERIC(12,2) NOT NULL DEFAULT 0.00 CHECK (stone_charges >= 0),
    additional_charges NUMERIC(12,2) NOT NULL DEFAULT 0.00 CHECK (additional_charges >= 0),
    cost_price NUMERIC(14,2) NOT NULL DEFAULT 0.00 CHECK (cost_price >= 0),
    tax_rate_percent NUMERIC(5,2),
    hsn_code VARCHAR(20) DEFAULT '7113',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_products_org_sku UNIQUE (organization_id, sku)
);

CREATE UNIQUE INDEX uq_products_org_barcode
    ON products (organization_id, barcode)
    WHERE barcode IS NOT NULL AND barcode <> '';

CREATE INDEX idx_products_org_branch_active
    ON products (organization_id, branch_id, active);

CREATE TABLE inventory_movements (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    product_id BIGINT NOT NULL REFERENCES products(id),
    movement_type VARCHAR(30) NOT NULL,
    quantity_delta INTEGER NOT NULL,
    qty_before INTEGER NOT NULL,
    qty_after INTEGER NOT NULL CHECK (qty_after >= 0),
    reference_type VARCHAR(40),
    reference_id BIGINT,
    notes TEXT,
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_inv_movements_product
    ON inventory_movements (organization_id, product_id, created_at DESC);

CREATE TABLE sales (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    customer_id BIGINT REFERENCES customers(id),
    customer_name_snapshot VARCHAR(150) NOT NULL,
    customer_mobile_snapshot VARCHAR(20),
    idempotency_key VARCHAR(100),
    sale_date TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    subtotal NUMERIC(14,2) NOT NULL,
    discount_percent NUMERIC(6,2) NOT NULL DEFAULT 0.00,
    discount_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    additional_charges NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    taxable_amount NUMERIC(14,2) NOT NULL,
    cgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    sgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    igst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    gst_amount NUMERIC(14,2) NOT NULL,
    round_off NUMERIC(10,2) NOT NULL DEFAULT 0.00,
    gross_total NUMERIC(14,2) NOT NULL,
    old_gold_exchange_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    net_payable_total NUMERIC(14,2) NOT NULL,
    amount_received NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    balance_due NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    payment_status VARCHAR(20) NOT NULL,
    interstate BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    notes TEXT,
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_sales_org_idempotency
    ON sales (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_sales_org_date
    ON sales (organization_id, sale_date DESC);

CREATE TABLE invoices (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    sale_id BIGINT NOT NULL UNIQUE REFERENCES sales(id),
    customer_id BIGINT REFERENCES customers(id),
    invoice_number VARCHAR(40) NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    business_name VARCHAR(150) NOT NULL,
    business_gstin VARCHAR(20),
    business_address TEXT,
    business_phone VARCHAR(20),
    business_email VARCHAR(120),
    business_logo_url TEXT,
    branch_name VARCHAR(120),
    branch_address TEXT,
    customer_name VARCHAR(150) NOT NULL,
    customer_mobile VARCHAR(20),
    customer_address TEXT,
    customer_gstin VARCHAR(20),
    subtotal NUMERIC(14,2) NOT NULL,
    discount_percent NUMERIC(6,2) NOT NULL,
    discount_amount NUMERIC(14,2) NOT NULL,
    old_gold_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    taxable_amount NUMERIC(14,2) NOT NULL,
    cgst_amount NUMERIC(14,2) NOT NULL,
    sgst_amount NUMERIC(14,2) NOT NULL,
    igst_amount NUMERIC(14,2) NOT NULL,
    gst_amount NUMERIC(14,2) NOT NULL,
    additional_charges NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    round_off NUMERIC(10,2) NOT NULL DEFAULT 0.00,
    invoice_total NUMERIC(14,2) NOT NULL,
    net_payable NUMERIC(14,2) NOT NULL,
    amount_received NUMERIC(14,2) NOT NULL,
    balance_due NUMERIC(14,2) NOT NULL,
    payment_status VARCHAR(20) NOT NULL,
    amount_in_words VARCHAR(300) NOT NULL,
    terms_and_conditions TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_invoices_org_number UNIQUE (organization_id, invoice_number)
);

CREATE INDEX idx_invoices_org_issued
    ON invoices (organization_id, issued_at DESC);

CREATE TABLE invoice_items (
    id BIGSERIAL PRIMARY KEY,
    invoice_id BIGINT NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL REFERENCES products(id),
    sku VARCHAR(60) NOT NULL,
    barcode VARCHAR(80),
    product_name VARCHAR(180) NOT NULL,
    category VARCHAR(80),
    metal_type VARCHAR(20) NOT NULL,
    purity_code VARCHAR(20) NOT NULL,
    hsn_code VARCHAR(20),
    quantity INTEGER NOT NULL CHECK (quantity >= 1),
    gross_weight NUMERIC(12,3) NOT NULL,
    stone_weight NUMERIC(12,3) NOT NULL,
    net_weight NUMERIC(12,3) NOT NULL,
    gold_rate NUMERIC(12,2) NOT NULL,
    metal_amount NUMERIC(14,2) NOT NULL,
    making_charge_per_gram NUMERIC(12,2) NOT NULL,
    making_amount NUMERIC(14,2) NOT NULL,
    wastage_percent NUMERIC(6,2) NOT NULL,
    wastage_amount NUMERIC(14,2) NOT NULL,
    stone_charges NUMERIC(14,2) NOT NULL,
    additional_charges NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    unit_subtotal NUMERIC(14,2) NOT NULL,
    discount_percent NUMERIC(6,2) NOT NULL,
    discount_amount NUMERIC(14,2) NOT NULL,
    taxable_amount NUMERIC(14,2) NOT NULL,
    gst_percent NUMERIC(5,2) NOT NULL,
    gst_amount NUMERIC(14,2) NOT NULL,
    round_off NUMERIC(10,2) NOT NULL DEFAULT 0.00,
    unit_total NUMERIC(14,2) NOT NULL,
    line_total NUMERIC(14,2) NOT NULL
);

CREATE INDEX idx_invoice_items_invoice
    ON invoice_items (invoice_id);

CREATE TABLE payments (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    sale_id BIGINT NOT NULL REFERENCES sales(id),
    invoice_id BIGINT NOT NULL REFERENCES invoices(id),
    customer_id BIGINT REFERENCES customers(id),
    payment_method VARCHAR(30) NOT NULL,
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    reference_number VARCHAR(100),
    payment_date TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    notes TEXT,
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_invoice
    ON payments (organization_id, invoice_id, payment_date DESC);

CREATE TABLE old_gold_exchanges (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    sale_id BIGINT REFERENCES sales(id),
    invoice_id BIGINT REFERENCES invoices(id),
    customer_id BIGINT REFERENCES customers(id),
    gross_weight NUMERIC(12,3) NOT NULL CHECK (gross_weight > 0),
    stone_weight NUMERIC(12,3) NOT NULL DEFAULT 0.000 CHECK (stone_weight >= 0 AND stone_weight <= gross_weight),
    net_gold_weight NUMERIC(12,3) NOT NULL CHECK (net_gold_weight >= 0),
    purity_touch INTEGER NOT NULL CHECK (purity_touch > 0 AND purity_touch <= 1000),
    purity_label VARCHAR(30),
    testing_result VARCHAR(150),
    fine_weight NUMERIC(12,3) NOT NULL CHECK (fine_weight >= 0),
    applicable_gold_rate NUMERIC(12,2) NOT NULL CHECK (applicable_gold_rate >= 0),
    gross_exchange_value NUMERIC(14,2) NOT NULL,
    deduction_percent NUMERIC(6,2) NOT NULL DEFAULT 0.00 CHECK (deduction_percent >= 0 AND deduction_percent <= 100),
    deduction_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    final_exchange_amount NUMERIC(14,2) NOT NULL CHECK (final_exchange_amount >= 0),
    notes TEXT,
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_old_gold_org_sale
    ON old_gold_exchanges (organization_id, sale_id);
