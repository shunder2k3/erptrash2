-- ============================================================
-- ERP DATABASE SCHEMA  |  PostgreSQL 15+  |  v1.0
-- ============================================================
-- Conventions:
--   PK:  id UUID DEFAULT gen_random_uuid()
--   Soft delete:  deleted_at TIMESTAMPTZ
--   Audit:  created_at, updated_at, created_by, updated_by
--   Money:  NUMERIC(18,2)
--   Enum types defined at top
-- ============================================================

-- ─────────────────────────────────────────
-- EXTENSIONS
-- ─────────────────────────────────────────
CREATE EXTENSION IF NOT EXISTS "pgcrypto";
CREATE EXTENSION IF NOT EXISTS "pg_trgm";   -- full-text search
CREATE EXTENSION IF NOT EXISTS "ltree";     -- org hierarchy

-- ─────────────────────────────────────────
-- ENUM TYPES
-- ─────────────────────────────────────────
CREATE TYPE doc_status      AS ENUM ('draft','pending','approved','rejected','cancelled','posted','closed');
CREATE TYPE move_type       AS ENUM ('in','out','transfer','adjustment');
CREATE TYPE contract_type   AS ENUM ('fulltime','parttime','probation','contractor');
CREATE TYPE emp_status      AS ENUM ('active','on_leave','resigned','terminated');
CREATE TYPE account_type    AS ENUM ('asset','liability','equity','revenue','expense');
CREATE TYPE billing_model   AS ENUM ('time_material','fixed_price','milestone');
CREATE TYPE approval_action AS ENUM ('approve','reject','delegate','escalate');
CREATE TYPE leave_type      AS ENUM ('annual','sick','maternity','paternity','unpaid','other');
CREATE TYPE qc_result       AS ENUM ('pass','fail','conditional_pass');
CREATE TYPE price_method    AS ENUM ('fifo','fefo','avco','standard');

-- ============================================================
-- SECTION 1: SHARED / FOUNDATION
-- ============================================================

CREATE TABLE organizations (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code          VARCHAR(20) UNIQUE NOT NULL,
    name          VARCHAR(200) NOT NULL,
    parent_id     UUID REFERENCES organizations(id),
    org_type      VARCHAR(30) NOT NULL,   -- company | branch | department | division
    path          LTREE,                  -- e.g. root.hanoi.sales
    address       TEXT,
    tax_code      VARCHAR(20),
    is_active     BOOLEAN DEFAULT TRUE,
    created_at    TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE fiscal_years (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES organizations(id),
    year_name   VARCHAR(20) NOT NULL,
    start_date  DATE NOT NULL,
    end_date    DATE NOT NULL,
    status      VARCHAR(20) DEFAULT 'active', -- active | closed
    UNIQUE(org_id, year_name)
);

CREATE TABLE fiscal_periods (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fiscal_year_id UUID NOT NULL REFERENCES fiscal_years(id),
    period_no     SMALLINT NOT NULL,       -- 1..12
    start_date    DATE NOT NULL,
    end_date      DATE NOT NULL,
    status        VARCHAR(20) DEFAULT 'open', -- open | closed
    UNIQUE(fiscal_year_id, period_no)
);

CREATE TABLE currencies (
    code         CHAR(3) PRIMARY KEY,      -- USD, VND, EUR
    name         VARCHAR(50) NOT NULL,
    symbol       VARCHAR(5),
    is_base      BOOLEAN DEFAULT FALSE,    -- only 1 base currency
    decimal_places SMALLINT DEFAULT 2
);

CREATE TABLE exchange_rates (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    from_currency CHAR(3) NOT NULL REFERENCES currencies(code),
    to_currency   CHAR(3) NOT NULL REFERENCES currencies(code),
    rate          NUMERIC(18,6) NOT NULL,
    rate_date     DATE NOT NULL,
    source        VARCHAR(50),            -- manual | auto | bank
    UNIQUE(from_currency, to_currency, rate_date)
);

CREATE TABLE number_sequences (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES organizations(id),
    doc_type    VARCHAR(50) NOT NULL,     -- PO, SO, INV, JE ...
    prefix      VARCHAR(20),
    last_number BIGINT DEFAULT 0,
    pad_length  SMALLINT DEFAULT 5,
    UNIQUE(org_id, doc_type)
);

-- ============================================================
-- SECTION 2: AUTH / RBAC
-- ============================================================

CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id        UUID NOT NULL REFERENCES organizations(id),
    username      VARCHAR(100) UNIQUE NOT NULL,
    email         VARCHAR(200) UNIQUE NOT NULL,
    password_hash TEXT NOT NULL,
    full_name     VARCHAR(200),
    is_active     BOOLEAN DEFAULT TRUE,
    mfa_enabled   BOOLEAN DEFAULT FALSE,
    mfa_secret    TEXT,
    last_login_at TIMESTAMPTZ,
    failed_attempts SMALLINT DEFAULT 0,
    locked_until  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE roles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES organizations(id),
    code        VARCHAR(50) NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    UNIQUE(org_id, code)
);

CREATE TABLE permissions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    module      VARCHAR(50) NOT NULL,     -- FIN, SCM, WMS ...
    resource    VARCHAR(100) NOT NULL,    -- PurchaseOrder, JournalEntry ...
    action      VARCHAR(30) NOT NULL,     -- create, read, update, delete, approve, export
    scope       VARCHAR(30) DEFAULT 'own' -- own | department | branch | all
);

