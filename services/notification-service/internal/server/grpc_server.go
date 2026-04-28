package server

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"net"

	"erp/services/notification-service/internal/service"

	"google.golang.org/grpc"
	"google.golang.org/grpc/codes"
	"google.golang.org/grpc/status"
)

type GRPCServer struct {
	svc    *service.NotifService
	server *grpc.Server
}

func NewGRPCServer(svc *service.NotifService) *GRPCServer {
	s := &GRPCServer{svc: svc}
	s.server = grpc.NewServer()
	registerNotifService(s.server, s)
	return s
}

func (s *GRPCServer) Start(port string) error {
	lis, err := net.Listen("tcp", ":"+port)
	if err != nil {
		return fmt.Errorf("listen: %w", err)
	}
	log.Printf("notification-service gRPC listening on :%s", port)
	return s.server.Serve(lis)
}

func (s *GRPCServer) Stop() { s.server.GracefulStop() }

func (s *GRPCServer) handleSend(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		OrgID  string `json:"org_id"`
		UserID string `json:"user_id"`
		Title  string `json:"title"`
		Body   string `json:"body"`
		Module string `json:"module"`
		RefID  string `json:"ref_id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	err := s.svc.Send(ctx, service.SendInput{
		OrgID: req.OrgID, UserID: req.UserID, Title: req.Title,
		Body: req.Body, Module: req.Module, RefID: req.RefID,
	})
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(map[string]interface{}{"success": true})
}

func (s *GRPCServer) handleList(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		UserID string `json:"user_id"`
		Limit  int    `json:"limit"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	notifs, err := s.svc.List(ctx, req.UserID, req.Limit)
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(map[string]interface{}{"notifications": notifs})
}

func (s *GRPCServer) handleUnreadCount(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		UserID string `json:"user_id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	count, err := s.svc.GetUnreadCount(ctx, req.UserID)
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(map[string]interface{}{"count": count})
}

func (s *GRPCServer) handleMarkRead(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		UserID string `json:"user_id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	if err := s.svc.MarkRead(ctx, req.UserID); err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(map[string]interface{}{"success": true})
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

func registerNotifService(s *grpc.Server, srv *GRPCServer) {
	methods := map[string]func(context.Context, []byte) ([]byte, error){
		"Send":        srv.handleSend,
		"List":        srv.handleList,
		"UnreadCount": srv.handleUnreadCount,
		"MarkRead":    srv.handleMarkRead,
	}
	serviceDesc := grpc.ServiceDesc{
		ServiceName: "erp.notif.NotifService",
		HandlerType: (*interface{})(nil),
		Metadata:    "notif.proto",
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
