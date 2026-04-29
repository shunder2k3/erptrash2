FROM golang:1.22-alpine AS builder
WORKDIR /app
ENV GOFLAGS="-mod=mod"
COPY services/notification-service/go.mod services/notification-service/go.sum* ./
RUN go mod download || true
COPY services/notification-service/ .
RUN go mod tidy && CGO_ENABLED=0 go build -o /notif-service ./cmd/main.go

FROM alpine:3.19
RUN apk --no-cache add ca-certificates
COPY --from=builder /notif-service /notif-service
EXPOSE 50059
ENTRYPOINT ["/notif-service"]
