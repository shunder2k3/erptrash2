package main

import (
	"context"
	"fmt"
	"log"
	"os"
	"os/signal"
	"syscall"

	"erp/services/report-service/internal/config"
	"erp/services/report-service/internal/repo"
	"erp/services/report-service/internal/server"
	"erp/services/report-service/internal/service"

	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/redis/go-redis/v9"
)

func main() {
	cfg := config.Load()

	dsn := fmt.Sprintf("postgres://%s:%s@%s:%s/%s?search_path=shared,crm,scm,wms,mfg,hrm,pm,fin,public",
		cfg.DBUser, cfg.DBPassword, cfg.DBHost, cfg.DBPort, cfg.DBName)

	pool, err := pgxpool.New(context.Background(), dsn)
	if err != nil {
		log.Fatalf("connect db: %v", err)
	}
	defer pool.Close()
	log.Println("connected to PostgreSQL")

	rdb := redis.NewClient(&redis.Options{
		Addr:     cfg.RedisAddr,
		Password: cfg.RedisPassword,
	})
	if err := rdb.Ping(context.Background()).Err(); err != nil {
		log.Fatalf("connect redis: %v", err)
	}
	log.Println("connected to Redis")

	reportRepo := repo.NewReportRepo(pool)
	reportSvc := service.NewReportService(reportRepo, rdb)
	grpcServer := server.NewGRPCServer(reportSvc)

	go func() {
		if err := grpcServer.Start(cfg.GRPCPort); err != nil {
			log.Fatalf("grpc serve: %v", err)
		}
	}()

	quit := make(chan os.Signal, 1)
	signal.Notify(quit, syscall.SIGINT, syscall.SIGTERM)
	<-quit
	log.Println("shutting down report-service...")
	grpcServer.Stop()
}
