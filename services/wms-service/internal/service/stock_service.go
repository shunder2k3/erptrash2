package service

import (
	"context"
	"fmt"
	"log"
	"time"

	"erp/services/wms-service/internal/cache"
	"erp/services/wms-service/internal/repo"
)

type StockService struct {
	repo  *repo.StockRepo
	cache *cache.RedisCache
}

func NewStockService(repo *repo.StockRepo, cache *cache.RedisCache) *StockService {
	return &StockService{repo: repo, cache: cache}
}

// --- StockIn: Create stock_move(type=in) → post → update cache ---

type StockInInput struct {
	OrgID        string
	WarehouseID  string
	ItemID       string
	Qty          float64
	LotID        *string
	LocationID   *string
	SourceModule *string
	SourceDocID  *string
	UnitCost     float64
}

func (s *StockService) StockIn(ctx context.Context, in StockInInput) (*repo.StockMove, error) {
	if in.Qty <= 0 {
		return nil, fmt.Errorf("qty must be positive")
	}

	// Generate move number
	seq, _ := s.cache.NextSequence(ctx, in.OrgID, "SM")
	year := time.Now().Year()
	moveNo := fmt.Sprintf("SM-%d-%05d", year, seq)

	move := &repo.StockMove{
		OrgID:        in.OrgID,
		MoveNo:       moveNo,
		MoveType:     "in",
		Status:       "draft",
		WarehouseID:  in.WarehouseID,
		ItemID:       in.ItemID,
		LotID:        in.LotID,
		LocationID:   in.LocationID,
		Qty:          in.Qty,
		UnitCost:     in.UnitCost,
		TotalCost:    in.Qty * in.UnitCost,
		SourceModule: in.SourceModule,
		SourceDocID:  in.SourceDocID,
	}

	if err := s.repo.CreateStockMove(ctx, move); err != nil {
		return nil, fmt.Errorf("create stock move: %w", err)
	}

	// Auto-post (the DB trigger handles balance update)
	posted, err := s.repo.PostStockMove(ctx, move.ID)
	if err != nil {
		// Try to find by move_no since we didn't get the ID back
		log.Printf("auto-post stock move %s: %v", moveNo, err)
		return move, nil
	}

	// Invalidate cache
	s.cache.InvalidateStockCache(ctx, in.WarehouseID, in.ItemID)

	return posted, nil
}

// --- StockOut: Check balance → create stock_move(type=out) → post ---

type StockOutInput struct {
	OrgID        string
	WarehouseID  string
	ItemID       string
	Qty          float64
	LotID        *string
	LocationID   *string
	SourceModule *string
	SourceDocID  *string
}

func (s *StockService) StockOut(ctx context.Context, in StockOutInput) (*repo.StockMove, error) {
	if in.Qty <= 0 {
		return nil, fmt.Errorf("qty must be positive")
	}

	// BR-WMS-002: Check stock before allowing out
	balance, err := s.repo.GetBalance(ctx, in.WarehouseID, in.ItemID)
	if err != nil {
		return nil, fmt.Errorf("check balance: %w", err)
	}
	if balance.QtyAvailable < in.Qty {
		return nil, fmt.Errorf("insufficient stock: available=%.3f, requested=%.3f", balance.QtyAvailable, in.Qty)
	}

	seq, _ := s.cache.NextSequence(ctx, in.OrgID, "SM")
	year := time.Now().Year()
	moveNo := fmt.Sprintf("SM-%d-%05d", year, seq)

	move := &repo.StockMove{
		OrgID:        in.OrgID,
		MoveNo:       moveNo,
		MoveType:     "out",
		Status:       "draft",
		WarehouseID:  in.WarehouseID,
		ItemID:       in.ItemID,
		LotID:        in.LotID,
		LocationID:   in.LocationID,
		Qty:          in.Qty,
		UnitCost:     balance.AvgCost,
		TotalCost:    in.Qty * balance.AvgCost,
		SourceModule: in.SourceModule,
		SourceDocID:  in.SourceDocID,
	}

	if err := s.repo.CreateStockMove(ctx, move); err != nil {
		return nil, fmt.Errorf("create stock move: %w", err)
	}

	posted, err := s.repo.PostStockMove(ctx, move.ID)
	if err != nil {
		log.Printf("auto-post stock move %s: %v", moveNo, err)
		return move, nil
	}

	s.cache.InvalidateStockCache(ctx, in.WarehouseID, in.ItemID)
	return posted, nil
}

// --- AdjustStock ---

