package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"
	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

type NotifClient struct{ conn *grpc.ClientConn }

func NewNotifClient(addr string) (*NotifClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")))
	if err != nil { return nil, fmt.Errorf("dial notif-service: %w", err) }
	return &NotifClient{conn: conn}, nil
}
func (c *NotifClient) Close() { c.conn.Close() }
func (c *NotifClient) invoke(ctx context.Context, method string, req interface{}) (map[string]interface{}, error) {
	reqBytes, _ := json.Marshal(req)
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.notif.NotifService/"+method, reqBytes, &resp)
	if err != nil { return nil, err }
	var result map[string]interface{}
	json.Unmarshal(resp, &result)
	return result, nil
}
func (c *NotifClient) Send(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "Send", req) }
func (c *NotifClient) List(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "List", req) }
func (c *NotifClient) UnreadCount(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "UnreadCount", req) }
func (c *NotifClient) MarkRead(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error) { return c.invoke(ctx, "MarkRead", req) }
