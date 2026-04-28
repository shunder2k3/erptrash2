package grpcclient

import (
	"context"
	"encoding/json"
	"fmt"
	"time"

	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
)

// AuthClient calls auth-service via gRPC using JSON codec (matching the server's raw codec).
type AuthClient struct {
	conn *grpc.ClientConn
}

func NewAuthClient(addr string) (*AuthClient, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	conn, err := grpc.DialContext(ctx, addr,
		grpc.WithTransportCredentials(insecure.NewCredentials()),
		grpc.WithDefaultCallOptions(grpc.CallContentSubtype("json")),
	)
	if err != nil {
		return nil, fmt.Errorf("dial auth-service: %w", err)
	}
	return &AuthClient{conn: conn}, nil
}

func (c *AuthClient) Close() {
	c.conn.Close()
}

// --- Auth RPC wrappers ---

type LoginResult struct {
	AccessToken  string `json:"AccessToken"`
	RefreshToken string `json:"RefreshToken"`
	ExpiresAt    int64  `json:"ExpiresAt"`
	User         struct {
		ID       string `json:"ID"`
		OrgID    string `json:"OrgID"`
		Username string `json:"Username"`
		Email    string `json:"Email"`
		FullName string `json:"FullName"`
		IsActive bool   `json:"IsActive"`
	} `json:"User"`
}

type ValidateResult struct {
	Valid  bool     `json:"valid"`
	UserID string   `json:"user_id"`
	OrgID  string   `json:"org_id"`
	Roles  []string `json:"roles"`
}

type RegisterResult struct {
	ID       string `json:"ID"`
	OrgID    string `json:"OrgID"`
	Username string `json:"Username"`
	Email    string `json:"Email"`
	FullName string `json:"FullName"`
	IsActive bool   `json:"IsActive"`
}

func (c *AuthClient) Register(ctx context.Context, orgID, username, email, password, fullName string) (*RegisterResult, error) {
	req, _ := json.Marshal(map[string]string{
		"org_id": orgID, "username": username,
		"email": email, "password": password, "full_name": fullName,
	})
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.auth.AuthService/Register", req, &resp)
	if err != nil {
		return nil, err
	}
	var result RegisterResult
	json.Unmarshal(resp, &result)
	return &result, nil
}

func (c *AuthClient) Login(ctx context.Context, username, password string) (*LoginResult, error) {
	req, _ := json.Marshal(map[string]string{
		"username": username, "password": password,
	})
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.auth.AuthService/Login", req, &resp)
	if err != nil {
		return nil, err
	}
	var result LoginResult
	json.Unmarshal(resp, &result)
	return &result, nil
}

func (c *AuthClient) ValidateToken(ctx context.Context, token string) (*ValidateResult, error) {
	req, _ := json.Marshal(map[string]string{"token": token})
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.auth.AuthService/ValidateToken", req, &resp)
	if err != nil {
		return nil, err
	}
	var result ValidateResult
	json.Unmarshal(resp, &result)
	return &result, nil
}

func (c *AuthClient) RefreshToken(ctx context.Context, token string) (*LoginResult, error) {
	req, _ := json.Marshal(map[string]string{"token": token})
	var resp []byte
	err := c.conn.Invoke(ctx, "/erp.auth.AuthService/RefreshToken", req, &resp)
	if err != nil {
		return nil, err
	}
	var result LoginResult
	json.Unmarshal(resp, &result)
	return &result, nil
}

func (c *AuthClient) Logout(ctx context.Context, token string) error {
	req, _ := json.Marshal(map[string]string{"token": token})
	var resp []byte
	return c.conn.Invoke(ctx, "/erp.auth.AuthService/Logout", req, &resp)
}
