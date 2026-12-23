-- Initial realistic seed data for JewelleryOS

INSERT INTO organizations (id, name, legal_name, gstin, phone, email, address, gst_rate_pct, invoice_prefix, invoice_terms)
VALUES
    (1, 'My Jewellers', 'My Jewellers Pvt. Ltd.', '27AABCM1234F1Z5', '+91 98200 11223', 'billing@myjewellers.in',
     '14 Zaveri Bazaar, Kalbadevi, Mumbai, Maharashtra 400002', 3.00, 'INV',
     '1. Goods once sold can be exchanged within 7 days with original tag and invoice.\n2. All disputes subject to Mumbai jurisdiction.\n3. BIS Hallmarked jewellery purity guaranteed.'),
    (2, 'Royal Gems', 'Royal Gems & Diamonds LLP', '29AABCR5678G1Z9', '+91 98450 99887', 'accounts@royalgems.in',
     '88 MG Road, Bengaluru, Karnataka 560001', 3.00, 'RG',
     'Subject to Bengaluru jurisdiction.');

SELECT setval('organizations_id_seq', (SELECT MAX(id) FROM organizations));

INSERT INTO branches (id, organization_id, name, code, address, phone, gstin, state_code)
VALUES
    (1, 1, 'Main Showroom', 'MUM-01', '14 Zaveri Bazaar, Kalbadevi, Mumbai 400002', '+91 98200 11223', '27AABCM1234F1Z5', '27'),
    (2, 2, 'Royal Flagship', 'BLR-01', '88 MG Road, Bengaluru 560001', '+91 98450 99887', '29AABCR5678G1Z9', '29');

SELECT setval('branches_id_seq', (SELECT MAX(id) FROM branches));

INSERT INTO invoice_sequences (organization_id, next_seq) VALUES (1, 1), (2, 1);

INSERT INTO gold_rates (organization_id, metal_type, purity_code, touch_per_mille, rate_per_gram, effective_date, is_current)
VALUES
    (1, 'GOLD', '24K', 999, 7640.00, CURRENT_DATE, TRUE),
    (1, 'GOLD', '22K', 916, 7000.00, CURRENT_DATE, TRUE),
    (1, 'GOLD', '18K', 750, 5730.00, CURRENT_DATE, TRUE),
    (1, 'SILVER', 'SIL925', 925, 90.00, CURRENT_DATE, TRUE),
    (2, 'GOLD', '24K', 999, 7700.00, CURRENT_DATE, TRUE),
    (2, 'GOLD', '22K', 916, 7050.00, CURRENT_DATE, TRUE);

INSERT INTO customers (id, organization_id, branch_id, name, mobile, email, address, gstin, balance, total_spent, is_walk_in)
VALUES
    (1, 1, 1, 'Walk-in Customer', NULL, NULL, NULL, NULL, 0.00, 0.00, TRUE),
    (2, 1, 1, 'Aarav Sharma', '9820112233', 'aarav.sharma@example.com', 'Bandra West, Mumbai 400050', NULL, 0.00, 0.00, FALSE),
    (3, 1, 1, 'Priya Patel', '9819223344', 'priya.patel@example.com', 'Juhu Tara Road, Mumbai 400049', '27AAAPP9988K1Z2', 0.00, 0.00, FALSE),
    (4, 1, 1, 'Meera Nair', '9867334455', 'meera.nair@example.com', 'Powai, Mumbai 400076', NULL, 0.00, 0.00, FALSE),
    (5, 2, 2, 'Vikram Rao', '9845001122', 'vikram.rao@example.com', 'Indiranagar, Bengaluru 560038', NULL, 0.00, 0.00, FALSE);

SELECT setval('customers_id_seq', (SELECT MAX(id) FROM customers));

INSERT INTO products (
    id, organization_id, branch_id, sku, barcode, name, category, metal_type, purity_code,
    gross_weight, stone_weight, net_weight, available_qty, reorder_level,
    making_charge_per_gram, wastage_percent, stone_charges, additional_charges, cost_price, hsn_code
) VALUES
    (1, 1, 1, 'NK-001', '890100100001', 'Temple necklace', 'Necklace', 'GOLD', '22K',
     18.500, 2.000, 16.500, 3, 1, 500.00, 3.00, 25000.00, 0.00, 118000.00, '7113'),
    (2, 1, 1, 'BG-002', '890100100002', 'Plain bangle', 'Bangle', 'GOLD', '22K',
     12.400, 0.000, 12.400, 4, 1, 450.00, 2.50, 0.00, 0.00, 82000.00, '7113'),
    (3, 1, 1, 'RG-003', '890100100003', 'Diamond ring', 'Ring', 'GOLD', '18K',
     4.200, 0.600, 3.600, 2, 1, 800.00, 2.00, 18000.00, 0.00, 41000.00, '7113'),
    (4, 1, 1, 'MS-004', '890100100004', 'Mangalsutra', 'Chain', 'GOLD', '22K',
     9.800, 0.800, 9.000, 3, 1, 550.00, 3.00, 4000.00, 0.00, 66000.00, '7113'),
    (5, 1, 1, 'AN-005', '890100100005', 'Silver anklet', 'Anklet', 'SILVER', 'SIL925',
     42.000, 0.000, 42.000, 6, 2, 12.00, 5.00, 0.00, 0.00, 3300.00, '7113'),
    (6, 1, 1, 'CN-006', '890100100006', 'Gold coin 10 g', 'Coin', 'GOLD', '24K',
     10.000, 0.000, 10.000, 5, 2, 200.00, 0.00, 0.00, 0.00, 75500.00, '7118'),
    (7, 2, 2, 'RG-999', '890200100999', 'Royal Solitaire Ring', 'Ring', 'GOLD', '22K',
     6.500, 0.500, 6.000, 2, 1, 900.00, 2.00, 12000.00, 0.00, 55000.00, '7113');

SELECT setval('products_id_seq', (SELECT MAX(id) FROM products));
