package repo

import (
	"context"

	"github.com/jackc/pgx/v5/pgxpool"
)

type ReportRepo struct {
	pool *pgxpool.Pool
}

func NewReportRepo(pool *pgxpool.Pool) *ReportRepo {
	return &ReportRepo{pool: pool}
}

type DashboardKPI struct {
	TotalRevenue    float64 `json:"total_revenue"`
	TotalExpenses   float64 `json:"total_expenses"`
	OpenSOs         int     `json:"open_sos"`
	OpenPOs         int     `json:"open_pos"`
	OverdueInvoices int     `json:"overdue_invoices"`
	ActiveMOs       int     `json:"active_mos"`
	TotalEmployees  int     `json:"total_employees"`
}

func (r *ReportRepo) GetDashboardKPI(ctx context.Context, orgID string) (*DashboardKPI, error) {
	kpi := &DashboardKPI{}

	// Revenue from posted sales invoices
	r.pool.QueryRow(ctx,
		`SELECT COALESCE(SUM(total_amount),0) FROM crm.sales_invoices WHERE org_id=$1 AND status='paid'`, orgID).
		Scan(&kpi.TotalRevenue)

	// Open SOs
	r.pool.QueryRow(ctx,
		`SELECT COUNT(*) FROM crm.sales_orders WHERE org_id=$1 AND status IN ('draft','approved')`, orgID).
		Scan(&kpi.OpenSOs)

	// Open POs
	r.pool.QueryRow(ctx,
		`SELECT COUNT(*) FROM scm.purchase_orders WHERE org_id=$1 AND status IN ('draft','approved')`, orgID).
		Scan(&kpi.OpenPOs)

	// Overdue invoices
	r.pool.QueryRow(ctx,
		`SELECT COUNT(*) FROM crm.sales_invoices WHERE org_id=$1 AND due_date < CURRENT_DATE AND status NOT IN ('paid','cancelled')`, orgID).
		Scan(&kpi.OverdueInvoices)

	// Active MOs
	r.pool.QueryRow(ctx,
		`SELECT COUNT(*) FROM mfg.production_orders WHERE org_id=$1 AND status='in_progress'`, orgID).
		Scan(&kpi.ActiveMOs)

	// Total active employees
	r.pool.QueryRow(ctx,
		`SELECT COUNT(*) FROM hrm.employees WHERE org_id=$1 AND status='active'`, orgID).
		Scan(&kpi.TotalEmployees)

	return kpi, nil
}

type StockSummaryRow struct {
	ItemID      string  `json:"item_id"`
	WarehouseID string  `json:"warehouse_id"`
	QtyOnHand   float64 `json:"qty_on_hand"`
	QtyReserved float64 `json:"qty_reserved"`
	AvgCost     float64 `json:"avg_cost"`
}

func (r *ReportRepo) GetStockSummary(ctx context.Context, orgID string, limit int) ([]StockSummaryRow, error) {
	if limit <= 0 {
		limit = 50
	}
	rows, err := r.pool.Query(ctx,
		`SELECT sb.item_id::text, sb.warehouse_id::text, sb.qty_on_hand, sb.qty_reserved, sb.avg_cost
		 FROM wms.stock_balances sb
		 JOIN wms.warehouses w ON w.id = sb.warehouse_id
		 WHERE w.org_id = $1
		 ORDER BY sb.qty_on_hand DESC LIMIT $2`, orgID, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var result []StockSummaryRow
	for rows.Next() {
		var r StockSummaryRow
		if err := rows.Scan(&r.ItemID, &r.WarehouseID, &r.QtyOnHand, &r.QtyReserved, &r.AvgCost); err != nil {
			continue
		}
		result = append(result, r)
	}
	return result, nil
}
