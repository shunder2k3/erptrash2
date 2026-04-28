FROM golang:1.22-alpine AS builder
WORKDIR /app
COPY services/api-gateway/go.mod services/api-gateway/go.sum* ./
RUN go mod download
COPY services/api-gateway/ .
RUN CGO_ENABLED=0 go build -o /api-gateway ./cmd/main.go

FROM alpine:3.19
RUN apk --no-cache add ca-certificates
COPY --from=builder /api-gateway /api-gateway
EXPOSE 8080
CMD ["/api-gateway"]
