package server

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"net"

	"erp/services/report-service/internal/service"

	"google.golang.org/grpc"
	"google.golang.org/grpc/codes"
	"google.golang.org/grpc/status"
)

type GRPCServer struct {
	svc    *service.ReportService
	server *grpc.Server
}

func NewGRPCServer(svc *service.ReportService) *GRPCServer {
	s := &GRPCServer{svc: svc}
	s.server = grpc.NewServer()
	registerReportService(s.server, s)
	return s
}

func (s *GRPCServer) Start(port string) error {
	lis, err := net.Listen("tcp", ":"+port)
	if err != nil {
		return fmt.Errorf("listen: %w", err)
	}
	log.Printf("report-service gRPC listening on :%s", port)
	return s.server.Serve(lis)
}

func (s *GRPCServer) Stop() { s.server.GracefulStop() }

func (s *GRPCServer) handleDashboard(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		OrgID string `json:"org_id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	kpi, err := s.svc.GetDashboard(ctx, req.OrgID)
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(kpi)
}

func (s *GRPCServer) handleStockSummary(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		OrgID string `json:"org_id"`
		Limit int    `json:"limit"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	rows, err := s.svc.GetStockSummary(ctx, req.OrgID, req.Limit)
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(map[string]interface{}{"items": rows})
}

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

func registerReportService(s *grpc.Server, srv *GRPCServer) {
	methods := map[string]func(context.Context, []byte) ([]byte, error){
		"Dashboard":    srv.handleDashboard,
		"StockSummary": srv.handleStockSummary,
	}
	serviceDesc := grpc.ServiceDesc{
		ServiceName: "erp.report.ReportService",
		HandlerType: (*interface{})(nil),
		Metadata:    "report.proto",
	}
	for name, handler := range methods {
		h := handler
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
