-- ============================================================
-- ERP INIT SCRIPT - Creates schemas & foundation tables
-- ============================================================

-- Extensions
CREATE EXTENSION IF NOT EXISTS "pgcrypto";
CREATE EXTENSION IF NOT EXISTS "pg_trgm";
CREATE EXTENSION IF NOT EXISTS "ltree";

-- Schemas
CREATE SCHEMA IF NOT EXISTS shared;
CREATE SCHEMA IF NOT EXISTS auth;
CREATE SCHEMA IF NOT EXISTS fin;
CREATE SCHEMA IF NOT EXISTS scm;
CREATE SCHEMA IF NOT EXISTS wms;
CREATE SCHEMA IF NOT EXISTS crm;
CREATE SCHEMA IF NOT EXISTS mfg;
CREATE SCHEMA IF NOT EXISTS hrm;
CREATE SCHEMA IF NOT EXISTS pm;
CREATE SCHEMA IF NOT EXISTS notif;

-- ─────────────────────────────────────────
-- ENUM TYPES (public schema)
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
-- SHARED SCHEMA: organizations, currencies, etc.
-- ============================================================

CREATE TABLE shared.organizations (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code          VARCHAR(20) UNIQUE NOT NULL,
    name          VARCHAR(200) NOT NULL,
    parent_id     UUID REFERENCES shared.organizations(id),
    org_type      VARCHAR(30) NOT NULL,
    path          LTREE,
    address       TEXT,
    tax_code      VARCHAR(20),
    is_active     BOOLEAN DEFAULT TRUE,
    created_at    TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE shared.currencies (
    code           CHAR(3) PRIMARY KEY,
    name           VARCHAR(50) NOT NULL,
    symbol         VARCHAR(5),
    is_base        BOOLEAN DEFAULT FALSE,
    decimal_places SMALLINT DEFAULT 2
);

CREATE TABLE shared.exchange_rates (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    from_currency CHAR(3) NOT NULL REFERENCES shared.currencies(code),
    to_currency   CHAR(3) NOT NULL REFERENCES shared.currencies(code),
    rate          NUMERIC(18,6) NOT NULL,
    rate_date     DATE NOT NULL,
    source        VARCHAR(50),
    UNIQUE(from_currency, to_currency, rate_date)
);

CREATE TABLE shared.fiscal_years (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES shared.organizations(id),
    year_name   VARCHAR(20) NOT NULL,
    start_date  DATE NOT NULL,
    end_date    DATE NOT NULL,
    status      VARCHAR(20) DEFAULT 'active',
    UNIQUE(org_id, year_name)
);

CREATE TABLE shared.fiscal_periods (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fiscal_year_id UUID NOT NULL REFERENCES shared.fiscal_years(id),
    period_no      SMALLINT NOT NULL,
    start_date     DATE NOT NULL,
    end_date       DATE NOT NULL,
    status         VARCHAR(20) DEFAULT 'open',
    UNIQUE(fiscal_year_id, period_no)
);

CREATE TABLE shared.number_sequences (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES shared.organizations(id),
    doc_type    VARCHAR(50) NOT NULL,
    prefix      VARCHAR(20),
    last_number BIGINT DEFAULT 0,
    pad_length  SMALLINT DEFAULT 5,
    UNIQUE(org_id, doc_type)
);

CREATE TABLE shared.uoms (
    id   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(20) UNIQUE NOT NULL,
    name VARCHAR(50) NOT NULL
);

CREATE TABLE shared.item_categories (
    id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code      VARCHAR(30) UNIQUE NOT NULL,
    name      VARCHAR(100) NOT NULL,
    parent_id UUID REFERENCES shared.item_categories(id)
);

CREATE TABLE shared.items (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    sku             VARCHAR(50) UNIQUE NOT NULL,
    barcode         VARCHAR(50),
    name            VARCHAR(300) NOT NULL,
    category_id     UUID REFERENCES shared.item_categories(id),
    uom_id          UUID NOT NULL REFERENCES shared.uoms(id),
    item_type       VARCHAR(30) DEFAULT 'product',
    cost_method     price_method DEFAULT 'avco',
    lot_tracking    BOOLEAN DEFAULT FALSE,
    serial_tracking BOOLEAN DEFAULT FALSE,
    min_stock       NUMERIC(18,3) DEFAULT 0,
    reorder_point   NUMERIC(18,3) DEFAULT 0,
    reorder_qty     NUMERIC(18,3) DEFAULT 0,
    sale_price      NUMERIC(18,2) DEFAULT 0,
    cost_price      NUMERIC(18,2) DEFAULT 0,
    is_active       BOOLEAN DEFAULT TRUE,
    updated_at      TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- AUTH SCHEMA
-- ============================================================

CREATE TABLE auth.users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    username        VARCHAR(100) UNIQUE NOT NULL,
    email           VARCHAR(200) UNIQUE NOT NULL,
    password_hash   TEXT NOT NULL,
    full_name       VARCHAR(200),
    is_active       BOOLEAN DEFAULT TRUE,
    mfa_enabled     BOOLEAN DEFAULT FALSE,
    mfa_secret      TEXT,
    last_login_at   TIMESTAMPTZ,
    failed_attempts SMALLINT DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE auth.roles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES shared.organizations(id),
    code        VARCHAR(50) NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    UNIQUE(org_id, code)
);

CREATE TABLE auth.permissions (
    id       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    module   VARCHAR(50) NOT NULL,
    resource VARCHAR(100) NOT NULL,
    action   VARCHAR(30) NOT NULL,
    scope    VARCHAR(30) DEFAULT 'own'
);

CREATE TABLE auth.role_permissions (
    role_id       UUID NOT NULL REFERENCES auth.roles(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES auth.permissions(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE auth.user_roles (
    user_id    UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    role_id    UUID NOT NULL REFERENCES auth.roles(id) ON DELETE CASCADE,
    granted_at TIMESTAMPTZ DEFAULT NOW(),
    granted_by UUID REFERENCES auth.users(id),
    expires_at TIMESTAMPTZ,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE auth.approval_delegations (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    delegator_id UUID NOT NULL REFERENCES auth.users(id),
    delegate_id  UUID NOT NULL REFERENCES auth.users(id),
    doc_types    TEXT[],
    from_date    DATE NOT NULL,
    to_date      DATE NOT NULL,
    reason       TEXT,
    is_active    BOOLEAN DEFAULT TRUE
);

-- Audit log (shared, partitioned by month)
CREATE TABLE shared.audit_logs (
    id             BIGSERIAL,
    ts             TIMESTAMPTZ DEFAULT NOW(),
    user_id        UUID,
    user_name      VARCHAR(200),
    ip_address     INET,
    org_id         UUID,
    module         VARCHAR(50),
    entity         VARCHAR(100),
    entity_id      UUID,
    action         VARCHAR(30),
    old_value      JSONB,
    new_value      JSONB,
    change_reason  TEXT,
    correlation_id UUID,
    PRIMARY KEY (id, ts)
) PARTITION BY RANGE (ts);

CREATE TABLE shared.audit_logs_2026_q1 PARTITION OF shared.audit_logs
    FOR VALUES FROM ('2026-01-01') TO ('2026-04-01');
CREATE TABLE shared.audit_logs_2026_q2 PARTITION OF shared.audit_logs
    FOR VALUES FROM ('2026-04-01') TO ('2026-07-01');
CREATE TABLE shared.audit_logs_2026_q3 PARTITION OF shared.audit_logs
    FOR VALUES FROM ('2026-07-01') TO ('2026-10-01');
CREATE TABLE shared.audit_logs_2026_q4 PARTITION OF shared.audit_logs
    FOR VALUES FROM ('2026-10-01') TO ('2027-01-01');

-- Notifications
CREATE TABLE notif.notifications (
    id          BIGSERIAL PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES auth.users(id),
    type        VARCHAR(50),
    title       VARCHAR(300),
    body        TEXT,
    ref_module  VARCHAR(50),
    ref_id      UUID,
    is_read     BOOLEAN DEFAULT FALSE,
    created_at  TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- INDEXES
-- ============================================================
CREATE INDEX idx_users_org      ON auth.users(org_id);
CREATE INDEX idx_audit_entity   ON shared.audit_logs(entity, entity_id);
CREATE INDEX idx_audit_user     ON shared.audit_logs(user_id);
CREATE INDEX idx_notif_user     ON notif.notifications(user_id, is_read, created_at DESC);

-- ============================================================
-- SEED DATA
-- ============================================================
INSERT INTO shared.currencies(code, name, symbol, is_base) VALUES
    ('VND','Vietnamese Dong','₫', TRUE),
    ('USD','US Dollar','$', FALSE),
    ('EUR','Euro','€', FALSE);

INSERT INTO shared.uoms(code, name) VALUES
    ('PCS','Cái/Chiếc'), ('KG','Kilogram'), ('M','Mét'), ('L','Lít'),
    ('BOX','Hộp'), ('SET','Bộ'), ('HR','Giờ'), ('DAY','Ngày');

-- Default org
INSERT INTO shared.organizations(id, code, name, org_type, path) VALUES
    ('a0000000-0000-0000-0000-000000000001', 'HQ', 'ERP Company HQ', 'company', 'hq');

-- ============================================================
-- FIN SCHEMA (Phase 2)
-- ============================================================

CREATE TABLE IF NOT EXISTS fin.chart_of_accounts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    code            VARCHAR(20) NOT NULL,
    name            VARCHAR(200) NOT NULL,
    account_type    account_type NOT NULL,
    parent_id       UUID REFERENCES fin.chart_of_accounts(id),
    is_control_acct BOOLEAN DEFAULT FALSE,
    allow_multi_curr BOOLEAN DEFAULT FALSE,
    is_active       BOOLEAN DEFAULT TRUE,
    UNIQUE(org_id, code)
);

CREATE TABLE IF NOT EXISTS fin.cost_centers (
    id       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id   UUID NOT NULL REFERENCES shared.organizations(id),
    code     VARCHAR(30) NOT NULL,
    name     VARCHAR(100) NOT NULL,
    UNIQUE(org_id, code)
);

CREATE TABLE IF NOT EXISTS fin.journal_entries (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    entry_no        VARCHAR(30) UNIQUE NOT NULL,
    entry_date      DATE NOT NULL,
    posting_date    DATE NOT NULL,
    period_id       UUID NOT NULL REFERENCES shared.fiscal_periods(id),
    status          VARCHAR(20) NOT NULL DEFAULT 'draft',
    description     TEXT,
    currency        CHAR(3) NOT NULL DEFAULT 'VND',
    exchange_rate   NUMERIC(18,6) DEFAULT 1,
    source_module   VARCHAR(50),
    source_doc_id   UUID,
    total_debit     NUMERIC(18,2) DEFAULT 0,
    total_credit    NUMERIC(18,2) DEFAULT 0,
    posted_by       UUID REFERENCES auth.users(id),
    posted_at       TIMESTAMPTZ,
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    created_by      UUID REFERENCES auth.users(id)
);

CREATE TABLE IF NOT EXISTS fin.journal_entry_lines (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    je_id          UUID NOT NULL REFERENCES fin.journal_entries(id) ON DELETE CASCADE,
    line_no        SMALLINT NOT NULL,
    account_id     UUID NOT NULL REFERENCES fin.chart_of_accounts(id),
    cost_center_id UUID REFERENCES fin.cost_centers(id),
    project_id     UUID,
    debit          NUMERIC(18,2) DEFAULT 0,
    credit         NUMERIC(18,2) DEFAULT 0,
    description    TEXT,
    currency       CHAR(3),
    fx_amount      NUMERIC(18,2)
);

CREATE TABLE IF NOT EXISTS fin.budgets (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id         UUID NOT NULL REFERENCES shared.organizations(id),
    fiscal_year_id UUID NOT NULL REFERENCES shared.fiscal_years(id),
    cost_center_id UUID REFERENCES fin.cost_centers(id),
    account_id     UUID NOT NULL REFERENCES fin.chart_of_accounts(id),
    m1  NUMERIC(18,2) DEFAULT 0, m2  NUMERIC(18,2) DEFAULT 0,
    m3  NUMERIC(18,2) DEFAULT 0, m4  NUMERIC(18,2) DEFAULT 0,
    m5  NUMERIC(18,2) DEFAULT 0, m6  NUMERIC(18,2) DEFAULT 0,
    m7  NUMERIC(18,2) DEFAULT 0, m8  NUMERIC(18,2) DEFAULT 0,
    m9  NUMERIC(18,2) DEFAULT 0, m10 NUMERIC(18,2) DEFAULT 0,
    m11 NUMERIC(18,2) DEFAULT 0, m12 NUMERIC(18,2) DEFAULT 0,
    annual_total   NUMERIC(18,2) DEFAULT 0,
    status         VARCHAR(20) DEFAULT 'draft'
);

-- ============================================================
-- WMS SCHEMA (Phase 3)
-- ============================================================

CREATE TABLE wms.warehouses (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES shared.organizations(id),
    code        VARCHAR(20) NOT NULL,
    name        VARCHAR(200) NOT NULL,
    address     TEXT,
    is_active   BOOLEAN DEFAULT TRUE,
    created_at  TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(org_id, code)
);

CREATE TABLE wms.warehouse_locations (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    warehouse_id  UUID NOT NULL REFERENCES wms.warehouses(id),
    code          VARCHAR(30) NOT NULL,
    name          VARCHAR(100),
    zone          VARCHAR(30),
    aisle         VARCHAR(10),
    rack          VARCHAR(10),
    shelf         VARCHAR(10),
    is_active     BOOLEAN DEFAULT TRUE,
    UNIQUE(warehouse_id, code)
);

CREATE TABLE wms.stock_lots (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    item_id       UUID NOT NULL REFERENCES shared.items(id),
    lot_number    VARCHAR(50) NOT NULL,
    manufacture_date DATE,
    expiry_date   DATE,
    supplier_lot  VARCHAR(50),
    status        VARCHAR(20) DEFAULT 'available',
    created_at    TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(item_id, lot_number)
);

CREATE TABLE wms.stock_serials (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    item_id       UUID NOT NULL REFERENCES shared.items(id),
    serial_number VARCHAR(100) UNIQUE NOT NULL,
    lot_id        UUID REFERENCES wms.stock_lots(id),
    warehouse_id  UUID REFERENCES wms.warehouses(id),
    status        VARCHAR(20) DEFAULT 'available',
    created_at    TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE wms.stock_balances (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    warehouse_id  UUID NOT NULL REFERENCES wms.warehouses(id),
    item_id       UUID NOT NULL REFERENCES shared.items(id),
    lot_id        UUID REFERENCES wms.stock_lots(id),
    location_id   UUID REFERENCES wms.warehouse_locations(id),
    qty_on_hand   NUMERIC(18,3) DEFAULT 0,
    qty_reserved  NUMERIC(18,3) DEFAULT 0,
    qty_available NUMERIC(18,3) GENERATED ALWAYS AS (qty_on_hand - qty_reserved) STORED,
    avg_cost      NUMERIC(18,2) DEFAULT 0,
    updated_at    TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(warehouse_id, item_id, COALESCE(lot_id, '00000000-0000-0000-0000-000000000000'::uuid))
);

CREATE TABLE wms.stock_moves (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    move_no         VARCHAR(30) NOT NULL,
    move_type       move_type NOT NULL,
    status          VARCHAR(20) DEFAULT 'draft',
    warehouse_id    UUID NOT NULL REFERENCES wms.warehouses(id),
    item_id         UUID NOT NULL REFERENCES shared.items(id),
    lot_id          UUID REFERENCES wms.stock_lots(id),
    location_id     UUID REFERENCES wms.warehouse_locations(id),
    qty             NUMERIC(18,3) NOT NULL,
    unit_cost       NUMERIC(18,2) DEFAULT 0,
    total_cost      NUMERIC(18,2) DEFAULT 0,
    source_module   VARCHAR(50),
    source_doc_id   UUID,
    reference       TEXT,
    posted_at       TIMESTAMPTZ,
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(org_id, move_no)
);

-- Trigger: auto-update stock_balances when stock_move posted
CREATE OR REPLACE FUNCTION wms.update_stock_balance()
RETURNS TRIGGER AS $$
DECLARE
    v_qty NUMERIC(18,3);
    v_balance_id UUID;
BEGIN
    IF NEW.status = 'posted' AND (OLD.status IS NULL OR OLD.status <> 'posted') THEN
        -- Determine qty delta based on move_type
        IF NEW.move_type = 'in' THEN
            v_qty := NEW.qty;
        ELSIF NEW.move_type = 'out' THEN
            v_qty := -NEW.qty;
        ELSIF NEW.move_type = 'adjustment' THEN
            v_qty := NEW.qty; -- can be negative
        ELSE
            v_qty := 0;
        END IF;

        -- Upsert stock_balances
        SELECT id INTO v_balance_id
        FROM wms.stock_balances
        WHERE warehouse_id = NEW.warehouse_id
          AND item_id = NEW.item_id
          AND COALESCE(lot_id, '00000000-0000-0000-0000-000000000000'::uuid) =
              COALESCE(NEW.lot_id, '00000000-0000-0000-0000-000000000000'::uuid)
        FOR UPDATE;

        IF v_balance_id IS NOT NULL THEN
            UPDATE wms.stock_balances
            SET qty_on_hand = qty_on_hand + v_qty,
                avg_cost = CASE
                    WHEN NEW.move_type = 'in' AND qty_on_hand + v_qty > 0 THEN
                        (qty_on_hand * avg_cost + NEW.qty * NEW.unit_cost) / (qty_on_hand + v_qty)
                    ELSE avg_cost
                END,
                updated_at = NOW()
            WHERE id = v_balance_id;
        ELSE
            INSERT INTO wms.stock_balances (warehouse_id, item_id, lot_id, qty_on_hand, avg_cost)
            VALUES (NEW.warehouse_id, NEW.item_id, NEW.lot_id, v_qty, NEW.unit_cost);
        END IF;

        -- Update posted timestamp
        NEW.posted_at := NOW();
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_stock_move_posted
    BEFORE UPDATE ON wms.stock_moves
    FOR EACH ROW EXECUTE FUNCTION wms.update_stock_balance();

-- ============================================================
-- SCM SCHEMA (Phase 3)
-- ============================================================

CREATE TABLE scm.vendors (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    code            VARCHAR(20) NOT NULL,
    name            VARCHAR(200) NOT NULL,
    tax_code        VARCHAR(20),
    address         TEXT,
    contact_name    VARCHAR(100),
    contact_phone   VARCHAR(20),
    contact_email   VARCHAR(200),
    payment_terms   SMALLINT DEFAULT 30,
    credit_limit    NUMERIC(18,2) DEFAULT 0,
    score           NUMERIC(5,2) DEFAULT 0,
    eval_count      SMALLINT DEFAULT 0,
    is_blacklisted  BOOLEAN DEFAULT FALSE,
    is_active       BOOLEAN DEFAULT TRUE,
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(org_id, code)
);

CREATE TABLE scm.purchase_requisitions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    pr_no           VARCHAR(30) UNIQUE NOT NULL,
    status          VARCHAR(20) DEFAULT 'draft',
    requested_by    UUID REFERENCES auth.users(id),
    approved_by     UUID REFERENCES auth.users(id),
    vendor_id       UUID REFERENCES scm.vendors(id),
    description     TEXT,
    total_amount    NUMERIC(18,2) DEFAULT 0,
    approved_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE scm.pr_lines (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pr_id           UUID NOT NULL REFERENCES scm.purchase_requisitions(id) ON DELETE CASCADE,
    line_no         SMALLINT NOT NULL,
    item_id         UUID NOT NULL REFERENCES shared.items(id),
    qty             NUMERIC(18,3) NOT NULL,
    est_unit_price  NUMERIC(18,2) DEFAULT 0,
    total_price     NUMERIC(18,2) DEFAULT 0,
    description     TEXT
);

CREATE TABLE scm.purchase_orders (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    po_no           VARCHAR(30) UNIQUE NOT NULL,
    pr_id           UUID REFERENCES scm.purchase_requisitions(id),
    vendor_id       UUID NOT NULL REFERENCES scm.vendors(id),
    status          VARCHAR(20) DEFAULT 'draft',
    order_date      DATE DEFAULT CURRENT_DATE,
    expected_date   DATE,
    subtotal        NUMERIC(18,2) DEFAULT 0,
    tax_amount      NUMERIC(18,2) DEFAULT 0,
    total_amount    NUMERIC(18,2) DEFAULT 0,
    currency        CHAR(3) DEFAULT 'VND',
    approved_by     UUID REFERENCES auth.users(id),
    approved_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE scm.po_lines (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    po_id           UUID NOT NULL REFERENCES scm.purchase_orders(id) ON DELETE CASCADE,
    line_no         SMALLINT NOT NULL,
    item_id         UUID NOT NULL REFERENCES shared.items(id),
    qty             NUMERIC(18,3) NOT NULL,
    unit_price      NUMERIC(18,2) NOT NULL,
    tax_rate        NUMERIC(5,2) DEFAULT 10,
    total_price     NUMERIC(18,2) DEFAULT 0,
    qty_received    NUMERIC(18,3) DEFAULT 0,
    description     TEXT
);

CREATE TABLE scm.goods_receipts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    grn_no          VARCHAR(30) UNIQUE NOT NULL,
    po_id           UUID NOT NULL REFERENCES scm.purchase_orders(id),
    status          VARCHAR(20) DEFAULT 'draft',
    received_by     UUID REFERENCES auth.users(id),
    received_date   DATE DEFAULT CURRENT_DATE,
    notes           TEXT,
    posted_at       TIMESTAMPTZ,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE scm.grn_lines (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    grn_id          UUID NOT NULL REFERENCES scm.goods_receipts(id) ON DELETE CASCADE,
    po_line_id      UUID NOT NULL REFERENCES scm.po_lines(id),
    item_id         UUID NOT NULL REFERENCES shared.items(id),
    qty_received    NUMERIC(18,3) NOT NULL,
    qty_accepted    NUMERIC(18,3),
    qty_rejected    NUMERIC(18,3) DEFAULT 0,
    lot_number      VARCHAR(50),
    warehouse_id    UUID NOT NULL REFERENCES wms.warehouses(id),
    notes           TEXT
);

CREATE TABLE scm.vendor_invoices (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    vendor_id       UUID NOT NULL REFERENCES scm.vendors(id),
    po_id           UUID REFERENCES scm.purchase_orders(id),
    grn_id          UUID REFERENCES scm.goods_receipts(id),
    invoice_number  VARCHAR(50) NOT NULL,
    invoice_date    DATE DEFAULT CURRENT_DATE,
    due_date        DATE,
    total_amount    NUMERIC(18,2) NOT NULL,
    tax_amount      NUMERIC(18,2) DEFAULT 0,
    status          VARCHAR(20) DEFAULT 'pending',
    matching_ok     BOOLEAN DEFAULT FALSE,
    je_id           UUID,
    notes           TEXT,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- PHASE 3 INDEXES
-- ============================================================
CREATE INDEX idx_stock_balance_wh_item ON wms.stock_balances(warehouse_id, item_id);
CREATE INDEX idx_stock_moves_wh_item ON wms.stock_moves(warehouse_id, item_id);
CREATE INDEX idx_stock_moves_status ON wms.stock_moves(status);
CREATE INDEX idx_stock_moves_source ON wms.stock_moves(source_module, source_doc_id);
CREATE INDEX idx_po_vendor ON scm.purchase_orders(vendor_id);
CREATE INDEX idx_po_status ON scm.purchase_orders(status);
CREATE INDEX idx_grn_po ON scm.goods_receipts(po_id);
CREATE INDEX idx_vendor_invoice_po ON scm.vendor_invoices(po_id);
CREATE INDEX idx_vendor_invoice_vendor ON scm.vendor_invoices(vendor_id);
CREATE INDEX idx_pr_status ON scm.purchase_requisitions(status);

-- ============================================================
-- PHASE 3 SEED DATA
-- ============================================================

-- Sample warehouses
INSERT INTO wms.warehouses(id, org_id, code, name, address) VALUES
    ('b0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', 'WH-HQ', 'HQ Warehouse', 'Tầng 1, Toà nhà HQ'),
    ('b0000000-0000-0000-0000-000000000002', 'a0000000-0000-0000-0000-000000000001', 'WH-BR1', 'Branch Warehouse', 'Chi nhánh 1');

-- Sample item categories
INSERT INTO shared.item_categories(id, code, name) VALUES
    ('c0000000-0000-0000-0000-000000000001', 'NVL', 'Nguyên vật liệu'),
    ('c0000000-0000-0000-0000-000000000002', 'TP', 'Thành phẩm')
ON CONFLICT (code) DO NOTHING;

-- Sample items
INSERT INTO shared.items(id, org_id, sku, name, category_id, uom_id, item_type, reorder_point, reorder_qty, cost_price, sale_price) VALUES
    ('d0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', 'NVL-001', 'Thép tấm 2mm',
     'c0000000-0000-0000-0000-000000000001', (SELECT id FROM shared.uoms WHERE code='KG'), 'product', 100, 500, 25000, 0),
    ('d0000000-0000-0000-0000-000000000002', 'a0000000-0000-0000-0000-000000000001', 'NVL-002', 'Bu lông M10',
     'c0000000-0000-0000-0000-000000000001', (SELECT id FROM shared.uoms WHERE code='PCS'), 'product', 200, 1000, 1500, 0),
    ('d0000000-0000-0000-0000-000000000003', 'a0000000-0000-0000-0000-000000000001', 'NVL-003', 'Sơn công nghiệp xanh',
     'c0000000-0000-0000-0000-000000000001', (SELECT id FROM shared.uoms WHERE code='L'), 'product', 50, 200, 85000, 0),
    ('d0000000-0000-0000-0000-000000000004', 'a0000000-0000-0000-0000-000000000001', 'TP-001', 'Khung thép hoàn thiện',
     'c0000000-0000-0000-0000-000000000002', (SELECT id FROM shared.uoms WHERE code='PCS'), 'product', 10, 50, 450000, 650000),
    ('d0000000-0000-0000-0000-000000000005', 'a0000000-0000-0000-0000-000000000001', 'TP-002', 'Bộ ốc vít tổng hợp',
     'c0000000-0000-0000-0000-000000000002', (SELECT id FROM shared.uoms WHERE code='SET'), 'product', 20, 100, 35000, 55000);

-- Seed fiscal year + periods for FIN
INSERT INTO shared.fiscal_years(id, org_id, year_name, start_date, end_date, status) VALUES
    ('f0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', 'FY2026', '2026-01-01', '2026-12-31', 'active')
ON CONFLICT (org_id, year_name) DO NOTHING;

INSERT INTO shared.fiscal_periods(fiscal_year_id, period_no, start_date, end_date) VALUES
    ('f0000000-0000-0000-0000-000000000001', 1, '2026-01-01', '2026-01-31'),
    ('f0000000-0000-0000-0000-000000000001', 2, '2026-02-01', '2026-02-28'),
    ('f0000000-0000-0000-0000-000000000001', 3, '2026-03-01', '2026-03-31'),
    ('f0000000-0000-0000-0000-000000000001', 4, '2026-04-01', '2026-04-30'),
    ('f0000000-0000-0000-0000-000000000001', 5, '2026-05-01', '2026-05-31'),
    ('f0000000-0000-0000-0000-000000000001', 6, '2026-06-01', '2026-06-30'),
    ('f0000000-0000-0000-0000-000000000001', 7, '2026-07-01', '2026-07-31'),
    ('f0000000-0000-0000-0000-000000000001', 8, '2026-08-01', '2026-08-31'),
    ('f0000000-0000-0000-0000-000000000001', 9, '2026-09-01', '2026-09-30'),
    ('f0000000-0000-0000-0000-000000000001', 10, '2026-10-01', '2026-10-31'),
    ('f0000000-0000-0000-0000-000000000001', 11, '2026-11-01', '2026-11-30'),
    ('f0000000-0000-0000-0000-000000000001', 12, '2026-12-01', '2026-12-31')
ON CONFLICT (fiscal_year_id, period_no) DO NOTHING;

-- ============================================================
-- CRM SCHEMA (Phase 4) - Order-to-Cash
-- ============================================================

CREATE TABLE crm.customers (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    code            VARCHAR(20) NOT NULL,
    name            VARCHAR(300) NOT NULL,
    tax_code        VARCHAR(20),
    address         TEXT,
    contact_name    VARCHAR(200),
    contact_phone   VARCHAR(30),
    contact_email   VARCHAR(200),
    payment_terms   SMALLINT DEFAULT 0,
    currency        CHAR(3) DEFAULT 'VND',
    credit_limit    NUMERIC(18,2) DEFAULT 0,
    outstanding_bal NUMERIC(18,2) DEFAULT 0,
    overdue_amount  NUMERIC(18,2) DEFAULT 0,
    sales_rep_id    UUID REFERENCES auth.users(id),
    is_active       BOOLEAN DEFAULT TRUE,
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(org_id, code)
);

CREATE TABLE crm.sales_leads (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    title           VARCHAR(300),
    customer_id     UUID REFERENCES crm.customers(id),
    contact_name    VARCHAR(200),
    contact_email   VARCHAR(200),
    source          VARCHAR(50),
    score           NUMERIC(5,2) DEFAULT 0,
    stage           VARCHAR(30) DEFAULT 'new',
    est_value       NUMERIC(18,2),
    expected_close  DATE,
    owner_id        UUID REFERENCES auth.users(id),
    lost_reason     TEXT,
    notes           TEXT,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE crm.pricelists (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES shared.organizations(id),
    code        VARCHAR(30) NOT NULL,
    name        VARCHAR(100) NOT NULL,
    currency    CHAR(3) DEFAULT 'VND',
    valid_from  DATE,
    valid_to    DATE,
    is_active   BOOLEAN DEFAULT TRUE,
    UNIQUE(org_id, code)
);

CREATE TABLE crm.pricelist_items (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pricelist_id UUID NOT NULL REFERENCES crm.pricelists(id) ON DELETE CASCADE,
    item_id      UUID NOT NULL REFERENCES shared.items(id),
    min_qty      NUMERIC(18,3) DEFAULT 1,
    price        NUMERIC(18,6) NOT NULL,
    UNIQUE(pricelist_id, item_id, min_qty)
);

CREATE TABLE crm.sales_orders (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    so_no           VARCHAR(30) UNIQUE NOT NULL,
    customer_id     UUID NOT NULL REFERENCES crm.customers(id),
    lead_id         UUID REFERENCES crm.sales_leads(id),
    order_date      DATE DEFAULT CURRENT_DATE,
    delivery_date   DATE,
    pricelist_id    UUID REFERENCES crm.pricelists(id),
    currency        CHAR(3) DEFAULT 'VND',
    exchange_rate   NUMERIC(18,6) DEFAULT 1,
    subtotal        NUMERIC(18,2) DEFAULT 0,
    discount_amount NUMERIC(18,2) DEFAULT 0,
    tax_amount      NUMERIC(18,2) DEFAULT 0,
    total_amount    NUMERIC(18,2) DEFAULT 0,
    status          VARCHAR(20) DEFAULT 'draft',
    warehouse_id    UUID REFERENCES wms.warehouses(id),
    sales_rep_id    UUID REFERENCES auth.users(id),
    notes           TEXT,
    approved_by     UUID REFERENCES auth.users(id),
    approved_at     TIMESTAMPTZ,
    created_by      UUID REFERENCES auth.users(id),
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE crm.so_lines (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    so_id           UUID NOT NULL REFERENCES crm.sales_orders(id) ON DELETE CASCADE,
    line_no         SMALLINT NOT NULL,
    item_id         UUID NOT NULL REFERENCES shared.items(id),
    qty_ordered     NUMERIC(18,3) NOT NULL,
    qty_delivered   NUMERIC(18,3) DEFAULT 0,
    qty_invoiced    NUMERIC(18,3) DEFAULT 0,
    uom_id          UUID NOT NULL REFERENCES shared.uoms(id),
    unit_price      NUMERIC(18,6) NOT NULL,
    discount_pct    NUMERIC(5,2) DEFAULT 0,
    tax_pct         NUMERIC(5,2) DEFAULT 10,
    line_total      NUMERIC(18,2) NOT NULL
);

CREATE TABLE crm.delivery_orders (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    do_no           VARCHAR(30) UNIQUE NOT NULL,
    so_id           UUID NOT NULL REFERENCES crm.sales_orders(id),
    customer_id     UUID NOT NULL REFERENCES crm.customers(id),
    scheduled_date  DATE,
    shipped_date    DATE,
    delivered_date  DATE,
    status          VARCHAR(20) DEFAULT 'draft',
    carrier         VARCHAR(100),
    tracking_no     VARCHAR(100),
    notes           TEXT,
    created_by      UUID REFERENCES auth.users(id),
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE crm.sales_invoices (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    invoice_no      VARCHAR(30) UNIQUE NOT NULL,
    customer_id     UUID NOT NULL REFERENCES crm.customers(id),
    so_id           UUID REFERENCES crm.sales_orders(id),
    do_id           UUID REFERENCES crm.delivery_orders(id),
    invoice_date    DATE DEFAULT CURRENT_DATE,
    due_date        DATE,
    currency        CHAR(3) DEFAULT 'VND',
    subtotal        NUMERIC(18,2) DEFAULT 0,
    tax_amount      NUMERIC(18,2) DEFAULT 0,
    total_amount    NUMERIC(18,2) NOT NULL,
    paid_amount     NUMERIC(18,2) DEFAULT 0,
    status          VARCHAR(20) DEFAULT 'draft',
    je_id           UUID,
    created_by      UUID REFERENCES auth.users(id),
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE crm.commissions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sales_rep_id    UUID NOT NULL REFERENCES auth.users(id),
    invoice_id      UUID NOT NULL REFERENCES crm.sales_invoices(id),
    base_amount     NUMERIC(18,2),
    rate            NUMERIC(5,4),
    commission_amt  NUMERIC(18,2),
    period_month    CHAR(7) NOT NULL,
    status          VARCHAR(20) DEFAULT 'pending',
    UNIQUE(sales_rep_id, invoice_id)
);

-- ============================================================
-- PHASE 4 INDEXES
-- ============================================================
CREATE INDEX idx_crm_customer_org ON crm.customers(org_id);
CREATE INDEX idx_crm_leads_owner ON crm.sales_leads(owner_id, stage);
CREATE INDEX idx_crm_so_customer ON crm.sales_orders(customer_id, status);
CREATE INDEX idx_crm_so_status ON crm.sales_orders(status);
CREATE INDEX idx_crm_do_so ON crm.delivery_orders(so_id);
CREATE INDEX idx_crm_sinv_customer ON crm.sales_invoices(customer_id, status);
CREATE INDEX idx_crm_sinv_due ON crm.sales_invoices(due_date) WHERE status NOT IN ('paid','cancelled');
CREATE INDEX idx_crm_commission_rep ON crm.commissions(sales_rep_id, period_month);

-- ============================================================
-- HRM SCHEMA (Phase 5) - Hire-to-Retire
-- ============================================================

CREATE TABLE hrm.job_positions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id      UUID NOT NULL REFERENCES shared.organizations(id),
    code        VARCHAR(30) NOT NULL,
    title       VARCHAR(200) NOT NULL,
    dept_id     UUID REFERENCES shared.organizations(id),
    salary_min  NUMERIC(18,2),
    salary_max  NUMERIC(18,2),
    is_active   BOOLEAN DEFAULT TRUE,
    UNIQUE(org_id, code)
);

CREATE TABLE hrm.employees (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    emp_code        VARCHAR(20) NOT NULL,
    user_id         UUID UNIQUE REFERENCES auth.users(id),
    full_name       VARCHAR(200) NOT NULL,
    national_id     VARCHAR(20),
    dob             DATE,
    gender          CHAR(1),
    phone           VARCHAR(20),
    email           VARCHAR(200),
    dept_id         UUID REFERENCES shared.organizations(id),
    position_id     UUID REFERENCES hrm.job_positions(id),
    manager_id      UUID REFERENCES hrm.employees(id),
    contract_type   contract_type NOT NULL DEFAULT 'fulltime',
    start_date      DATE NOT NULL DEFAULT CURRENT_DATE,
    end_date        DATE,
    base_salary     NUMERIC(18,2) NOT NULL DEFAULT 0,
    bank_account    VARCHAR(30),
    bank_name       VARCHAR(100),
    status          emp_status DEFAULT 'active',
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(org_id, emp_code)
);

CREATE TABLE hrm.employee_allowances (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES hrm.employees(id) ON DELETE CASCADE,
    type        VARCHAR(50) NOT NULL,
    amount      NUMERIC(18,2) NOT NULL,
    taxable     BOOLEAN DEFAULT FALSE,
    valid_from  DATE NOT NULL DEFAULT CURRENT_DATE,
    valid_to    DATE
);

CREATE TABLE hrm.leave_requests (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id  UUID NOT NULL REFERENCES hrm.employees(id),
    leave_type   leave_type NOT NULL,
    from_date    DATE NOT NULL,
    to_date      DATE NOT NULL,
    days         NUMERIC(4,1),
    reason       TEXT,
    status       VARCHAR(20) DEFAULT 'draft',
    approved_by  UUID REFERENCES auth.users(id),
    approved_at  TIMESTAMPTZ,
    created_at   TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE hrm.attendance_records (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id   UUID NOT NULL REFERENCES hrm.employees(id),
    work_date     DATE NOT NULL,
    check_in      TIMESTAMPTZ,
    check_out     TIMESTAMPTZ,
    regular_hrs   NUMERIC(5,2) DEFAULT 0,
    overtime_hrs  NUMERIC(5,2) DEFAULT 0,
    source        VARCHAR(20) DEFAULT 'biometric',
    approved      BOOLEAN DEFAULT FALSE,
    UNIQUE(employee_id, work_date)
);

CREATE TABLE hrm.payroll_runs (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id        UUID NOT NULL REFERENCES shared.organizations(id),
    period_month  CHAR(7) NOT NULL,
    run_date      DATE DEFAULT CURRENT_DATE,
    status        VARCHAR(20) DEFAULT 'draft',
    total_gross   NUMERIC(18,2) DEFAULT 0,
    total_net     NUMERIC(18,2) DEFAULT 0,
    je_id         UUID,
    approved_by   UUID REFERENCES auth.users(id),
    approved_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(org_id, period_month)
);

CREATE TABLE hrm.payslips (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payroll_run_id   UUID NOT NULL REFERENCES hrm.payroll_runs(id) ON DELETE CASCADE,
    employee_id      UUID NOT NULL REFERENCES hrm.employees(id),
    base_salary      NUMERIC(18,2),
    allowances       NUMERIC(18,2) DEFAULT 0,
    overtime_pay     NUMERIC(18,2) DEFAULT 0,
    commissions      NUMERIC(18,2) DEFAULT 0,
    bonuses          NUMERIC(18,2) DEFAULT 0,
    gross_salary     NUMERIC(18,2) NOT NULL,
    bhxh_emp         NUMERIC(18,2) DEFAULT 0,
    bhyt_emp         NUMERIC(18,2) DEFAULT 0,
    bhtn_emp         NUMERIC(18,2) DEFAULT 0,
    pit              NUMERIC(18,2) DEFAULT 0,
    total_deductions NUMERIC(18,2) DEFAULT 0,
    net_salary       NUMERIC(18,2) NOT NULL,
    UNIQUE(payroll_run_id, employee_id)
);

CREATE TABLE hrm.kpi_reviews (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id   UUID NOT NULL REFERENCES hrm.employees(id),
    review_period CHAR(7) NOT NULL,
    rating        NUMERIC(3,1),
    reviewer_id   UUID REFERENCES auth.users(id),
    notes         TEXT,
    status        VARCHAR(20) DEFAULT 'draft',
    completed_at  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- PHASE 5 INDEXES
-- ============================================================
CREATE INDEX idx_hrm_emp_org ON hrm.employees(org_id, status);
CREATE INDEX idx_hrm_emp_dept ON hrm.employees(dept_id, status);
CREATE INDEX idx_hrm_leave_emp ON hrm.leave_requests(employee_id, status);
CREATE INDEX idx_hrm_attendance_emp ON hrm.attendance_records(employee_id, work_date);
CREATE INDEX idx_hrm_payslip_run ON hrm.payslips(payroll_run_id);
CREATE INDEX idx_hrm_kpi_emp ON hrm.kpi_reviews(employee_id);

-- ============================================================
-- MFG SCHEMA (Phase 6) - Manufacturing
-- ============================================================

CREATE TABLE mfg.bill_of_materials (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id           UUID NOT NULL REFERENCES shared.organizations(id),
    finished_item_id UUID NOT NULL REFERENCES shared.items(id),
    version          VARCHAR(20) DEFAULT '1.0',
    base_qty         NUMERIC(18,3) DEFAULT 1,
    uom_id           UUID NOT NULL REFERENCES shared.uoms(id),
    is_active        BOOLEAN DEFAULT TRUE,
    created_at       TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(org_id, finished_item_id, version)
);

CREATE TABLE mfg.bom_components (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    bom_id       UUID NOT NULL REFERENCES mfg.bill_of_materials(id) ON DELETE CASCADE,
    item_id      UUID NOT NULL REFERENCES shared.items(id),
    qty          NUMERIC(18,6) NOT NULL,
    uom_id       UUID NOT NULL REFERENCES shared.uoms(id),
    scrap_factor NUMERIC(5,4) DEFAULT 0
);

CREATE TABLE mfg.work_centers (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    code            VARCHAR(30) NOT NULL,
    name            VARCHAR(100) NOT NULL,
    capacity_hrs    NUMERIC(6,2) DEFAULT 8,
    cost_per_hr     NUMERIC(18,4) DEFAULT 0,
    efficiency_pct  NUMERIC(5,2) DEFAULT 100,
    is_active       BOOLEAN DEFAULT TRUE,
    UNIQUE(org_id, code)
);

CREATE TABLE mfg.production_orders (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id           UUID NOT NULL REFERENCES shared.organizations(id),
    mo_no            VARCHAR(30) UNIQUE NOT NULL,
    bom_id           UUID NOT NULL REFERENCES mfg.bill_of_materials(id),
    finished_item_id UUID NOT NULL REFERENCES shared.items(id),
    planned_qty      NUMERIC(18,3) NOT NULL,
    actual_qty       NUMERIC(18,3) DEFAULT 0,
    planned_start    DATE,
    planned_end      DATE,
    actual_start     TIMESTAMPTZ,
    actual_end       TIMESTAMPTZ,
    warehouse_id     UUID REFERENCES wms.warehouses(id),
    work_center_id   UUID REFERENCES mfg.work_centers(id),
    status           VARCHAR(20) DEFAULT 'draft',
    so_id            UUID,
    material_cost    NUMERIC(18,2) DEFAULT 0,
    labor_cost       NUMERIC(18,2) DEFAULT 0,
    overhead_cost    NUMERIC(18,2) DEFAULT 0,
    total_cost       NUMERIC(18,2) DEFAULT 0,
    je_id            UUID,
    created_by       UUID REFERENCES auth.users(id),
    created_at       TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE mfg.mo_material_consumption (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    mo_id       UUID NOT NULL REFERENCES mfg.production_orders(id) ON DELETE CASCADE,
    item_id     UUID NOT NULL REFERENCES shared.items(id),
    lot_id      UUID REFERENCES wms.stock_lots(id),
    planned_qty NUMERIC(18,3),
    actual_qty  NUMERIC(18,3) DEFAULT 0,
    uom_id      UUID NOT NULL REFERENCES shared.uoms(id),
    unit_cost   NUMERIC(18,6) DEFAULT 0
);

CREATE TABLE mfg.qc_inspections (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    ref_type        VARCHAR(30) NOT NULL,
    ref_id          UUID NOT NULL,
    item_id         UUID NOT NULL REFERENCES shared.items(id),
    lot_id          UUID REFERENCES wms.stock_lots(id),
    inspect_date    DATE DEFAULT CURRENT_DATE,
    qty_inspected   NUMERIC(18,3),
    qty_passed      NUMERIC(18,3),
    qty_failed      NUMERIC(18,3),
    result          qc_result NOT NULL DEFAULT 'pass',
    notes           TEXT,
    inspector_id    UUID REFERENCES auth.users(id),
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- PHASE 6 INDEXES (MFG)
-- ============================================================
CREATE INDEX idx_mfg_bom_item ON mfg.bill_of_materials(finished_item_id);
CREATE INDEX idx_mfg_mo_status ON mfg.production_orders(status);
CREATE INDEX idx_mfg_mo_item ON mfg.production_orders(finished_item_id);
CREATE INDEX idx_mfg_qc_ref ON mfg.qc_inspections(ref_type, ref_id);

-- ============================================================
-- PM SCHEMA (Phase 6) - Project Management
-- ============================================================

CREATE TABLE pm.projects (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id        UUID NOT NULL REFERENCES shared.organizations(id),
    code          VARCHAR(30) NOT NULL,
    name          VARCHAR(300) NOT NULL,
    project_type  VARCHAR(20) DEFAULT 'internal',
    customer_id   UUID REFERENCES crm.customers(id),
    billing_model billing_model DEFAULT 'time_material',
    budget        NUMERIC(18,2) DEFAULT 0,
    actual_cost   NUMERIC(18,2) DEFAULT 0,
    start_date    DATE,
    end_date      DATE,
    status        VARCHAR(20) DEFAULT 'draft',
    manager_id    UUID REFERENCES auth.users(id),
    created_at    TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE(org_id, code)
);

CREATE TABLE pm.project_phases (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id  UUID NOT NULL REFERENCES pm.projects(id) ON DELETE CASCADE,
    name        VARCHAR(200) NOT NULL,
    start_date  DATE,
    end_date    DATE,
    status      VARCHAR(20) DEFAULT 'draft',
    seq         SMALLINT DEFAULT 0
);

CREATE TABLE pm.project_tasks (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phase_id     UUID NOT NULL REFERENCES pm.project_phases(id) ON DELETE CASCADE,
    name         VARCHAR(300) NOT NULL,
    assignee_id  UUID REFERENCES hrm.employees(id),
    est_hours    NUMERIC(8,2) DEFAULT 0,
    actual_hours NUMERIC(8,2) DEFAULT 0,
    due_date     DATE,
    status       VARCHAR(20) DEFAULT 'todo',
    priority     SMALLINT DEFAULT 3
);

CREATE TABLE pm.timesheets (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id UUID NOT NULL REFERENCES hrm.employees(id),
    project_id  UUID NOT NULL REFERENCES pm.projects(id),
    task_id     UUID REFERENCES pm.project_tasks(id),
    work_date   DATE NOT NULL,
    hours       NUMERIC(5,2) NOT NULL,
    billable    BOOLEAN DEFAULT TRUE,
    description TEXT,
    status      VARCHAR(20) DEFAULT 'draft',
    approved_by UUID REFERENCES auth.users(id),
    created_at  TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- PHASE 6 INDEXES (PM)
-- ============================================================
CREATE INDEX idx_pm_project_org ON pm.projects(org_id, status);
CREATE INDEX idx_pm_timesheet_emp ON pm.timesheets(employee_id, work_date);
CREATE INDEX idx_pm_timesheet_proj ON pm.timesheets(project_id);
CREATE INDEX idx_pm_task_assignee ON pm.project_tasks(assignee_id);

-- ============================================================
-- APPROVAL WORKFLOWS (shared across modules)
-- ============================================================

CREATE TABLE shared.approval_workflows (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id       UUID NOT NULL REFERENCES shared.organizations(id),
    name         VARCHAR(100) NOT NULL,
    module       VARCHAR(50) NOT NULL,
    doc_type     VARCHAR(50) NOT NULL,
    is_active    BOOLEAN DEFAULT TRUE
);

CREATE TABLE shared.approval_conditions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_id UUID NOT NULL REFERENCES shared.approval_workflows(id) ON DELETE CASCADE,
    field       VARCHAR(50) NOT NULL,
    operator    VARCHAR(10) NOT NULL,
    value       TEXT NOT NULL
);

CREATE TABLE shared.approval_steps (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_id     UUID NOT NULL REFERENCES shared.approval_workflows(id) ON DELETE CASCADE,
    step_order      SMALLINT NOT NULL,
    approver_type   VARCHAR(30) NOT NULL,
    approver_ref    TEXT,
    timeout_hours   SMALLINT DEFAULT 24,
    timeout_action  VARCHAR(20) DEFAULT 'escalate',
    is_parallel     BOOLEAN DEFAULT FALSE
);

CREATE TABLE shared.approval_requests (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workflow_id  UUID REFERENCES shared.approval_workflows(id),
    doc_type     VARCHAR(50) NOT NULL,
    doc_id       UUID NOT NULL,
    doc_amount   NUMERIC(18,2),
    status       VARCHAR(20) DEFAULT 'pending',
    current_step SMALLINT DEFAULT 1,
    requested_by UUID NOT NULL REFERENCES auth.users(id),
    requested_at TIMESTAMPTZ DEFAULT NOW(),
    completed_at TIMESTAMPTZ
);

CREATE TABLE shared.approval_actions (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id     UUID NOT NULL REFERENCES shared.approval_requests(id),
    step_order     SMALLINT NOT NULL,
    actor_id       UUID NOT NULL REFERENCES auth.users(id),
    action         approval_action NOT NULL,
    comment        TEXT,
    acted_at       TIMESTAMPTZ DEFAULT NOW()
);

-- ============================================================
-- PHASE 4-7 SEED DATA
-- ============================================================

-- Sample customers
INSERT INTO crm.customers(id, org_id, code, name, contact_name, contact_email, credit_limit) VALUES
    ('e0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', 'KH-001', 'Công ty TNHH ABC', 'Nguyễn Văn A', 'nva@abc.vn', 500000000),
    ('e0000000-0000-0000-0000-000000000002', 'a0000000-0000-0000-0000-000000000001', 'KH-002', 'Công ty CP XYZ', 'Trần Thị B', 'ttb@xyz.vn', 200000000);

-- Sample job positions
INSERT INTO hrm.job_positions(id, org_id, code, title, salary_min, salary_max) VALUES
    ('90000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', 'DEV', 'Software Developer', 15000000, 40000000),
    ('90000000-0000-0000-0000-000000000002', 'a0000000-0000-0000-0000-000000000001', 'MGR', 'Manager', 25000000, 60000000);
