package repo

import (
	"context"
	"fmt"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

// --- Structs ---

type StockMove struct {
	ID           string
	OrgID        string
	MoveNo       string
	MoveType     string // in, out, adjustment
	Status       string
	WarehouseID  string
	ItemID       string
	LotID        *string
	LocationID   *string
	Qty          float64
	UnitCost     float64
	TotalCost    float64
	SourceModule *string
	SourceDocID  *string
	Reference    *string
	PostedAt     *time.Time
	CreatedAt    time.Time
}

type StockBalance struct {
	ID          string
	WarehouseID string
	ItemID      string
	LotID       *string
	QtyOnHand   float64
	QtyReserved float64
	QtyAvailable float64
	AvgCost     float64
	UpdatedAt   time.Time
}

type Warehouse struct {
	ID       string
	OrgID    string
	Code     string
	Name     string
	IsActive bool
}

// --- Repository ---

type StockRepo struct {
	pool *pgxpool.Pool
}

func NewStockRepo(pool *pgxpool.Pool) *StockRepo {
	return &StockRepo{pool: pool}
}

// --- Stock Move CRUD ---

func (r *StockRepo) CreateStockMove(ctx context.Context, m *StockMove) error {
	row := r.pool.QueryRow(ctx,
		`INSERT INTO wms.stock_moves (org_id, move_no, move_type, status, warehouse_id, item_id, lot_id, location_id, qty, unit_cost, total_cost, source_module, source_doc_id, reference)
		 VALUES ($1, $2, $3::move_type, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14)
		 RETURNING id`,
		m.OrgID, m.MoveNo, m.MoveType, m.Status, m.WarehouseID, m.ItemID,
		m.LotID, m.LocationID, m.Qty, m.UnitCost, m.TotalCost,
		m.SourceModule, m.SourceDocID, m.Reference,
	)
	return row.Scan(&m.ID)
}

func (r *StockRepo) PostStockMove(ctx context.Context, moveID string) (*StockMove, error) {
	row := r.pool.QueryRow(ctx,
		`UPDATE wms.stock_moves SET status = 'posted'
		 WHERE id = $1 AND status = 'draft'
		 RETURNING id, org_id, move_no, move_type::text, status, warehouse_id, item_id, qty, created_at`,
		moveID,
	)
	m := &StockMove{}
	err := row.Scan(&m.ID, &m.OrgID, &m.MoveNo, &m.MoveType, &m.Status, &m.WarehouseID, &m.ItemID, &m.Qty, &m.CreatedAt)
	if err == pgx.ErrNoRows {
		return nil, fmt.Errorf("stock move not found or already posted")
	}
	return m, err
}

func (r *StockRepo) GetStockMoveByID(ctx context.Context, id string) (*StockMove, error) {
	m := &StockMove{}
	err := r.pool.QueryRow(ctx,
		`SELECT id, org_id, move_no, move_type::text, status, warehouse_id, item_id, qty, unit_cost, total_cost, created_at
		 FROM wms.stock_moves WHERE id = $1`, id,
	).Scan(&m.ID, &m.OrgID, &m.MoveNo, &m.MoveType, &m.Status, &m.WarehouseID, &m.ItemID, &m.Qty, &m.UnitCost, &m.TotalCost, &m.CreatedAt)
	if err == pgx.ErrNoRows {
		return nil, fmt.Errorf("stock move not found: %s", id)
	}
	return m, err
}

// --- Stock Balance ---

func (r *StockRepo) GetBalance(ctx context.Context, warehouseID, itemID string) (*StockBalance, error) {
	b := &StockBalance{}
	err := r.pool.QueryRow(ctx,
		`SELECT id, warehouse_id, item_id, lot_id, qty_on_hand, qty_reserved, qty_available, avg_cost, updated_at
		 FROM wms.stock_balances
		 WHERE warehouse_id = $1 AND item_id = $2
		 AND lot_id IS NULL
		 LIMIT 1`, warehouseID, itemID,
	).Scan(&b.ID, &b.WarehouseID, &b.ItemID, &b.LotID, &b.QtyOnHand, &b.QtyReserved, &b.QtyAvailable, &b.AvgCost, &b.UpdatedAt)
	if err == pgx.ErrNoRows {
		// Return zero balance
		return &StockBalance{
			WarehouseID: warehouseID,
			ItemID:      itemID,
		}, nil
	}
	return b, err
}

func (r *StockRepo) ListBalances(ctx context.Context, warehouseID, itemID string, page, size int) ([]StockBalance, int, error) {
	if size <= 0 {
		size = 20
	}
	if page <= 0 {
		page = 1
	}
	offset := (page - 1) * size

	// Build query with optional filters
	query := `SELECT id, warehouse_id, item_id, lot_id, qty_on_hand, qty_reserved, qty_available, avg_cost, updated_at
	          FROM wms.stock_balances WHERE 1=1`
	countQuery := `SELECT COUNT(*) FROM wms.stock_balances WHERE 1=1`
	var args []interface{}
	argIdx := 1

	if warehouseID != "" {
		query += fmt.Sprintf(" AND warehouse_id = $%d", argIdx)
		countQuery += fmt.Sprintf(" AND warehouse_id = $%d", argIdx)
		args = append(args, warehouseID)
		argIdx++
	}
	if itemID != "" {
		query += fmt.Sprintf(" AND item_id = $%d", argIdx)
		countQuery += fmt.Sprintf(" AND item_id = $%d", argIdx)
		args = append(args, itemID)
		argIdx++
	}

	// Count
	var total int
	r.pool.QueryRow(ctx, countQuery, args...).Scan(&total)

	// Data
	query += fmt.Sprintf(" ORDER BY updated_at DESC LIMIT $%d OFFSET $%d", argIdx, argIdx+1)
	args = append(args, size, offset)

	rows, err := r.pool.Query(ctx, query, args...)
	if err != nil {
		return nil, 0, err
	}
	defer rows.Close()

	var balances []StockBalance
	for rows.Next() {
		var b StockBalance
		if err := rows.Scan(&b.ID, &b.WarehouseID, &b.ItemID, &b.LotID, &b.QtyOnHand, &b.QtyReserved, &b.QtyAvailable, &b.AvgCost, &b.UpdatedAt); err != nil {
			return nil, 0, err
		}
		balances = append(balances, b)
	}
	return balances, total, nil
}

// --- Reserve / Release ---

func (r *StockRepo) ReserveStock(ctx context.Context, warehouseID, itemID string, qty float64) error {
	result, err := r.pool.Exec(ctx,
		`UPDATE wms.stock_balances
		 SET qty_reserved = qty_reserved + $3, updated_at = NOW()
		 WHERE warehouse_id = $1 AND item_id = $2 AND lot_id IS NULL
		   AND (qty_on_hand - qty_reserved) >= $3`,
		warehouseID, itemID, qty,
	)
	if err != nil {
		return err
	}
	if result.RowsAffected() == 0 {
		return fmt.Errorf("insufficient stock to reserve")
	}
	return nil
}

func (r *StockRepo) ReleaseReserve(ctx context.Context, warehouseID, itemID string, qty float64) error {
	_, err := r.pool.Exec(ctx,
		`UPDATE wms.stock_balances
		 SET qty_reserved = GREATEST(qty_reserved - $3, 0), updated_at = NOW()
		 WHERE warehouse_id = $1 AND item_id = $2 AND lot_id IS NULL`,
		warehouseID, itemID, qty,
	)
	return err
}

// --- Warehouse ---

func (r *StockRepo) GetWarehouse(ctx context.Context, id string) (*Warehouse, error) {
	w := &Warehouse{}
	err := r.pool.QueryRow(ctx,
		`SELECT id, org_id, code, name, is_active FROM wms.warehouses WHERE id = $1`, id,
	).Scan(&w.ID, &w.OrgID, &w.Code, &w.Name, &w.IsActive)
	if err == pgx.ErrNoRows {
		return nil, fmt.Errorf("warehouse not found: %s", id)
	}
	return w, err
}
