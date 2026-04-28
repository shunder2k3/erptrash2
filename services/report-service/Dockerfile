FROM golang:1.22-alpine AS builder
WORKDIR /app
COPY services/report-service/ .
RUN go mod download && CGO_ENABLED=0 go build -o /report-service ./cmd/main.go

FROM alpine:3.19
COPY --from=builder /report-service /report-service
EXPOSE 50060
ENTRYPOINT ["/report-service"]
