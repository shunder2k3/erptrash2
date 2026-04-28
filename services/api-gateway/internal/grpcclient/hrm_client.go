package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"
	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

type HRMClient struct{ conn *grpc.ClientConn }

func NewHRMClient(addr string) (*HRMClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")))
	if err != nil { return nil, fmt.Errorf("dial hrm-service: %w", err) }
	return &HRMClient{conn: conn}, nil
}
func (c *HRMClient) Close() { c.conn.Close() }
func (c *HRMClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.hrm.HRMService/"+method, reqBytes, &resp)
	if err != nil { return nil, err }
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}
func (c *HRMClient) CreateEmployee(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateEmployee", req) }
func (c *HRMClient) GetEmployee(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetEmployee", req) }
func (c *HRMClient) ListEmployees(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ListEmployees", req) }
func (c *HRMClient) CreateLeave(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateLeave", req) }
func (c *HRMClient) ApproveLeave(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ApproveLeave", req) }
func (c *HRMClient) RunPayroll(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "RunPayroll", req) }
func (c *HRMClient) GetPayroll(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetPayroll", req) }
func (c *HRMClient) ApprovePayroll(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ApprovePayroll", req) }
func (c *HRMClient) GetPayslips(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetPayslips", req) }
