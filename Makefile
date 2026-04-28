.PHONY: proto up down logs build clean

# ─── Proto generation (requires protoc + protoc-gen-go + protoc-gen-go-grpc) ───
proto:
	protoc --proto_path=proto \
		--go_out=gen --go_opt=paths=source_relative \
		--go-grpc_out=gen --go-grpc_opt=paths=source_relative \
		proto/*.proto

# ─── Docker ───
build:
	docker compose build

up:
	docker compose up -d

up-logs:
	docker compose up

down:
	docker compose down

logs:
	docker compose logs -f

logs-auth:
	docker compose logs -f auth-service

logs-gw:
	docker compose logs -f api-gateway

logs-fin:
	docker compose logs -f fin-service

logs-wms:
	docker compose logs -f wms-service

logs-scm:
	docker compose logs -f scm-service

# ─── Database ───
db-reset:
	docker compose down -v
	docker compose up -d postgres redis
	@echo "Waiting for postgres..."
	@timeout /t 5 /nobreak > nul 2>&1 || sleep 5
	docker compose up -d

# ─── Development (local without Docker) ───
dev-auth:
	cd services/auth-service && go run ./cmd/main.go

dev-gw:
	cd services/api-gateway && go run ./cmd/main.go

dev-wms:
	cd services/wms-service && go run ./cmd/main.go

dev-scm:
	cd services/scm-service && mvn spring-boot:run

dev-fin:
	cd services/fin-service && mvn spring-boot:run

# ─── Tidy dependencies ───
tidy:
	cd services/auth-service && go mod tidy
	cd services/api-gateway && go mod tidy
	cd services/wms-service && go mod tidy

# ─── Clean ───
clean:
	docker compose down -v --remove-orphans
