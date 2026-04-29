FROM golang:1.22-alpine AS builder
WORKDIR /app
ENV GOFLAGS="-mod=mod"
COPY services/report-service/go.mod services/report-service/go.sum* ./
RUN go mod download || true
COPY services/report-service/ .
RUN go mod tidy && CGO_ENABLED=0 go build -o /report-service ./cmd/main.go

FROM alpine:3.19
RUN apk --no-cache add ca-certificates
COPY --from=builder /report-service /report-service
EXPOSE 50060
ENTRYPOINT ["/report-service"]
