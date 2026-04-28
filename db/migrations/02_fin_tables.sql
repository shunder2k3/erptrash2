-- ============================================================
-- FIN SCHEMA TABLES (run after init.sql)
-- ============================================================

-- Chart of Accounts
CREATE TABLE IF NOT EXISTS fin.chart_of_accounts (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id           UUID NOT NULL REFERENCES shared.organizations(id),
    code             VARCHAR(20) NOT NULL,
    name             VARCHAR(200) NOT NULL,
    account_type     account_type NOT NULL,
    parent_id        UUID REFERENCES fin.chart_of_accounts(id),
    is_control_acct  BOOLEAN DEFAULT FALSE,
    allow_multi_curr BOOLEAN DEFAULT FALSE,
    is_active        BOOLEAN DEFAULT TRUE,
    UNIQUE(org_id, code)
);

-- Cost Centers
CREATE TABLE IF NOT EXISTS fin.cost_centers (
    id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id    UUID NOT NULL REFERENCES shared.organizations(id),
    code      VARCHAR(30) UNIQUE NOT NULL,
    name      VARCHAR(200) NOT NULL,
    parent_id UUID REFERENCES fin.cost_centers(id),
    is_active BOOLEAN DEFAULT TRUE
);

-- Journal Entries
CREATE TABLE IF NOT EXISTS fin.journal_entries (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    entry_no        VARCHAR(30) UNIQUE NOT NULL,
    entry_date      DATE NOT NULL,
    posting_date    DATE NOT NULL,
    period_id       UUID NOT NULL REFERENCES shared.fiscal_periods(id),
    status          doc_status DEFAULT 'draft',
    description     TEXT,
    currency        CHAR(3) NOT NULL REFERENCES shared.currencies(code),
    exchange_rate   NUMERIC(18,6) DEFAULT 1,
    source_module   VARCHAR(50),
    source_doc_id   UUID,
    total_debit     NUMERIC(18,2) DEFAULT 0,
    total_credit    NUMERIC(18,2) DEFAULT 0,
    posted_by       UUID REFERENCES auth.users(id),
    posted_at       TIMESTAMPTZ,
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    created_by      UUID REFERENCES auth.users(id),
    CONSTRAINT je_balanced CHECK (total_debit = total_credit)
);

-- Journal Entry Lines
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
    currency       CHAR(3) REFERENCES shared.currencies(code),
    fx_amount      NUMERIC(18,2),
    CONSTRAINT line_one_side CHECK (NOT (debit > 0 AND credit > 0))
);

-- Budgets
CREATE TABLE IF NOT EXISTS fin.budgets (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id          UUID NOT NULL REFERENCES shared.organizations(id),
    fiscal_year_id  UUID NOT NULL REFERENCES shared.fiscal_years(id),
    cost_center_id  UUID REFERENCES fin.cost_centers(id),
    account_id      UUID NOT NULL REFERENCES fin.chart_of_accounts(id),
    jan NUMERIC(18,2) DEFAULT 0, feb NUMERIC(18,2) DEFAULT 0,
    mar NUMERIC(18,2) DEFAULT 0, apr NUMERIC(18,2) DEFAULT 0,
    may NUMERIC(18,2) DEFAULT 0, jun NUMERIC(18,2) DEFAULT 0,
    jul NUMERIC(18,2) DEFAULT 0, aug NUMERIC(18,2) DEFAULT 0,
    sep NUMERIC(18,2) DEFAULT 0, oct NUMERIC(18,2) DEFAULT 0,
    nov NUMERIC(18,2) DEFAULT 0, dec_amt NUMERIC(18,2) DEFAULT 0,
    status          doc_status DEFAULT 'draft',
    approved_by     UUID REFERENCES auth.users(id),
    UNIQUE(org_id, fiscal_year_id, cost_center_id, account_id)
);

-- Indexes
CREATE INDEX IF NOT EXISTS idx_je_period ON fin.journal_entries(period_id, status);
CREATE INDEX IF NOT EXISTS idx_je_source ON fin.journal_entries(source_module, source_doc_id);
CREATE INDEX IF NOT EXISTS idx_jel_account ON fin.journal_entry_lines(account_id);
CREATE INDEX IF NOT EXISTS idx_jel_je ON fin.journal_entry_lines(je_id);

