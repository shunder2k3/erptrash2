package server

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"net"

	"erp/services/wms-service/internal/repo"
	"erp/services/wms-service/internal/service"

	"google.golang.org/grpc"
	"google.golang.org/grpc/codes"
	"google.golang.org/grpc/metadata"
	"google.golang.org/grpc/status"
)

// GRPCServer wraps the WMS service and exposes it via a JSON-based unary handler.
type GRPCServer struct {
	svc    *service.StockService
	server *grpc.Server
}

func NewGRPCServer(svc *service.StockService) *GRPCServer {
	s := &GRPCServer{svc: svc}
	s.server = grpc.NewServer(
		grpc.UnaryInterceptor(loggingInterceptor),
	)
	registerWMSService(s.server, s)
	return s
}

func (s *GRPCServer) Start(port string) error {
	lis, err := net.Listen("tcp", ":"+port)
	if err != nil {
		return fmt.Errorf("listen: %w", err)
	}
	log.Printf("wms-service gRPC listening on :%s", port)
	return s.server.Serve(lis)
}

func (s *GRPCServer) Stop() {
	s.server.GracefulStop()
}

// --- Method implementations ---

func (s *GRPCServer) handleStockIn(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		OrgID        string  `json:"org_id"`
		WarehouseID  string  `json:"warehouse_id"`
		ItemID       string  `json:"item_id"`
		Qty          float64 `json:"qty"`
		LotID        *string `json:"lot_id"`
		LocationID   *string `json:"location_id"`
		SourceModule *string `json:"source_module"`
		SourceDocID  *string `json:"source_doc_id"`
		UnitCost     float64 `json:"unit_cost"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	move, err := s.svc.StockIn(ctx, service.StockInInput{
		OrgID:        req.OrgID,
		WarehouseID:  req.WarehouseID,
		ItemID:       req.ItemID,
		Qty:          req.Qty,
		LotID:        req.LotID,
		LocationID:   req.LocationID,
		SourceModule: req.SourceModule,
		SourceDocID:  req.SourceDocID,
		UnitCost:     req.UnitCost,
	})
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(moveToMap(move))
}

func (s *GRPCServer) handleStockOut(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		OrgID        string  `json:"org_id"`
		WarehouseID  string  `json:"warehouse_id"`
		ItemID       string  `json:"item_id"`
		Qty          float64 `json:"qty"`
		LotID        *string `json:"lot_id"`
		LocationID   *string `json:"location_id"`
		SourceModule *string `json:"source_module"`
		SourceDocID  *string `json:"source_doc_id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	move, err := s.svc.StockOut(ctx, service.StockOutInput{
		OrgID:        req.OrgID,
		WarehouseID:  req.WarehouseID,
		ItemID:       req.ItemID,
		Qty:          req.Qty,
		LotID:        req.LotID,
		LocationID:   req.LocationID,
		SourceModule: req.SourceModule,
		SourceDocID:  req.SourceDocID,
	})
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(moveToMap(move))
}

func (s *GRPCServer) handleAdjustStock(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		OrgID       string  `json:"org_id"`
		WarehouseID string  `json:"warehouse_id"`
		ItemID      string  `json:"item_id"`
		Qty         float64 `json:"qty"`
		Reason      string  `json:"reason"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	move, err := s.svc.AdjustStock(ctx, service.AdjustStockInput{
		OrgID:       req.OrgID,
		WarehouseID: req.WarehouseID,
		ItemID:      req.ItemID,
		Qty:         req.Qty,
		Reason:      req.Reason,
	})
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(moveToMap(move))
}

func (s *GRPCServer) handleReserveStock(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		WarehouseID  string  `json:"warehouse_id"`
		ItemID       string  `json:"item_id"`
		Qty          float64 `json:"qty"`
		SourceModule string  `json:"source_module"`
		SourceDocID  string  `json:"source_doc_id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	success, qtyAvail, err := s.svc.ReserveStock(ctx, req.WarehouseID, req.ItemID, req.Qty, req.SourceModule, req.SourceDocID)
	msg := ""
	if err != nil {
		msg = err.Error()
	}
	return json.Marshal(map[string]interface{}{
		"success":       success,
		"message":       msg,
		"qty_available": qtyAvail,
	})
}

