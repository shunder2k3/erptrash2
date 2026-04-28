package config

import "os"

type Config struct {
	HTTPPort       string
	AuthGRPCAddr   string
	WMSGRPCAddr    string
	SCMGRPCAddr    string
	FinGRPCAddr    string
	CRMGRPCAddr    string
	HRMGRPCAddr    string
	MFGGRPCAddr    string
	PMGRPCAddr     string
	NotifGRPCAddr  string
	ReportGRPCAddr string
	RedisAddr      string
	RedisPassword  string
}

func Load() *Config {
	return &Config{
		HTTPPort:       getEnv("HTTP_PORT", "8080"),
		AuthGRPCAddr:   getEnv("AUTH_GRPC_ADDR", "localhost:50051"),
		WMSGRPCAddr:    getEnv("WMS_GRPC_ADDR", "localhost:50054"),
		SCMGRPCAddr:    getEnv("SCM_GRPC_ADDR", "localhost:50053"),
		FinGRPCAddr:    getEnv("FIN_GRPC_ADDR", "localhost:50052"),
		CRMGRPCAddr:    getEnv("CRM_GRPC_ADDR", "localhost:50055"),
		HRMGRPCAddr:    getEnv("HRM_GRPC_ADDR", "localhost:50056"),
		MFGGRPCAddr:    getEnv("MFG_GRPC_ADDR", "localhost:50057"),
		PMGRPCAddr:     getEnv("PM_GRPC_ADDR", "localhost:50058"),
		NotifGRPCAddr:  getEnv("NOTIF_GRPC_ADDR", "localhost:50059"),
		ReportGRPCAddr: getEnv("REPORT_GRPC_ADDR", "localhost:50060"),
		RedisAddr:      getEnv("REDIS_ADDR", "localhost:6379"),
		RedisPassword:  getEnv("REDIS_PASSWORD", "redis_secret_2026"),
	}
}

func getEnv(key, fallback string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return fallback
}
