package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"
	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

type MFGClient struct{ conn *grpc.ClientConn }

func NewMFGClient(addr string) (*MFGClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")))
	if err != nil { return nil, fmt.Errorf("dial mfg-service: %w", err) }
	return &MFGClient{conn: conn}, nil
}
func (c *MFGClient) Close() { c.conn.Close() }
func (c *MFGClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.mfg.MFGService/"+method, reqBytes, &resp)
	if err != nil { return nil, err }
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}
func (c *MFGClient) CreateBom(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateBom", req) }
func (c *MFGClient) GetBom(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetBom", req) }
func (c *MFGClient) CreateMO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateMO", req) }
func (c *MFGClient) GetMO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetMO", req) }
func (c *MFGClient) ListMOs(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ListMOs", req) }
func (c *MFGClient) StartMO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "StartMO", req) }
func (c *MFGClient) CompleteMO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CompleteMO", req) }
func (c *MFGClient) CreateQC(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateQC", req) }
