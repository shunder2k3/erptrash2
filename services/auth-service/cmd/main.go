package main

import (
	"context"
	"fmt"
	"log"
	"os"
	"os/signal"
	"syscall"

	"erp/services/auth-service/internal/cache"
	"erp/services/auth-service/internal/config"
	"erp/services/auth-service/internal/repo"
	"erp/services/auth-service/internal/server"
	"erp/services/auth-service/internal/service"

	"github.com/jackc/pgx/v5/pgxpool"
)

func main() {
	cfg := config.Load()

	// --- PostgreSQL ---
	dsn := fmt.Sprintf("postgres://%s:%s@%s:%s/%s?search_path=auth,shared,public",
		cfg.DBUser, cfg.DBPassword, cfg.DBHost, cfg.DBPort, cfg.DBName)

	pool, err := pgxpool.New(context.Background(), dsn)
	if err != nil {
		log.Fatalf("connect db: %v", err)
	}
	defer pool.Close()
	log.Println("connected to PostgreSQL")

	// --- Redis ---
	redisCache, err := cache.NewRedisCache(cfg.RedisAddr, cfg.RedisPassword)
	if err != nil {
		log.Fatalf("connect redis: %v", err)
	}
	log.Println("connected to Redis")

	// --- Service + Server ---
	userRepo := repo.NewUserRepo(pool)
	authSvc := service.NewAuthService(userRepo, redisCache, cfg.JWTSecret)
	grpcServer := server.NewGRPCServer(authSvc)

	// --- Graceful shutdown ---
	go func() {
		if err := grpcServer.Start(cfg.GRPCPort); err != nil {
			log.Fatalf("grpc serve: %v", err)
		}
	}()

	quit := make(chan os.Signal, 1)
	signal.Notify(quit, syscall.SIGINT, syscall.SIGTERM)
	<-quit
	log.Println("shutting down auth-service...")
	grpcServer.Stop()
}
