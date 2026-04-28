package service

import (
	"context"
	"encoding/json"
	"time"

	"erp/services/report-service/internal/repo"

	"github.com/redis/go-redis/v9"
)

type ReportService struct {
	repo  *repo.ReportRepo
	redis *redis.Client
}

func NewReportService(r *repo.ReportRepo, rdb *redis.Client) *ReportService {
	return &ReportService{repo: r, redis: rdb}
}

func (s *ReportService) GetDashboard(ctx context.Context, orgID string) (*repo.DashboardKPI, error) {
	// Cache-first
	key := "report:dashboard:" + orgID
	cached, err := s.redis.Get(ctx, key).Bytes()
	if err == nil {
		var kpi repo.DashboardKPI
		if json.Unmarshal(cached, &kpi) == nil {
			return &kpi, nil
		}
	}
	kpi, err := s.repo.GetDashboardKPI(ctx, orgID)
	if err != nil {
		return nil, err
	}
	// Cache for 5 minutes
	if data, err := json.Marshal(kpi); err == nil {
		s.redis.Set(ctx, key, data, 5*time.Minute)
	}
	return kpi, nil
}

func (s *ReportService) GetStockSummary(ctx context.Context, orgID string, limit int) ([]repo.StockSummaryRow, error) {
	return s.repo.GetStockSummary(ctx, orgID, limit)
}
