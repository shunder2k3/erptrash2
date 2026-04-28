package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"
	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

type ReportClient struct{ conn *grpc.ClientConn }

func NewReportClient(addr string) (*ReportClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")))
	if err != nil { return nil, fmt.Errorf("dial report-service: %w", err) }
	return &ReportClient{conn: conn}, nil
}
func (c *ReportClient) Close() { c.conn.Close() }
func (c *ReportClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.report.ReportService/"+method, reqBytes, &resp)
	if err != nil { return nil, err }
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}
func (c *ReportClient) Dashboard(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "Dashboard", req) }
func (c *ReportClient) StockSummary(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "StockSummary", req) }
