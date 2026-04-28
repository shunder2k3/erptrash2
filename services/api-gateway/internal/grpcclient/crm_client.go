package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"
	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

type CRMClient struct{ conn *grpc.ClientConn }

func NewCRMClient(addr string) (*CRMClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")))
	if err != nil { return nil, fmt.Errorf("dial crm-service: %w", err) }
	return &CRMClient{conn: conn}, nil
}
func (c *CRMClient) Close() { c.conn.Close() }
func (c *CRMClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.crm.CRMService/"+method, reqBytes, &resp)
	if err != nil { return nil, err }
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}
func (c *CRMClient) CreateCustomer(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateCustomer", req) }
func (c *CRMClient) GetCustomer(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetCustomer", req) }
func (c *CRMClient) ListCustomers(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ListCustomers", req) }
func (c *CRMClient) CreditCheck(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreditCheck", req) }
func (c *CRMClient) CreateLead(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateLead", req) }
func (c *CRMClient) GetLead(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetLead", req) }
func (c *CRMClient) ListLeads(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ListLeads", req) }
func (c *CRMClient) CreateSO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateSO", req) }
func (c *CRMClient) GetSO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetSO", req) }
func (c *CRMClient) ListSOs(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ListSOs", req) }
func (c *CRMClient) ApproveSO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ApproveSO", req) }
func (c *CRMClient) CreateDO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateDO", req) }
func (c *CRMClient) GetDO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetDO", req) }
func (c *CRMClient) ShipDO(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ShipDO", req) }
func (c *CRMClient) ConfirmDelivery(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "ConfirmDelivery", req) }
func (c *CRMClient) CreateInvoice(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "CreateInvoice", req) }
func (c *CRMClient) GetInvoice(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "GetInvoice", req) }
func (c *CRMClient) RecordPayment(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "RecordPayment", req) }
