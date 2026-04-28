package cache

import (
	"context"
	"encoding/json"
	"fmt"
	"time"

	"github.com/redis/go-redis/v9"
)

type RedisCache struct {
	client *redis.Client
}

func NewRedisCache(addr, password string) (*RedisCache, error) {
	client := redis.NewClient(&redis.Options{
		Addr:     addr,
		Password: password,
		DB:       0,
	})
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	if err := client.Ping(ctx).Err(); err != nil {
		return nil, fmt.Errorf("redis ping: %w", err)
	}
	return &RedisCache{client: client}, nil
}

// --- Session ---

func (c *RedisCache) SetSession(ctx context.Context, sessionID, userID, orgID string, roles []string, ttl time.Duration) error {
	data := map[string]interface{}{
		"user_id": userID,
		"org_id":  orgID,
		"roles":   mustJSON(roles),
	}
	pipe := c.client.Pipeline()
	pipe.HSet(ctx, "session:"+sessionID, data)
	pipe.Expire(ctx, "session:"+sessionID, ttl)
	pipe.SAdd(ctx, "user:tokens:"+userID, sessionID)
	_, err := pipe.Exec(ctx)
	return err
}

func (c *RedisCache) GetSession(ctx context.Context, sessionID string) (userID, orgID string, roles []string, err error) {
	res, err := c.client.HGetAll(ctx, "session:"+sessionID).Result()
	if err != nil || len(res) == 0 {
		return "", "", nil, fmt.Errorf("session not found")
	}
	_ = json.Unmarshal([]byte(res["roles"]), &roles)
	return res["user_id"], res["org_id"], roles, nil
}

func (c *RedisCache) DeleteSession(ctx context.Context, sessionID, userID string) error {
	pipe := c.client.Pipeline()
	pipe.Del(ctx, "session:"+sessionID)
	pipe.SRem(ctx, "user:tokens:"+userID, sessionID)
	_, err := pipe.Exec(ctx)
	return err
}

// --- Permission cache ---

type PermEntry struct {
	Module   string `json:"module"`
	Resource string `json:"resource"`
	Action   string `json:"action"`
	Scope    string `json:"scope"`
}

func (c *RedisCache) SetPermissions(ctx context.Context, userID string, perms []PermEntry) error {
	data, _ := json.Marshal(perms)
	return c.client.Set(ctx, "perm:"+userID, data, 5*time.Minute).Err()
}

func (c *RedisCache) GetPermissions(ctx context.Context, userID string) ([]PermEntry, error) {
	data, err := c.client.Get(ctx, "perm:"+userID).Bytes()
	if err != nil {
		return nil, err
	}
	var perms []PermEntry
	err = json.Unmarshal(data, &perms)
	return perms, err
}

// --- Failed login tracking ---

func (c *RedisCache) IncrFailedLogin(ctx context.Context, userID string) (int64, error) {
	key := "user:failed:" + userID
	count, err := c.client.Incr(ctx, key).Result()
	if err != nil {
		return 0, err
	}
	c.client.Expire(ctx, key, 30*time.Minute)
	return count, nil
}

func (c *RedisCache) ResetFailedLogin(ctx context.Context, userID string) {
	c.client.Del(ctx, "user:failed:"+userID)
}

func (c *RedisCache) LockUser(ctx context.Context, userID string, duration time.Duration) {
	c.client.Set(ctx, "user:locked:"+userID, "1", duration)
}

func (c *RedisCache) IsUserLocked(ctx context.Context, userID string) bool {
	val, _ := c.client.Get(ctx, "user:locked:"+userID).Result()
	return val == "1"
}

// --- Rate limiting ---

func (c *RedisCache) CheckRateLimit(ctx context.Context, userID string, limit int64) (bool, error) {
	key := "rl:api:" + userID
	count, err := c.client.Incr(ctx, key).Result()
	if err != nil {
		return false, err
	}
	if count == 1 {
		c.client.Expire(ctx, key, time.Minute)
	}
	return count <= limit, nil
}

func mustJSON(v interface{}) string {
	b, _ := json.Marshal(v)
	return string(b)
}
