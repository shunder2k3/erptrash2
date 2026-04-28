FROM golang:1.22-alpine AS builder
WORKDIR /app
COPY services/wms-service/go.mod services/wms-service/go.sum* ./
RUN go mod download
COPY services/wms-service/ .
RUN CGO_ENABLED=0 go build -o /wms-service ./cmd/main.go

FROM alpine:3.19
RUN apk --no-cache add ca-certificates
COPY --from=builder /wms-service /wms-service
EXPOSE 50054
CMD ["/wms-service"]