CREATE TABLE role_permissions (
    role_id       UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE user_roles (
    user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id    UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    granted_at TIMESTAMPTZ DEFAULT NOW(),
    granted_by UUID REFERENCES users(id),
    expires_at TIMESTAMPTZ,
    PRIMARY KEY (user_id, role_id)
);

-- Approval delegation
CREATE TABLE approval_delegations (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    delegator_id UUID NOT NULL REFERENCES users(id),
    delegate_id  UUID NOT NULL REFERENCES users(id),
    doc_types    TEXT[],                  -- null = all
    from_date    DATE NOT NULL,
    to_date      DATE NOT NULL,
    reason       TEXT,
    is_active    BOOLEAN DEFAULT TRUE
);

-- ============================================================
-- SECTION 3: AUDIT LOG
-- ============================================================

CREATE TABLE audit_logs (
    id             BIGSERIAL PRIMARY KEY,
    ts             TIMESTAMPTZ DEFAULT NOW(),
    user_id        UUID REFERENCES users(id),
    user_name      VARCHAR(200),
    ip_address     INET,
    org_id         UUID,
    module         VARCHAR(50),
    entity         VARCHAR(100),
    entity_id      UUID,
    action         VARCHAR(30),           -- create|update|delete|approve|export|login
    old_value      JSONB,
    new_value      JSONB,
    change_reason  TEXT,
    correlation_id UUID
) PARTITION BY RANGE (ts);

-- Monthly partitions (example for 2026)
CREATE TABLE audit_logs_2026_01 PARTITION OF audit_logs
    FOR VALUES FROM ('2026-01-01') TO ('2026-02-01');
CREATE TABLE audit_logs_2026_02 PARTITION OF audit_logs
    FOR VALUES FROM ('2026-02-01') TO ('2026-03-01');
-- (create remaining months similarly)

-- ============================================================
-- SECTION 4: FINANCE (FIN)
-- ============================================================

CREATE TABLE chart_of_accounts (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id           UUID NOT NULL REFERENCES organizations(id),
    code             VARCHAR(20) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    account_type     account_type NOT NULL,
    parent_id        UUID REFERENCES chart_of_accounts(id),
    is_control_acct  BOOLEAN DEFAULT FALSE,  -- no manual JE allowed
    allow_multi_curr BOOLEAN DEFAULT FALSE,
    is_active        BOOLEAN DEFAULT TRUE,
    UNIQUE(org_id, code)
);

CREATE TABLE cost_centers (
    id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id    UUID NOT NULL REFERENCES organizations(id),
    code      VARCHAR(30) UNIQUE NOT NULL,
    name      VARCHAR(200) NOT NULL,
    parent_id UUID REFERENCES cost_centers(id),
    is_active BOOLEAN DEFAULT TRUE
);

CREATE TABLE journal_entries (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    entry_no        VARCHAR(30) UNIQUE NOT NULL,
    entry_date      DATE NOT NULL,
    posting_date    DATE NOT NULL,
    period_id       UUID NOT NULL REFERENCES fiscal_periods(id),
    status          doc_status DEFAULT 'draft',
    description     TEXT,
    currency        CHAR(3) NOT NULL REFERENCES currencies(code),
    exchange_rate   NUMERIC(18,6) DEFAULT 1,
    source_module   VARCHAR(50),          -- SCM | WMS | CRM | HRM ...
    source_doc_id   UUID,
    total_debit     NUMERIC(18,2) DEFAULT 0,
    total_credit    NUMERIC(18,2) DEFAULT 0,
    posted_by       UUID REFERENCES users(id),
    posted_at       TIMESTAMPTZ,
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    created_by      UUID REFERENCES users(id),
    CONSTRAINT je_balanced CHECK (total_debit = total_credit)
);

CREATE TABLE journal_entry_lines (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    je_id          UUID NOT NULL REFERENCES journal_entries(id) ON DELETE CASCADE,
    line_no        SMALLINT NOT NULL,
    account_id     UUID NOT NULL REFERENCES chart_of_accounts(id),
    cost_center_id UUID REFERENCES cost_centers(id),
    project_id     UUID,                  -- FK to projects
    debit          NUMERIC(18,2) DEFAULT 0,
    credit         NUMERIC(18,2) DEFAULT 0,
    description    TEXT,
    currency       CHAR(3) REFERENCES currencies(code),
    fx_amount      NUMERIC(18,2),         -- amount in original currency
    CONSTRAINT line_one_side CHECK (NOT (debit > 0 AND credit > 0))
);

CREATE TABLE budgets (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    fiscal_year_id  UUID NOT NULL REFERENCES fiscal_years(id),
    cost_center_id  UUID REFERENCES cost_centers(id),
    account_id      UUID NOT NULL REFERENCES chart_of_accounts(id),
    jan NUMERIC(18,2) DEFAULT 0, feb NUMERIC(18,2) DEFAULT 0,
    mar NUMERIC(18,2) DEFAULT 0, apr NUMERIC(18,2) DEFAULT 0,
    may NUMERIC(18,2) DEFAULT 0, jun NUMERIC(18,2) DEFAULT 0,
    jul NUMERIC(18,2) DEFAULT 0, aug NUMERIC(18,2) DEFAULT 0,
    sep NUMERIC(18,2) DEFAULT 0, oct NUMERIC(18,2) DEFAULT 0,
    nov NUMERIC(18,2) DEFAULT 0, dec NUMERIC(18,2) DEFAULT 0,
    status          doc_status DEFAULT 'draft',
    approved_by     UUID REFERENCES users(id),
    UNIQUE(org_id, fiscal_year_id, cost_center_id, account_id)
);

-- ============================================================
-- SECTION 5: VENDORS & CUSTOMERS (MASTER)
-- ============================================================

CREATE TABLE vendors (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id        UUID NOT NULL REFERENCES organizations(id),
    code          VARCHAR(30) UNIQUE NOT NULL,
    name          VARCHAR(300) NOT NULL,
    tax_code      VARCHAR(20),
    payment_terms SMALLINT DEFAULT 30,    -- days NET
    currency      CHAR(3) DEFAULT 'VND' REFERENCES currencies(code),
    credit_limit  NUMERIC(18,2) DEFAULT 0,
    score         NUMERIC(5,2),           -- 0..100 vendor evaluation
    is_blacklist  BOOLEAN DEFAULT FALSE,
    is_active     BOOLEAN DEFAULT TRUE,
    created_at    TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE customers (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    code            VARCHAR(30) UNIQUE NOT NULL,
    name            VARCHAR(300) NOT NULL,
    tax_code        VARCHAR(20),
    payment_terms   SMALLINT DEFAULT 0,
    currency        CHAR(3) DEFAULT 'VND' REFERENCES currencies(code),
    credit_limit    NUMERIC(18,2) DEFAULT 0,
    outstanding_bal NUMERIC(18,2) DEFAULT 0,
    overdue_amount  NUMERIC(18,2) DEFAULT 0,
    sales_rep_id    UUID REFERENCES users(id),
    is_active       BOOLEAN DEFAULT TRUE,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE contact_addresses (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    party_type  VARCHAR(20) NOT NULL,     -- vendor | customer
    party_id    UUID NOT NULL,
    addr_type   VARCHAR(20) DEFAULT 'billing', -- billing | shipping | both
    address     TEXT,
    city        VARCHAR(100),
    province    VARCHAR(100),
    country     CHAR(2) DEFAULT 'VN',
    phone       VARCHAR(30),
    email       VARCHAR(200),
    is_default  BOOLEAN DEFAULT FALSE
);

-- ============================================================
-- SECTION 6: PRODUCTS / ITEMS
-- ============================================================

CREATE TABLE uoms (
    id      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code    VARCHAR(20) UNIQUE NOT NULL,
    name    VARCHAR(50) NOT NULL
);

CREATE TABLE item_categories (
    id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code      VARCHAR(30) UNIQUE NOT NULL,
    name      VARCHAR(100) NOT NULL,
    parent_id UUID REFERENCES item_categories(id)
);

CREATE TABLE items (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    sku             VARCHAR(50) UNIQUE NOT NULL,
    barcode         VARCHAR(50),
    name            VARCHAR(300) NOT NULL,
    category_id     UUID REFERENCES item_categories(id),
    uom_id          UUID NOT NULL REFERENCES uoms(id),
    item_type       VARCHAR(30) DEFAULT 'product', -- product | service | raw_material | semi
    cost_method     price_method DEFAULT 'avco',
    lot_tracking    BOOLEAN DEFAULT FALSE,
    serial_tracking BOOLEAN DEFAULT FALSE,
    min_stock       NUMERIC(18,3) DEFAULT 0,
    reorder_point   NUMERIC(18,3) DEFAULT 0,
    reorder_qty     NUMERIC(18,3) DEFAULT 0,
    sale_price      NUMERIC(18,2) DEFAULT 0,
    cost_price      NUMERIC(18,2) DEFAULT 0,
    is_active       BOOLEAN DEFAULT TRUE
);

CREATE TABLE item_uom_conversions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    item_id     UUID NOT NULL REFERENCES items(id),
    from_uom_id UUID NOT NULL REFERENCES uoms(id),
    to_uom_id   UUID NOT NULL REFERENCES uoms(id),
    factor      NUMERIC(18,6) NOT NULL,
    UNIQUE(item_id, from_uom_id, to_uom_id)
);

-- ============================================================
-- SECTION 7: WAREHOUSE / INVENTORY (WMS)
-- ============================================================

CREATE TABLE warehouses (
    id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id    UUID NOT NULL REFERENCES organizations(id),
    code      VARCHAR(30) UNIQUE NOT NULL,
    name      VARCHAR(200) NOT NULL,
    address   TEXT,
    is_active BOOLEAN DEFAULT TRUE
);

CREATE TABLE warehouse_locations (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    warehouse_id UUID NOT NULL REFERENCES warehouses(id),
    code         VARCHAR(50) NOT NULL,
    name         VARCHAR(100),
    zone         VARCHAR(30),             -- storage | cold | hazardous
    aisle        VARCHAR(10),
    row          VARCHAR(10),
    bin          VARCHAR(10),
    is_active    BOOLEAN DEFAULT TRUE,
    UNIQUE(warehouse_id, code)
);

CREATE TABLE stock_lots (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    item_id         UUID NOT NULL REFERENCES items(id),
    lot_no          VARCHAR(50) NOT NULL,
    manufacture_date DATE,
    expiry_date     DATE,
    supplier_lot_no VARCHAR(50),
    UNIQUE(item_id, lot_no)
);

CREATE TABLE stock_serials (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    item_id     UUID NOT NULL REFERENCES items(id),
    serial_no   VARCHAR(100) UNIQUE NOT NULL,
    lot_id      UUID REFERENCES stock_lots(id),
    status      VARCHAR(20) DEFAULT 'in_stock' -- in_stock | sold | scrapped
);

-- Real-time stock balance (denormalized for performance)
CREATE TABLE stock_balances (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    warehouse_id UUID NOT NULL REFERENCES warehouses(id),
    location_id  UUID REFERENCES warehouse_locations(id),
    item_id      UUID NOT NULL REFERENCES items(id),
    lot_id       UUID REFERENCES stock_lots(id),
    qty_on_hand  NUMERIC(18,3) DEFAULT 0,
    qty_reserved NUMERIC(18,3) DEFAULT 0,  -- committed to SO/MO
    qty_available NUMERIC(18,3) GENERATED ALWAYS AS (qty_on_hand - qty_reserved) STORED,
    avg_cost     NUMERIC(18,6) DEFAULT 0,
    updated_at   TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(warehouse_id, location_id, item_id, lot_id)
);

CREATE TABLE stock_moves (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    move_no         VARCHAR(30) UNIQUE NOT NULL,
    move_type       move_type NOT NULL,
    move_date       DATE NOT NULL,
    warehouse_id    UUID REFERENCES warehouses(id),
    src_location_id UUID REFERENCES warehouse_locations(id),
    dst_location_id UUID REFERENCES warehouse_locations(id),
    item_id         UUID NOT NULL REFERENCES items(id),
    lot_id          UUID REFERENCES stock_lots(id),
    serial_id       UUID REFERENCES stock_serials(id),
    qty             NUMERIC(18,3) NOT NULL,
    uom_id          UUID NOT NULL REFERENCES uoms(id),
    unit_cost       NUMERIC(18,6),
    total_cost      NUMERIC(18,2),
    source_module   VARCHAR(50),
    source_doc_id   UUID,
    status          doc_status DEFAULT 'draft',
    posted_at       TIMESTAMPTZ,
    created_by      UUID REFERENCES users(id),
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- SECTION 8: PROCUREMENT (SCM)
-- ============================================================

CREATE TABLE purchase_requisitions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    pr_no           VARCHAR(30) UNIQUE NOT NULL,
    requested_by    UUID NOT NULL REFERENCES users(id),
    dept_id         UUID REFERENCES organizations(id),
    required_date   DATE,
    status          doc_status DEFAULT 'draft',
    total_amount    NUMERIC(18,2) DEFAULT 0,
    notes           TEXT,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE pr_lines (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pr_id       UUID NOT NULL REFERENCES purchase_requisitions(id) ON DELETE CASCADE,
    item_id     UUID NOT NULL REFERENCES items(id),
    qty         NUMERIC(18,3) NOT NULL,
    uom_id      UUID NOT NULL REFERENCES uoms(id),
    est_price   NUMERIC(18,2),
    notes       TEXT
);

CREATE TABLE purchase_orders (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    po_no           VARCHAR(30) UNIQUE NOT NULL,
    vendor_id       UUID NOT NULL REFERENCES vendors(id),
    pr_id           UUID REFERENCES purchase_requisitions(id),
    order_date      DATE NOT NULL,
    expected_date   DATE,
    currency        CHAR(3) NOT NULL REFERENCES currencies(code),
    exchange_rate   NUMERIC(18,6) DEFAULT 1,
    subtotal        NUMERIC(18,2) DEFAULT 0,
    tax_amount      NUMERIC(18,2) DEFAULT 0,
    total_amount    NUMERIC(18,2) DEFAULT 0,
    status          doc_status DEFAULT 'draft',
    warehouse_id    UUID REFERENCES warehouses(id),
    payment_terms   SMALLINT,
    notes           TEXT,
    approved_by     UUID REFERENCES users(id),
    approved_at     TIMESTAMPTZ,
    created_by      UUID REFERENCES users(id),
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE po_lines (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    po_id           UUID NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
    item_id         UUID NOT NULL REFERENCES items(id),
    qty_ordered     NUMERIC(18,3) NOT NULL,
    qty_received    NUMERIC(18,3) DEFAULT 0,
    qty_invoiced    NUMERIC(18,3) DEFAULT 0,
    uom_id          UUID NOT NULL REFERENCES uoms(id),
    unit_price      NUMERIC(18,6) NOT NULL,
    discount_pct    NUMERIC(5,2) DEFAULT 0,
    tax_pct         NUMERIC(5,2) DEFAULT 0,
    line_total      NUMERIC(18,2) NOT NULL
);

CREATE TABLE goods_receipts (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id       UUID NOT NULL REFERENCES organizations(id),
    grn_no       VARCHAR(30) UNIQUE NOT NULL,
    po_id        UUID REFERENCES purchase_orders(id),
    vendor_id    UUID NOT NULL REFERENCES vendors(id),
    receipt_date DATE NOT NULL,
    warehouse_id UUID NOT NULL REFERENCES warehouses(id),
    status       doc_status DEFAULT 'draft',
    notes        TEXT,
    created_by   UUID REFERENCES users(id),
    created_at   TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE grn_lines (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    grn_id       UUID NOT NULL REFERENCES goods_receipts(id) ON DELETE CASCADE,
    po_line_id   UUID REFERENCES po_lines(id),
    item_id      UUID NOT NULL REFERENCES items(id),
    lot_id       UUID REFERENCES stock_lots(id),
    qty_received NUMERIC(18,3) NOT NULL,
    uom_id       UUID NOT NULL REFERENCES uoms(id),
    unit_cost    NUMERIC(18,6),
    qc_result    qc_result,
    qc_notes     TEXT
);

CREATE TABLE vendor_invoices (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id        UUID NOT NULL REFERENCES organizations(id),
    invoice_no    VARCHAR(30) UNIQUE NOT NULL,
    vendor_id     UUID NOT NULL REFERENCES vendors(id),
    po_id         UUID REFERENCES purchase_orders(id),
    grn_id        UUID REFERENCES goods_receipts(id),
    invoice_date  DATE NOT NULL,
    due_date      DATE,
    currency      CHAR(3) NOT NULL REFERENCES currencies(code),
    subtotal      NUMERIC(18,2),
    tax_amount    NUMERIC(18,2),
    total_amount  NUMERIC(18,2) NOT NULL,
    paid_amount   NUMERIC(18,2) DEFAULT 0,
    status        doc_status DEFAULT 'draft',  -- draft|approved|partial|paid
    matching_ok   BOOLEAN DEFAULT FALSE,        -- 3-way match flag
    created_by    UUID REFERENCES users(id),
    created_at    TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- SECTION 9: SALES / CRM
-- ============================================================

CREATE TABLE sales_leads (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id         UUID NOT NULL REFERENCES organizations(id),
    title          VARCHAR(300),
    customer_id    UUID REFERENCES customers(id),
    contact_name   VARCHAR(200),
    contact_email  VARCHAR(200),
    source         VARCHAR(50),           -- web | referral | cold_call ...
    score          NUMERIC(5,2) DEFAULT 0,
    stage          VARCHAR(30) DEFAULT 'new', -- new|qualified|proposal|negotiation|won|lost
    est_value      NUMERIC(18,2),
    expected_close DATE,
    owner_id       UUID REFERENCES users(id),
    lost_reason    TEXT,
    created_at     TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE pricelists (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id     UUID NOT NULL REFERENCES organizations(id),
    code       VARCHAR(30) UNIQUE NOT NULL,
    name       VARCHAR(100) NOT NULL,
    currency   CHAR(3) NOT NULL REFERENCES currencies(code),
    valid_from DATE,
    valid_to   DATE,
    is_active  BOOLEAN DEFAULT TRUE
);

CREATE TABLE pricelist_items (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pricelist_id UUID NOT NULL REFERENCES pricelists(id) ON DELETE CASCADE,
    item_id      UUID NOT NULL REFERENCES items(id),
    min_qty      NUMERIC(18,3) DEFAULT 1,
    price        NUMERIC(18,6) NOT NULL,
    UNIQUE(pricelist_id, item_id, min_qty)
);

CREATE TABLE sales_orders (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    so_no           VARCHAR(30) UNIQUE NOT NULL,
    customer_id     UUID NOT NULL REFERENCES customers(id),
    lead_id         UUID REFERENCES sales_leads(id),
    order_date      DATE NOT NULL,
    delivery_date   DATE,
    pricelist_id    UUID REFERENCES pricelists(id),
    currency        CHAR(3) NOT NULL REFERENCES currencies(code),
    exchange_rate   NUMERIC(18,6) DEFAULT 1,
    subtotal        NUMERIC(18,2) DEFAULT 0,
    discount_amount NUMERIC(18,2) DEFAULT 0,
    tax_amount      NUMERIC(18,2) DEFAULT 0,
    total_amount    NUMERIC(18,2) DEFAULT 0,
    status          doc_status DEFAULT 'draft',
    warehouse_id    UUID REFERENCES warehouses(id),
    sales_rep_id    UUID REFERENCES users(id),
    notes           TEXT,
    approved_by     UUID REFERENCES users(id),
    approved_at     TIMESTAMPTZ,
    created_by      UUID REFERENCES users(id),
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE so_lines (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    so_id           UUID NOT NULL REFERENCES sales_orders(id) ON DELETE CASCADE,
    item_id         UUID NOT NULL REFERENCES items(id),
    qty_ordered     NUMERIC(18,3) NOT NULL,
    qty_delivered   NUMERIC(18,3) DEFAULT 0,
    qty_invoiced    NUMERIC(18,3) DEFAULT 0,
    uom_id          UUID NOT NULL REFERENCES uoms(id),
    unit_price      NUMERIC(18,6) NOT NULL,
    discount_pct    NUMERIC(5,2) DEFAULT 0,
    tax_pct         NUMERIC(5,2) DEFAULT 0,
    line_total      NUMERIC(18,2) NOT NULL
);

CREATE TABLE delivery_orders (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    do_no           VARCHAR(30) UNIQUE NOT NULL,
    so_id           UUID NOT NULL REFERENCES sales_orders(id),
    customer_id     UUID NOT NULL REFERENCES customers(id),
    scheduled_date  DATE,
    shipped_date    DATE,
    delivered_date  DATE,
    status          doc_status DEFAULT 'draft', -- draft|picking|packed|shipped|delivered
    carrier         VARCHAR(100),
    tracking_no     VARCHAR(100),
    ship_address_id UUID REFERENCES contact_addresses(id),
    created_by      UUID REFERENCES users(id),
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE sales_invoices (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id         UUID NOT NULL REFERENCES organizations(id),
    invoice_no     VARCHAR(30) UNIQUE NOT NULL,
    customer_id    UUID NOT NULL REFERENCES customers(id),
    so_id          UUID REFERENCES sales_orders(id),
    do_id          UUID REFERENCES delivery_orders(id),
    invoice_date   DATE NOT NULL,
    due_date       DATE,
    currency       CHAR(3) NOT NULL REFERENCES currencies(code),
    subtotal       NUMERIC(18,2),
    tax_amount     NUMERIC(18,2),
    total_amount   NUMERIC(18,2) NOT NULL,
    paid_amount    NUMERIC(18,2) DEFAULT 0,
    status         doc_status DEFAULT 'draft',  -- draft|sent|partial|paid|overdue
    e_invoice_no   VARCHAR(50),                  -- electronic invoice number
    created_by     UUID REFERENCES users(id),
    created_at     TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE commissions (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sales_rep_id   UUID NOT NULL REFERENCES users(id),
    invoice_id     UUID NOT NULL REFERENCES sales_invoices(id),
    base_amount    NUMERIC(18,2),
    rate           NUMERIC(5,4),
    commission_amt NUMERIC(18,2),
    period_month   CHAR(7) NOT NULL,              -- 2026-04
    status         VARCHAR(20) DEFAULT 'pending', -- pending|paid
    UNIQUE(sales_rep_id, invoice_id)
);

-- ============================================================
-- SECTION 10: MANUFACTURING (MFG)
-- ============================================================

CREATE TABLE bill_of_materials (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id           UUID NOT NULL REFERENCES organizations(id),
    finished_item_id UUID NOT NULL REFERENCES items(id),
    version          VARCHAR(20) DEFAULT '1.0',
    base_qty         NUMERIC(18,3) DEFAULT 1,
    uom_id           UUID NOT NULL REFERENCES uoms(id),
    is_active        BOOLEAN DEFAULT TRUE,
    UNIQUE(org_id, finished_item_id, version)
);

CREATE TABLE bom_components (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    bom_id       UUID NOT NULL REFERENCES bill_of_materials(id) ON DELETE CASCADE,
    item_id      UUID NOT NULL REFERENCES items(id),
    qty          NUMERIC(18,6) NOT NULL,
    uom_id       UUID NOT NULL REFERENCES uoms(id),
    scrap_factor NUMERIC(5,4) DEFAULT 0
);

CREATE TABLE work_centers (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    code            VARCHAR(30) UNIQUE NOT NULL,
    name            VARCHAR(100) NOT NULL,
    capacity_hrs    NUMERIC(6,2) DEFAULT 8,  -- hours/day
    cost_per_hr     NUMERIC(18,4),
    efficiency_pct  NUMERIC(5,2) DEFAULT 100,
    is_active       BOOLEAN DEFAULT TRUE
);

CREATE TABLE production_orders (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id           UUID NOT NULL REFERENCES organizations(id),
    mo_no            VARCHAR(30) UNIQUE NOT NULL,
    bom_id           UUID NOT NULL REFERENCES bill_of_materials(id),
    finished_item_id UUID NOT NULL REFERENCES items(id),
    planned_qty      NUMERIC(18,3) NOT NULL,
    actual_qty       NUMERIC(18,3) DEFAULT 0,
    planned_start    DATE,
    planned_end      DATE,
    actual_start     TIMESTAMPTZ,
    actual_end       TIMESTAMPTZ,
    warehouse_id     UUID REFERENCES warehouses(id),
    status           doc_status DEFAULT 'draft',
    so_id            UUID REFERENCES sales_orders(id),
    created_by       UUID REFERENCES users(id),
    created_at       TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE mo_material_consumption (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    mo_id       UUID NOT NULL REFERENCES production_orders(id) ON DELETE CASCADE,
    item_id     UUID NOT NULL REFERENCES items(id),
    lot_id      UUID REFERENCES stock_lots(id),
    planned_qty NUMERIC(18,3),
    actual_qty  NUMERIC(18,3) DEFAULT 0,
    uom_id      UUID NOT NULL REFERENCES uoms(id),
    unit_cost   NUMERIC(18,6)
);

CREATE TABLE qc_inspections (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    ref_type        VARCHAR(30) NOT NULL,   -- grn | mo | delivery
    ref_id          UUID NOT NULL,
    item_id         UUID NOT NULL REFERENCES items(id),
    lot_id          UUID REFERENCES stock_lots(id),
    inspect_date    DATE NOT NULL,
    qty_inspected   NUMERIC(18,3),
    qty_passed      NUMERIC(18,3),
    qty_failed      NUMERIC(18,3),
    result          qc_result NOT NULL,
    notes           TEXT,
    inspector_id    UUID REFERENCES users(id)
);

-- ============================================================
-- SECTION 11: HUMAN RESOURCES (HRM)
-- ============================================================

CREATE TABLE job_positions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES organizations(id),
    code        VARCHAR(30) UNIQUE NOT NULL,
    title       VARCHAR(200) NOT NULL,
    dept_id     UUID REFERENCES organizations(id),
    salary_min  NUMERIC(18,2),
    salary_max  NUMERIC(18,2),
    is_active   BOOLEAN DEFAULT TRUE
);

CREATE TABLE employees (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES organizations(id),
    emp_code        VARCHAR(20) UNIQUE NOT NULL,
    user_id         UUID UNIQUE REFERENCES users(id),
    full_name       VARCHAR(200) NOT NULL,
    national_id     VARCHAR(20) UNIQUE,
    dob             DATE,
    gender          CHAR(1),
    phone           VARCHAR(20),
    email           VARCHAR(200),
    dept_id         UUID REFERENCES organizations(id),
    position_id     UUID REFERENCES job_positions(id),
    manager_id      UUID REFERENCES employees(id),
    contract_type   contract_type NOT NULL,
    start_date      DATE NOT NULL,
    end_date        DATE,
    base_salary     NUMERIC(18,2) NOT NULL DEFAULT 0,
    bank_account    VARCHAR(30),
    bank_name       VARCHAR(100),
    status          emp_status DEFAULT 'active',
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE employee_allowances (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES employees(id) ON DELETE CASCADE,
    type        VARCHAR(50) NOT NULL,     -- housing | transport | phone | meal ...
    amount      NUMERIC(18,2) NOT NULL,
    taxable     BOOLEAN DEFAULT FALSE,
    valid_from  DATE NOT NULL,
    valid_to    DATE
);

CREATE TABLE leave_requests (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id  UUID NOT NULL REFERENCES employees(id),
    leave_type   leave_type NOT NULL,
    from_date    DATE NOT NULL,
    to_date      DATE NOT NULL,
    days         NUMERIC(4,1),
    reason       TEXT,
    status       doc_status DEFAULT 'draft',
    approved_by  UUID REFERENCES users(id),
    approved_at  TIMESTAMPTZ,
    created_at   TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE attendance_records (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id   UUID NOT NULL REFERENCES employees(id),
    work_date     DATE NOT NULL,
    check_in      TIMESTAMPTZ,
    check_out     TIMESTAMPTZ,
    regular_hrs   NUMERIC(5,2) DEFAULT 0,
    overtime_hrs  NUMERIC(5,2) DEFAULT 0,
    source        VARCHAR(20) DEFAULT 'biometric', -- biometric | app | manual
    approved      BOOLEAN DEFAULT FALSE,
    UNIQUE(employee_id, work_date)
);

CREATE TABLE payroll_runs (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id        UUID NOT NULL REFERENCES organizations(id),
    period_month  CHAR(7) NOT NULL,        -- 2026-04
    run_date      DATE,
    status        doc_status DEFAULT 'draft',
    total_gross   NUMERIC(18,2) DEFAULT 0,
    total_net     NUMERIC(18,2) DEFAULT 0,
    approved_by   UUID REFERENCES users(id),
    approved_at   TIMESTAMPTZ,
    UNIQUE(org_id, period_month)
);

CREATE TABLE payslips (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payroll_run_id   UUID NOT NULL REFERENCES payroll_runs(id),
    employee_id      UUID NOT NULL REFERENCES employees(id),
    base_salary      NUMERIC(18,2),
    allowances       NUMERIC(18,2) DEFAULT 0,
    overtime_pay     NUMERIC(18,2) DEFAULT 0,
    commissions      NUMERIC(18,2) DEFAULT 0,
    bonuses          NUMERIC(18,2) DEFAULT 0,
    gross_salary     NUMERIC(18,2) NOT NULL,
    bhxh_emp         NUMERIC(18,2) DEFAULT 0,  -- 8%
    bhyt_emp         NUMERIC(18,2) DEFAULT 0,  -- 1.5%
    bhtn_emp         NUMERIC(18,2) DEFAULT 0,  -- 1%
    pit              NUMERIC(18,2) DEFAULT 0,
    total_deductions NUMERIC(18,2) DEFAULT 0,
    net_salary       NUMERIC(18,2) NOT NULL,
    UNIQUE(payroll_run_id, employee_id)
);

CREATE TABLE kpi_reviews (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id   UUID NOT NULL REFERENCES employees(id),
    review_period CHAR(7) NOT NULL,       -- 2026-06 (mid) or 2026-12 (annual)
    rating        NUMERIC(3,1),           -- 1.0 .. 5.0
    reviewer_id   UUID REFERENCES users(id),
    notes         TEXT,
    status        doc_status DEFAULT 'draft',
    completed_at  TIMESTAMPTZ
);

-- ============================================================
-- SECTION 12: PROJECT MANAGEMENT (PM)
-- ============================================================

CREATE TABLE projects (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id        UUID NOT NULL REFERENCES organizations(id),
    code          VARCHAR(30) UNIQUE NOT NULL,
    name          VARCHAR(300) NOT NULL,
    project_type  VARCHAR(20) DEFAULT 'internal', -- internal | customer | capex | opex
    customer_id   UUID REFERENCES customers(id),
    billing_model billing_model DEFAULT 'time_material',
    budget        NUMERIC(18,2) DEFAULT 0,
    actual_cost   NUMERIC(18,2) DEFAULT 0,
    start_date    DATE,
    end_date      DATE,
    status        doc_status DEFAULT 'draft',
    manager_id    UUID REFERENCES users(id),
    created_at    TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE project_phases (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id  UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    name        VARCHAR(200) NOT NULL,
    start_date  DATE,
    end_date    DATE,
    status      doc_status DEFAULT 'draft',
    seq         SMALLINT DEFAULT 0
);

CREATE TABLE project_tasks (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phase_id     UUID NOT NULL REFERENCES project_phases(id) ON DELETE CASCADE,
    name         VARCHAR(300) NOT NULL,
    assignee_id  UUID REFERENCES employees(id),
    est_hours    NUMERIC(8,2) DEFAULT 0,
    actual_hours NUMERIC(8,2) DEFAULT 0,
    due_date     DATE,
    status       VARCHAR(20) DEFAULT 'todo', -- todo | in_progress | done | blocked
    priority     SMALLINT DEFAULT 3          -- 1=critical .. 5=low
);

CREATE TABLE timesheets (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES employees(id),
    project_id  UUID NOT NULL REFERENCES projects(id),
    task_id     UUID REFERENCES project_tasks(id),
    work_date   DATE NOT NULL,
    hours       NUMERIC(5,2) NOT NULL,
    billable    BOOLEAN DEFAULT TRUE,
    description TEXT,
    status      doc_status DEFAULT 'draft',
    approved_by UUID REFERENCES users(id)
);

-- ============================================================
-- SECTION 13: APPROVAL WORKFLOWS
-- ============================================================

CREATE TABLE approval_workflows (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id       UUID NOT NULL REFERENCES organizations(id),
    name         VARCHAR(100) NOT NULL,
    module       VARCHAR(50) NOT NULL,
    doc_type     VARCHAR(50) NOT NULL,
    is_active    BOOLEAN DEFAULT TRUE
);

CREATE TABLE approval_conditions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_id UUID NOT NULL REFERENCES approval_workflows(id) ON DELETE CASCADE,
    field       VARCHAR(50) NOT NULL,  -- total_amount | department | ...
    operator    VARCHAR(10) NOT NULL,  -- > | < | = | >= | <=
    value       TEXT NOT NULL
);

CREATE TABLE approval_steps (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_id     UUID NOT NULL REFERENCES approval_workflows(id) ON DELETE CASCADE,
    step_order      SMALLINT NOT NULL,
    approver_type   VARCHAR(30) NOT NULL, -- role | specific_user | direct_manager | dept_head
    approver_ref    TEXT,                 -- role code or user_id
    timeout_hours   SMALLINT DEFAULT 24,
    timeout_action  VARCHAR(20) DEFAULT 'escalate', -- escalate | auto_approve | auto_reject
    is_parallel     BOOLEAN DEFAULT FALSE
);

CREATE TABLE approval_requests (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_id UUID NOT NULL REFERENCES approval_workflows(id),
    doc_type    VARCHAR(50) NOT NULL,
    doc_id      UUID NOT NULL,
    doc_amount  NUMERIC(18,2),
    status      doc_status DEFAULT 'pending',
    current_step SMALLINT DEFAULT 1,
    requested_by UUID NOT NULL REFERENCES users(id),
    requested_at TIMESTAMPTZ DEFAULT NOW(),
    completed_at TIMESTAMPTZ
);

CREATE TABLE approval_actions (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id     UUID NOT NULL REFERENCES approval_requests(id),
    step_order     SMALLINT NOT NULL,
    actor_id       UUID NOT NULL REFERENCES users(id),
    action         approval_action NOT NULL,
    comment        TEXT,
    acted_at       TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- SECTION 14: NOTIFICATIONS
-- ============================================================

CREATE TABLE notifications (
    id          BIGSERIAL PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users(id),
    type        VARCHAR(50),              -- approval | alert | reminder | info
    title       VARCHAR(300),
    body        TEXT,
    ref_module  VARCHAR(50),
    ref_id      UUID,
    is_read     BOOLEAN DEFAULT FALSE,
    created_at  TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- INDEXES (performance-critical)
-- ============================================================

-- Auth
CREATE INDEX idx_users_org ON users(org_id);
CREATE INDEX idx_audit_logs_entity ON audit_logs(entity, entity_id);
CREATE INDEX idx_audit_logs_user ON audit_logs(user_id);

-- Finance
CREATE INDEX idx_je_period ON journal_entries(period_id, status);
CREATE INDEX idx_je_source ON journal_entries(source_module, source_doc_id);
CREATE INDEX idx_jel_account ON journal_entry_lines(account_id);

-- Stock
CREATE INDEX idx_stock_bal_item ON stock_balances(item_id, warehouse_id);
CREATE INDEX idx_stock_moves_item ON stock_moves(item_id, move_date);
CREATE INDEX idx_stock_moves_source ON stock_moves(source_module, source_doc_id);

-- SCM
CREATE INDEX idx_po_vendor ON purchase_orders(vendor_id, status);
CREATE INDEX idx_grn_po ON goods_receipts(po_id);
CREATE INDEX idx_vinv_vendor ON vendor_invoices(vendor_id, status);
CREATE INDEX idx_vinv_due ON vendor_invoices(due_date) WHERE status NOT IN ('paid','cancelled');

-- Sales
CREATE INDEX idx_so_customer ON sales_orders(customer_id, status);
CREATE INDEX idx_sinv_customer ON sales_invoices(customer_id, status);
CREATE INDEX idx_sinv_due ON sales_invoices(due_date) WHERE status NOT IN ('paid','cancelled');
CREATE INDEX idx_leads_owner ON sales_leads(owner_id, stage);

-- HRM
CREATE INDEX idx_employees_dept ON employees(dept_id, status);
CREATE INDEX idx_attendance_emp ON attendance_records(employee_id, work_date);
CREATE INDEX idx_payslips_run ON payslips(payroll_run_id);

-- Projects
CREATE INDEX idx_timesheets_emp ON timesheets(employee_id, work_date);
CREATE INDEX idx_timesheets_proj ON timesheets(project_id);

-- Notifications
CREATE INDEX idx_notif_user ON notifications(user_id, is_read, created_at DESC);

-- ============================================================
-- TRIGGERS: auto updated_at, stock balance update
-- ============================================================

CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN NEW.updated_at = NOW(); RETURN NEW; END;
$$ LANGUAGE plpgsql;

-- Apply to tables that have updated_at
-- (extend as needed)
ALTER TABLE items ADD COLUMN updated_at TIMESTAMPTZ DEFAULT NOW();
CREATE TRIGGER trg_items_upd BEFORE UPDATE ON items
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

ALTER TABLE stock_balances ADD COLUMN updated_at TIMESTAMPTZ DEFAULT NOW();

-- Auto-update stock balance on stock_moves posted
CREATE OR REPLACE FUNCTION update_stock_balance()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.status = 'posted' AND OLD.status <> 'posted' THEN
        -- OUT move
        IF NEW.move_type IN ('out','transfer') THEN
            UPDATE stock_balances SET
                qty_on_hand = qty_on_hand - NEW.qty,
                updated_at  = NOW()
            WHERE warehouse_id = NEW.warehouse_id
              AND item_id      = NEW.item_id
              AND (lot_id = NEW.lot_id OR (lot_id IS NULL AND NEW.lot_id IS NULL));
        END IF;
        -- IN move
        IF NEW.move_type IN ('in','transfer') THEN
            INSERT INTO stock_balances(warehouse_id, location_id, item_id, lot_id, qty_on_hand, avg_cost)
            VALUES (NEW.warehouse_id, NEW.dst_location_id, NEW.item_id, NEW.lot_id, NEW.qty, COALESCE(NEW.unit_cost,0))
            ON CONFLICT (warehouse_id, location_id, item_id, lot_id) DO UPDATE
                SET qty_on_hand = stock_balances.qty_on_hand + NEW.qty,
                    updated_at  = NOW();
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_stock_move_post
AFTER UPDATE ON stock_moves
FOR EACH ROW EXECUTE FUNCTION update_stock_balance();

-- ============================================================
-- VIEWS (common read queries)
-- ============================================================

-- AR Aging
CREATE VIEW v_ar_aging AS
SELECT
    si.org_id,
    si.customer_id,
    c.name             AS customer_name,
    si.invoice_no,
    si.invoice_date,
    si.due_date,
    si.total_amount,
    si.paid_amount,
    si.total_amount - si.paid_amount AS outstanding,
    CURRENT_DATE - si.due_date       AS overdue_days
FROM sales_invoices si
JOIN customers c ON c.id = si.customer_id
WHERE si.status NOT IN ('paid','cancelled');

-- AP Aging
CREATE VIEW v_ap_aging AS
SELECT
    vi.org_id,
    vi.vendor_id,
    v.name             AS vendor_name,
    vi.invoice_no,
    vi.invoice_date,
    vi.due_date,
    vi.total_amount,
    vi.paid_amount,
    vi.total_amount - vi.paid_amount AS outstanding,
    CURRENT_DATE - vi.due_date       AS overdue_days
FROM vendor_invoices vi
JOIN vendors v ON v.id = vi.vendor_id
WHERE vi.status NOT IN ('paid','cancelled');

-- Stock summary
CREATE VIEW v_stock_summary AS
SELECT
    w.name      AS warehouse,
    i.sku,
    i.name      AS item_name,
    sb.qty_on_hand,
    sb.qty_reserved,
    sb.qty_available,
    sb.avg_cost,
    sb.qty_on_hand * sb.avg_cost AS stock_value
FROM stock_balances sb
JOIN warehouses w ON w.id = sb.warehouse_id
JOIN items i      ON i.id = sb.item_id;

-- ============================================================
-- SEED: base currencies & base org
-- ============================================================

INSERT INTO currencies(code, name, symbol, is_base) VALUES
    ('VND','Vietnamese Dong','₫', TRUE),
    ('USD','US Dollar','$', FALSE),
    ('EUR','Euro','€', FALSE);

INSERT INTO uoms(code, name) VALUES
    ('PCS','Cái/Chiếc'),
    ('KG','Kilogram'),
    ('M','Mét'),
    ('L','Lít'),
    ('BOX','Hộp'),
    ('SET','Bộ'),
    ('HR','Giờ'),
    ('DAY','Ngày');

-- ============================================================
-- END OF POSTGRESQL SCHEMA
-- ============================================================


-- %%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%
-- REDIS KEY DESIGN  (comments only – configure in app layer)
-- %%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%%
/*
=== SESSION & AUTH ===
session:{session_id}            HASH   { user_id, org_id, roles[], ip, exp }   TTL: 1800s
user:tokens:{user_id}           SET    active session_ids (for revocation)
user:failed_login:{user_id}     INCR   failed attempts                          TTL: 1800s
user:locked:{user_id}           STRING "1"                                      TTL: 1800s

=== PERMISSION CACHE ===
perm:{user_id}                  JSON   permission map {module.resource.action}  TTL: 300s
  → Invalidate on role change

=== STOCK AVAILABILITY (hot cache) ===
stock:{warehouse_id}:{item_id}  HASH   { qty_on_hand, qty_reserved, avg_cost }
  → Write-through on every stock_move POST
  → TTL: none (persistent cache, invalidate on mismatch)

stock:lock:{item_id}:{warehouse_id}  STRING  reservation lock                  TTL: 30s
  → Optimistic lock when reserving stock for SO/MO

=== DOCUMENT SEQUENCES ===
seq:{org_id}:{doc_type}         INCR   atomic counter → format as SO-2026-00001
  → HINCRBY for thread-safe increment

=== APPROVAL QUEUE ===
approval:pending:{user_id}      SORTED SET  { doc_type:doc_id → timestamp }
  → ZADD when approval request created
  → ZREM when actioned

=== RATE LIMITING ===
rl:api:{user_id}                INCR   request count                            TTL: 60s
rl:export:{user_id}             INCR   export count                             TTL: 3600s

=== NOTIFICATIONS (real-time) ===
notif:unread:{user_id}          INCR   unread count (badge)
notif:stream:{user_id}          STREAM push notification events (Redis Streams)

=== REPORT / DASHBOARD CACHE ===
rpt:dashboard:{role}:{org_id}   JSON   pre-aggregated KPI snapshot              TTL: 900s
rpt:ar_aging:{org_id}           JSON   AR aging snapshot                        TTL: 600s
rpt:stock_summary:{org_id}      JSON   stock summary snapshot                   TTL: 600s
  → Regenerated by background job every 10 min

=== EXCHANGE RATE CACHE ===
fx:{from}:{to}:{date}           STRING  rate value                               TTL: 86400s

=== LOCKS (distributed) ===
lock:payroll:{org_id}:{period}  STRING  "running"                               TTL: 600s
lock:mrp:{org_id}               STRING  "running"                               TTL: 1800s

=== BUDGET ALERT STATE ===
budget:alert:{org_id}:{cost_center}:{account}:{period}  STRING  pct_used        TTL: 3600s
  → Set when > 90% utilized; consumed by notification worker
*/

-- END OF FILE
