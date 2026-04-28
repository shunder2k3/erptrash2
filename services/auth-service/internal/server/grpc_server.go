package server

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"net"

	"erp/services/auth-service/internal/service"

	"google.golang.org/grpc"
	"google.golang.org/grpc/codes"
	"google.golang.org/grpc/metadata"
	"google.golang.org/grpc/status"
)

// GRPCServer wraps the auth service and exposes it via a JSON-based unary handler.
// In production, replace this with proper protoc-generated code.
// This approach works NOW without requiring protoc toolchain.
type GRPCServer struct {
	svc    *service.AuthService
	server *grpc.Server
}

func NewGRPCServer(svc *service.AuthService) *GRPCServer {
	s := &GRPCServer{svc: svc}
	s.server = grpc.NewServer(
		grpc.UnaryInterceptor(loggingInterceptor),
	)
	// Register using generic service descriptor
	registerAuthService(s.server, s)
	return s
}

func (s *GRPCServer) Start(port string) error {
	lis, err := net.Listen("tcp", ":"+port)
	if err != nil {
		return fmt.Errorf("listen: %w", err)
	}
	log.Printf("auth-service gRPC listening on :%s", port)
	return s.server.Serve(lis)
}

func (s *GRPCServer) Stop() {
	s.server.GracefulStop()
}

// --- Method implementations using JSON encoding over gRPC ---
// Each method receives raw bytes, decodes, calls service, encodes response.

func (s *GRPCServer) handleRegister(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		OrgID    string `json:"org_id"`
		Username string `json:"username"`
		Email    string `json:"email"`
		Password string `json:"password"`
		FullName string `json:"full_name"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	out, err := s.svc.Register(ctx, service.RegisterInput{
		OrgID: req.OrgID, Username: req.Username,
		Email: req.Email, Password: req.Password, FullName: req.FullName,
	})
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(out)
}

func (s *GRPCServer) handleLogin(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		Username string `json:"username"`
		Password string `json:"password"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	out, err := s.svc.Login(ctx, req.Username, req.Password)
	if err != nil {
		return nil, status.Errorf(codes.Unauthenticated, "%v", err)
	}
	return json.Marshal(out)
}

func (s *GRPCServer) handleValidateToken(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		Token string `json:"token"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	claims, err := s.svc.ValidateToken(ctx, req.Token)
	if err != nil {
		return json.Marshal(map[string]interface{}{"valid": false})
	}
	return json.Marshal(map[string]interface{}{
		"valid":   true,
		"user_id": claims.UserID,
		"org_id":  claims.OrgID,
		"roles":   claims.Roles,
	})
}

func (s *GRPCServer) handleRefreshToken(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		Token string `json:"token"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	out, err := s.svc.RefreshToken(ctx, req.Token)
	if err != nil {
		return nil, status.Errorf(codes.Unauthenticated, "%v", err)
	}
	return json.Marshal(out)
}

func (s *GRPCServer) handleLogout(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		Token string `json:"token"`
	}
	json.Unmarshal(rawReq, &req)
	s.svc.Logout(ctx, req.Token)
	return json.Marshal(map[string]string{"status": "ok"})
}

func (s *GRPCServer) handleGetPermissions(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		UserID string `json:"user_id"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	perms, err := s.svc.GetPermissions(ctx, req.UserID)
	if err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(map[string]interface{}{"permissions": perms})
}

func (s *GRPCServer) handleAssignRole(ctx context.Context, rawReq []byte) ([]byte, error) {
	var req struct {
		UserID    string `json:"user_id"`
		RoleCode  string `json:"role_code"`
		GrantedBy string `json:"granted_by"`
	}
	if err := json.Unmarshal(rawReq, &req); err != nil {
		return nil, status.Errorf(codes.InvalidArgument, "bad request")
	}
	if err := s.svc.AssignRole(ctx, req.UserID, req.RoleCode, req.GrantedBy); err != nil {
		return nil, status.Errorf(codes.Internal, "%v", err)
	}
	return json.Marshal(map[string]string{"status": "ok"})
}

// --- gRPC registration using generic codec ---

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

func registerAuthService(s *grpc.Server, srv *GRPCServer) {
	methods := map[string]func(context.Context, []byte) ([]byte, error){
		"Register":       srv.handleRegister,
		"Login":          srv.handleLogin,
		"ValidateToken":  srv.handleValidateToken,
		"RefreshToken":   srv.handleRefreshToken,
		"Logout":         srv.handleLogout,
		"GetPermissions": srv.handleGetPermissions,
		"AssignRole":     srv.handleAssignRole,
	}

	serviceDesc := grpc.ServiceDesc{
		ServiceName: "erp.auth.AuthService",
		HandlerType: (*interface{})(nil),
		Metadata:    "auth.proto",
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
