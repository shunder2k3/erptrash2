FROM golang:1.22-alpine AS builder
WORKDIR /app
COPY services/notification-service/ .
RUN go mod download && CGO_ENABLED=0 go build -o /notif-service ./cmd/main.go

FROM alpine:3.19
COPY --from=builder /notif-service /notif-service
EXPOSE 50059
ENTRYPOINT ["/notif-service"]
