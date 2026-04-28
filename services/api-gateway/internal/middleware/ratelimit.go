package middleware

import (
	"net/http"
	"sync"
	"time"
)

// RateLimit implements a simple in-memory per-IP rate limiter.
// In production, use Redis-based rate limiting for multi-instance support.
type rateLimiter struct {
	mu       sync.Mutex
	counters map[string]*counter
	limit    int
	window   time.Duration
}

type counter struct {
	count    int
	resetAt  time.Time
}

func RateLimit(requestsPerMinute int) func(http.Handler) http.Handler {
	rl := &rateLimiter{
		counters: make(map[string]*counter),
		limit:    requestsPerMinute,
		window:   time.Minute,
	}

	// Cleanup goroutine
	go func() {
		for {
			time.Sleep(time.Minute)
			rl.mu.Lock()
			now := time.Now()
			for k, v := range rl.counters {
				if now.After(v.resetAt) {
					delete(rl.counters, k)
				}
			}
			rl.mu.Unlock()
		}
	}()

	return func(next http.Handler) http.Handler {
		return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			ip := r.RemoteAddr

			rl.mu.Lock()
			c, exists := rl.counters[ip]
			now := time.Now()
			if !exists || now.After(c.resetAt) {
				rl.counters[ip] = &counter{count: 1, resetAt: now.Add(rl.window)}
				rl.mu.Unlock()
				next.ServeHTTP(w, r)
				return
			}
			c.count++
			if c.count > rl.limit {
				rl.mu.Unlock()
				http.Error(w, `{"error":"rate limit exceeded"}`, http.StatusTooManyRequests)
				return
			}
			rl.mu.Unlock()
			next.ServeHTTP(w, r)
		})
	}
}
