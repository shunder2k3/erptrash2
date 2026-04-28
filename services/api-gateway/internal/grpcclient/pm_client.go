package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"
	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

type PMClient struct{ conn *grpc.ClientConn }

func NewPMClient(addr string) (*PMClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")))
	if err != nil { return nil, fmt.Errorf("dial pm-service: %w", err) }
	return &PMClient{conn: conn}, nil
}
func (c *PMClient) Close() { c.conn.Close() }
func (c *PMClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.pm.PMService/"+method, reqBytes, &resp)
	if err != nil { return nil, err }
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}
func (c *PMClient) CreateProject(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateProject", req) }
func (c *PMClient) GetProject(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetProject", req) }
func (c *PMClient) ListProjects(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ListProjects", req) }
func (c *PMClient) LogTime(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "LogTime", req) }
func (c *PMClient) ListTimesheets(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ListTimesheets", req) }
