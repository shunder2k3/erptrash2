package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"

	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

// SCMClient calls scm-service via gRPC using JSON codec.
type SCMClient struct {
	conn *grpc.ClientConn
}

func NewSCMClient(addr string) (*SCMClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")),
	)
	if err != nil {
		return nil, fmt.Errorf("dial scm-service: %w", err)
	}
	return &SCMClient{conn: conn}, nil
}

func (c *SCMClient) Close() { c.conn.Close() }

func (c *SCMClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.scm.SCMService/"+method, reqBytes, &resp)
	if err != nil {
		return nil, err
	}
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}

// --- Vendor ---
func (c *SCMClient) CreateVendor(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "CreateVendor", req)
}
func (c *SCMClient) GetVendor(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "GetVendor", req)
}
func (c *SCMClient) ListVendors(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ListVendors", req)
}
func (c *SCMClient) UpdateVendorScore(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "UpdateVendorScore", req)
}

// --- PR ---
func (c *SCMClient) CreatePR(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "CreatePR", req)
}
func (c *SCMClient) GetPR(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "GetPR", req)
}
func (c *SCMClient) ListPRs(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ListPRs", req)
}
func (c *SCMClient) ApprovePR(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ApprovePR", req)
}

// --- PO ---
func (c *SCMClient) CreatePO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "CreatePO", req)
}
func (c *SCMClient) GetPO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "GetPO", req)
}
func (c *SCMClient) ListPOs(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ListPOs", req)
}
func (c *SCMClient) ApprovePO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ApprovePO", req)
}

// --- GRN ---
func (c *SCMClient) CreateGRN(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "CreateGRN", req)
}
func (c *SCMClient) GetGRN(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "GetGRN", req)
}
func (c *SCMClient) PostGRN(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "PostGRN", req)
}

// --- Vendor Invoice ---
func (c *SCMClient) CreateVendorInvoice(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "CreateVendorInvoice", req)
}
func (c *SCMClient) GetVendorInvoice(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "GetVendorInvoice", req)
}
func (c *SCMClient) MatchInvoice(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "MatchInvoice", req)
}