func (s *GRPCServer) handleReleaseReserve(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		WarehouseID string  `json:"warehouse_id"`
		ItemID      string  `json:"item_id"`
		Qty         float64 `json:"qty"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	err := s.svc.ReleaseReserve(ctx, req.WarehouseID, req.ItemID, req.Qty)
	return json.Marshal(map[string]interface{}{
		"success": err == nil,
	})
}

func (s *GRPCServer) handleGetBalance(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		WarehouseID string `json:"warehouse_id"`
		ItemID      string `json:"item_id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	balance, err := s.svc.GetBalance(ctx, req.WarehouseID, req.ItemID)
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(map[string]interface{}{
		"warehouse_id":  balance.WarehouseID,
		"item_id":       balance.ItemID,
		"qty_on_hand":   balance.QtyOnHand,
		"qty_reserved":  balance.QtyReserved,
		"qty_available": balance.QtyAvailable,
		"avg_cost":      balance.AvgCost,
	})
}

func (s *GRPCServer) handleListBalances(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		WarehouseID string `json:"warehouse_id"`
		ItemID      string `json:"item_id"`
		Page        int    `json:"page"`
		Size        int    `json:"size"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	balances, total, err := s.svc.ListBalances(ctx, req.WarehouseID, req.ItemID, req.Page, req.Size)
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	var items []map[string]interface{}
	for _, b := range balances {
		items = append(items, map[string]interface{}{
			"warehouse_id":  b.WarehouseID,
			"item_id":       b.ItemID,
			"qty_on_hand":   b.QtyOnHand,
			"qty_reserved":  b.QtyReserved,
			"qty_available": b.QtyAvailable,
			"avg_cost":      b.AvgCost,
		})
	}
	return json.Marshal(map[string]interface{}{
		"balances": items,
		"total":    total,
	})
}

func (s *GRPCServer) handlePostStockMove(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		ID string `json:"id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	move, err := s.svc.PostStockMove(ctx, req.ID)
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(moveToMap(move))
}

// --- Helper ---

func moveToMap(m *repo.StockMove) map[string]interface{} {
	if m == nil {
		return nil
	}
	return map[string]interface{}{
		"id":         m.ID,
		"move_no":    m.MoveNo,
		"move_type":  m.MoveType,
		"status":     m.Status,
		"warehouse_id": m.WarehouseID,
		"item_id":    m.ItemID,
		"qty":        m.Qty,
		"created_at": m.CreatedAt.Format("2006-01-02T15:04:05Z"),
	}
}

// --- gRPC registration using generic codec (same pattern as auth-service) ---

type rawCodec struct{}

func (rawCodec) Marshal(v interface{}) ([]byte, error) {
	if b, ok := v.([]byte); ok {
		return b, nil
	}
	return json.Marshal(v)
}

func (rawCodec) Unmarshal(data []byte, v interface{}) error {
	if p, ok := v.(*[]byte); ok {
		*p = data
		return nil
	}
	return json.Unmarshal(data, v)
}

func (rawCodec) Name() string { return "json" }

func registerWMSService(s *grpc.Server, srv *GRPCServer) {
	methods := map[string]func(context.Context, []byte) ([]byte, error){
		"StockIn":        srv.handleStockIn,
		"StockOut":       srv.handleStockOut,
		"AdjustStock":    srv.handleAdjustStock,
		"ReserveStock":   srv.handleReserveStock,
		"ReleaseReserve": srv.handleReleaseReserve,
		"GetBalance":     srv.handleGetBalance,
		"ListBalances":   srv.handleListBalances,
		"PostStockMove":  srv.handlePostStockMove,
	}

	serviceDesc := grpc.ServiceDesc{
		ServiceName: "erp.wms.WMSService",
		HandlerType: (*interface{})(nil),
		Metadata:    "wms.proto",
	}

	for name, handler := range methods {
		h := handler // capture
		serviceDesc.Methods = append(serviceDesc.Methods, grpc.MethodDesc{
			MethodName: name,
			Handler: func(srv interface{}, ctx context.Context, dec func(interface{}) error, _ grpc.UnaryServerInterceptor) (interface{}, error) {
				var req []byte
				if err := dec(&req); err != nil {
					return nil, err
				}
				return h(ctx, req)
			},
		})
	}

	s.RegisterService(&serviceDesc, srv)
}

// --- Interceptor ---

func loggingInterceptor(ctx context.Context, req interface{}, info *grpc.UnaryServerInfo, handler grpc.UnaryHandler) (interface{}, error) {
	md, _ := metadata.FromIncomingContext(ctx)
	log.Printf("gRPC %s | metadata=%v", info.FullMethod, md)
	resp, err := handler(ctx, req)
	if err != nil {
		log.Printf("gRPC %s ERROR: %v", info.FullMethod, err)
	}
	return resp, err
}
