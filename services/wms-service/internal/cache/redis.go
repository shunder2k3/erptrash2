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

// --- Stock Balance Cache ---

type StockCacheEntry struct {
	QtyOnHand  float64 `json:"qty_on_hand"`
	QtyReserved float64 `json:"qty_reserved"`
	AvgCost    float64 `json:"avg_cost"`
}

func stockKey(warehouseID, itemID string) string {
	return fmt.Sprintf("stock:%s:%s", warehouseID, itemID)
}

func (c *RedisCache) GetStockCache(ctx context.Context, warehouseID, itemID string) (*StockCacheEntry, error) {
	data, err := c.client.Get(ctx, stockKey(warehouseID, itemID)).Bytes()
	if err != nil {
		return nil, err
	}
	var entry StockCacheEntry
	if err := json.Unmarshal(data, &entry); err != nil {
		return nil, err
	}
	return &entry, nil
}

func (c *RedisCache) SetStockCache(ctx context.Context, warehouseID, itemID string, entry *StockCacheEntry) error {
	data, _ := json.Marshal(entry)
	return c.client.Set(ctx, stockKey(warehouseID, itemID), data, 0).Err() // no TTL
}

func (c *RedisCache) InvalidateStockCache(ctx context.Context, warehouseID, itemID string) {
	c.client.Del(ctx, stockKey(warehouseID, itemID))
}

// --- Reserve Lock (distributed lock) ---

func lockKey(itemID, warehouseID string) string {
	return fmt.Sprintf("stock:lock:%s:%s", itemID, warehouseID)
}

func (c *RedisCache) AcquireReserveLock(ctx context.Context, itemID, warehouseID string) (bool, error) {
	ok, err := c.client.SetNX(ctx, lockKey(itemID, warehouseID), "1", 30*time.Second).Result()
	return ok, err
}

func (c *RedisCache) ReleaseLock(ctx context.Context, itemID, warehouseID string) {
	c.client.Del(ctx, lockKey(itemID, warehouseID))
}

// --- Doc Number Sequence ---

func (c *RedisCache) NextSequence(ctx context.Context, orgID, docType string) (int64, error) {
	key := fmt.Sprintf("seq:%s:%s", orgID, docType)
	return c.client.Incr(ctx, key).Result()
}
