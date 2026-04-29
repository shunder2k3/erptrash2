FROM golang:1.22-alpine AS builder
WORKDIR /app
ENV GOFLAGS="-mod=mod"
COPY services/auth-service/go.mod services/auth-service/go.sum* ./
RUN go mod download || true
COPY services/auth-service/ .
RUN go mod tidy && CGO_ENABLED=0 go build -o /auth-service ./cmd/main.go

FROM alpine:3.19
RUN apk --no-cache add ca-certificates
COPY --from=builder /auth-service /auth-service
EXPOSE 50051
CMD ["/auth-service"]