type AdjustStockInput struct {
	OrgID       string
	WarehouseID string
	ItemID      string
	Qty         float64 // can be negative
	Reason      string
}

func (s *StockService) AdjustStock(ctx context.Context, in AdjustStockInput) (*repo.StockMove, error) {
	seq, _ := s.cache.NextSequence(ctx, in.OrgID, "SM")
	year := time.Now().Year()
	moveNo := fmt.Sprintf("SM-%d-%05d", year, seq)

	reason := in.Reason
	move := &repo.StockMove{
		OrgID:       in.OrgID,
		MoveNo:      moveNo,
		MoveType:    "adjustment",
		Status:      "draft",
		WarehouseID: in.WarehouseID,
		ItemID:      in.ItemID,
		Qty:         in.Qty,
		Reference:   &reason,
	}

	if err := s.repo.CreateStockMove(ctx, move); err != nil {
		return nil, fmt.Errorf("create adjustment: %w", err)
	}

	posted, err := s.repo.PostStockMove(ctx, move.ID)
	if err != nil {
		log.Printf("auto-post adjustment %s: %v", moveNo, err)
		return move, nil
	}

	s.cache.InvalidateStockCache(ctx, in.WarehouseID, in.ItemID)
	return posted, nil
}

// --- ReserveStock: Redis lock → check → reserve → release lock ---

func (s *StockService) ReserveStock(ctx context.Context, warehouseID, itemID string, qty float64, sourceModule, sourceDocID string) (bool, float64, error) {
	// Acquire distributed lock
	locked, err := s.cache.AcquireReserveLock(ctx, itemID, warehouseID)
	if err != nil || !locked {
		return false, 0, fmt.Errorf("could not acquire reserve lock")
	}
	defer s.cache.ReleaseLock(ctx, itemID, warehouseID)

	// Check available
	balance, err := s.repo.GetBalance(ctx, warehouseID, itemID)
	if err != nil {
		return false, 0, err
	}
	if balance.QtyAvailable < qty {
		return false, balance.QtyAvailable, fmt.Errorf("insufficient stock for reservation")
	}

	// Reserve
	if err := s.repo.ReserveStock(ctx, warehouseID, itemID, qty); err != nil {
		return false, balance.QtyAvailable, err
	}

	s.cache.InvalidateStockCache(ctx, warehouseID, itemID)
	return true, balance.QtyAvailable - qty, nil
}

// --- ReleaseReserve ---

func (s *StockService) ReleaseReserve(ctx context.Context, warehouseID, itemID string, qty float64) error {
	if err := s.repo.ReleaseReserve(ctx, warehouseID, itemID, qty); err != nil {
		return err
	}
	s.cache.InvalidateStockCache(ctx, warehouseID, itemID)
	return nil
}

// --- GetBalance: cache-first → DB fallback ---

func (s *StockService) GetBalance(ctx context.Context, warehouseID, itemID string) (*repo.StockBalance, error) {
	// Try cache first
	cached, err := s.cache.GetStockCache(ctx, warehouseID, itemID)
	if err == nil && cached != nil {
		return &repo.StockBalance{
			WarehouseID:  warehouseID,
			ItemID:       itemID,
			QtyOnHand:    cached.QtyOnHand,
			QtyReserved:  cached.QtyReserved,
			QtyAvailable: cached.QtyOnHand - cached.QtyReserved,
			AvgCost:      cached.AvgCost,
		}, nil
	}

	// DB fallback
	balance, err := s.repo.GetBalance(ctx, warehouseID, itemID)
	if err != nil {
		return nil, err
	}

	// Update cache
	s.cache.SetStockCache(ctx, warehouseID, itemID, &cache.StockCacheEntry{
		QtyOnHand:   balance.QtyOnHand,
		QtyReserved: balance.QtyReserved,
		AvgCost:     balance.AvgCost,
	})

	return balance, nil
}

// --- ListBalances ---

func (s *StockService) ListBalances(ctx context.Context, warehouseID, itemID string, page, size int) ([]repo.StockBalance, int, error) {
	return s.repo.ListBalances(ctx, warehouseID, itemID, page, size)
}

// --- PostStockMove ---

func (s *StockService) PostStockMove(ctx context.Context, moveID string) (*repo.StockMove, error) {
	move, err := s.repo.PostStockMove(ctx, moveID)
	if err != nil {
		return nil, err
	}
	s.cache.InvalidateStockCache(ctx, move.WarehouseID, move.ItemID)
	return move, nil
}
