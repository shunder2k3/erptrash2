package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"

	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

// FinClient calls fin-service via gRPC using JSON codec.
type FinClient struct {
	conn *grpc.ClientConn
}

func NewFinClient(addr string) (*FinClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")),
	)
	if err != nil {
		return nil, fmt.Errorf("dial fin-service: %w", err)
	}
	return &FinClient{conn: conn}, nil
}

func (c *FinClient) Close() { c.conn.Close() }

func (c *FinClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.fin.FinanceService/"+method, reqBytes, &resp)
	if err != nil {
		return nil, err
	}
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}

func (c *FinClient) CreateAccount(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "CreateAccount", req)
}

func (c *FinClient) ListAccounts(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "ListAccounts", req)
}

func (c *FinClient) CreateJournalEntry(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "CreateJournalEntry", req)
}

func (c *FinClient) PostJournalEntry(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "PostJournalEntry", req)
}

func (c *FinClient) GetJournalEntry(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "GetJournalEntry", req)
}

func (c *FinClient) GetTrialBalance(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "GetTrialBalance", req)
}

func (c *FinClient) CheckBudget(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) {
	return c.invoke(ctx, "CheckBudget", req)
}