-- Seed: default chart of accounts (Vietnamese TT200)
INSERT INTO fin.chart_of_accounts (org_id, code, name, account_type) VALUES
    ('a0000000-0000-0000-0000-000000000001', '111', 'Tiền mặt', 'asset'),
    ('a0000000-0000-0000-0000-000000000001', '112', 'Tiền gửi ngân hàng', 'asset'),
    ('a0000000-0000-0000-0000-000000000001', '131', 'Phải thu khách hàng', 'asset'),
    ('a0000000-0000-0000-0000-000000000001', '152', 'Nguyên vật liệu', 'asset'),
    ('a0000000-0000-0000-0000-000000000001', '155', 'Thành phẩm', 'asset'),
    ('a0000000-0000-0000-0000-000000000001', '156', 'Hàng hóa', 'asset'),
    ('a0000000-0000-0000-0000-000000000001', '211', 'TSCĐ hữu hình', 'asset'),
    ('a0000000-0000-0000-0000-000000000001', '331', 'Phải trả nhà cung cấp', 'liability'),
    ('a0000000-0000-0000-0000-000000000001', '334', 'Phải trả người lao động', 'liability'),
    ('a0000000-0000-0000-0000-000000000001', '338', 'Phải trả, phải nộp khác', 'liability'),
    ('a0000000-0000-0000-0000-000000000001', '411', 'Vốn chủ sở hữu', 'equity'),
    ('a0000000-0000-0000-0000-000000000001', '413', 'Chênh lệch tỷ giá', 'equity'),
    ('a0000000-0000-0000-0000-000000000001', '511', 'Doanh thu bán hàng', 'revenue'),
    ('a0000000-0000-0000-0000-000000000001', '515', 'Doanh thu tài chính', 'revenue'),
    ('a0000000-0000-0000-0000-000000000001', '621', 'Chi phí NVL trực tiếp', 'expense'),
    ('a0000000-0000-0000-0000-000000000001', '622', 'Chi phí NC trực tiếp', 'expense'),
    ('a0000000-0000-0000-0000-000000000001', '627', 'Chi phí SX chung', 'expense'),
    ('a0000000-0000-0000-0000-000000000001', '641', 'Chi phí bán hàng', 'expense'),
    ('a0000000-0000-0000-0000-000000000001', '642', 'Chi phí QLDN', 'expense')
ON CONFLICT DO NOTHING;

-- Seed: fiscal year 2026
INSERT INTO shared.fiscal_years (id, org_id, year_name, start_date, end_date) VALUES
    ('b0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', '2026', '2026-01-01', '2026-12-31')
ON CONFLICT DO NOTHING;

-- Seed: 12 fiscal periods
INSERT INTO shared.fiscal_periods (fiscal_year_id, period_no, start_date, end_date) VALUES
    ('b0000000-0000-0000-0000-000000000001', 1, '2026-01-01', '2026-01-31'),
    ('b0000000-0000-0000-0000-000000000001', 2, '2026-02-01', '2026-02-28'),
    ('b0000000-0000-0000-0000-000000000001', 3, '2026-03-01', '2026-03-31'),
    ('b0000000-0000-0000-0000-000000000001', 4, '2026-04-01', '2026-04-30'),
    ('b0000000-0000-0000-0000-000000000001', 5, '2026-05-01', '2026-05-31'),
    ('b0000000-0000-0000-0000-000000000001', 6, '2026-06-01', '2026-06-30'),
    ('b0000000-0000-0000-0000-000000000001', 7, '2026-07-01', '2026-07-31'),
    ('b0000000-0000-0000-0000-000000000001', 8, '2026-08-01', '2026-08-31'),
    ('b0000000-0000-0000-0000-000000000001', 9, '2026-09-01', '2026-09-30'),
    ('b0000000-0000-0000-0000-000000000001', 10, '2026-10-01', '2026-10-31'),
    ('b0000000-0000-0000-0000-000000000001', 11, '2026-11-01', '2026-11-30'),
    ('b0000000-0000-0000-0000-000000000001', 12, '2026-12-01', '2026-12-31')
ON CONFLICT DO NOTHING;
