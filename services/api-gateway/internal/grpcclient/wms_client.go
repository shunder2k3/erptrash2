package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"

	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

// WMSClient calls wms-service via gRPC using JSON codec.
type WMSClient struct {
	conn *grpc.ClientConn
}

func NewWMSClient(addr string) (*WMSClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")),
	)
	if err != nil {
		return nil, fmt.Errorf("dial wms-service: %w", err)
	}
	return &WMSClient{conn: conn}, nil
}

func (c *WMSClient) Close() { c.conn.Close() }

func (c *WMSClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.wms.WMSService/"+method, reqBytes, &resp)
	if err != nil {
		return nil, err
	}
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}

func (c *WMSClient) StockIn(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "StockIn", req)
}

func (c *WMSClient) StockOut(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "StockOut", req)
}

func (c *WMSClient) AdjustStock(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "AdjustStock", req)
}

func (c *WMSClient) ReserveStock(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ReserveStock", req)
}

func (c *WMSClient) ReleaseReserve(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ReleaseReserve", req)
}

func (c *WMSClient) GetBalance(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "GetBalance", req)
}

func (c *WMSClient) ListBalances(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ListBalances", req)
}

func (c *WMSClient) PostStockMove(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "PostStockMove", req)
}
