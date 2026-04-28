# Thiết Kế Hệ Thống ERP

## 1. Phân Chia Service

| Service | Ngôn ngữ | Lý do | DB Schema |
|---|---|---|---|
| **api-gateway** | Go | Routing, auth, rate-limit — Go xử lý concurrent tốt | — |
| **auth-service** | Go | Stateless JWT, session Redis — cần throughput cao | `auth` |
| **fin-service** | Java | Logic kế toán phức tạp, cần transaction ACID mạnh | `fin` |
| **scm-service** | Java | Workflow mua hàng, 3-way matching, approval phức tạp | `scm` |
| **wms-service** | Go | Stock real-time, concurrent read/write cao | `wms` |
| **crm-service** | Java | Pipeline, pricing rules, commission phức tạp | `crm` |
| **mfg-service** | Java | BOM, MRP, QC — logic tính toán nặng | `mfg` |
| **hrm-service** | Java | Payroll, thuế, BHXH — quy tắc nghiệp vụ VN phức tạp | `hrm` |
| **pm-service** | Java | Timesheet, billing, budget control | `pm` |
| **notification-service** | Go | Push notification, email/SMS — I/O bound | `notif` |
| **report-service** | Go | Aggregate data, cache dashboard — read-heavy | — (read replica) |

> [!IMPORTANT]
> **Nguyên tắc phân ngôn ngữ:**
> - **Java (Spring Boot)**: Module có business logic phức tạp, cần ORM mạnh, transaction dài
> - **Go**: Module cần throughput cao, latency thấp, I/O intensive

---

## 2. Kiến Trúc Tổng Quan

```
┌─────────────────────────────────────────────────────────────────┐
│                        CLIENTS (Web/Mobile)                      │
└──────────────────────────┬──────────────────────────────────────┘
                           │ HTTPS/REST
                           ▼
┌──────────────────────────────────────────────────────────────────┐
│                    api-gateway (Go)                               │
│         JWT verify · Route · Rate-limit · Load balance           │
└────┬────────┬────────┬────────┬────────┬────────┬───────────────┘
     │ gRPC   │ gRPC   │ gRPC   │ gRPC   │ gRPC   │ gRPC
     ▼        ▼        ▼        ▼        ▼        ▼
┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐
│ AUTH │ │ FIN  │ │ SCM  │ │ WMS  │ │ CRM  │ │ HRM  │ ...
│ (Go) │ │(Java)│ │(Java)│ │ (Go) │ │(Java)│ │(Java)│
└──┬───┘ └──┬───┘ └──┬───┘ └──┬───┘ └──┬───┘ └──┬───┘
   │        │        │        │        │        │
   │   gRPC giữa các service (service-to-service)
   │        │        │        │        │        │
   ▼        ▼        ▼        ▼        ▼        ▼
┌──────────────────────────────────────────────────────────────────┐
│                     PostgreSQL (1 instance)                       │
│    schema: auth | fin | scm | wms | crm | mfg | hrm | pm        │
└──────────────────────────────────────────────────────────────────┘
┌──────────────────────────────────────────────────────────────────┐
│                     Redis (1 instance)                            │
│    session · perm-cache · stock-cache · seq · rate-limit         │
└──────────────────────────────────────────────────────────────────┘
```

---

## 3. gRPC Service Definitions

### 3.1 Cấu trúc Proto

```
proto/
├── common.proto          # Shared types: UUID, Money, Pagination, Status
├── auth.proto            # Login, ValidateToken, GetPermissions
├── fin.proto             # CreateJournalEntry, PostJE, GetTrialBalance
├── scm.proto             # CreatePR, CreatePO, MatchInvoice, EvalVendor
├── wms.proto             # StockIn, StockOut, ReserveStock, GetBalance
├── crm.proto             # CreateSO, CreditCheck, CreateInvoice, CalcCommission
├── mfg.proto             # CreateMO, RunMRP, ReportQC, CalcProductionCost
├── hrm.proto             # RunPayroll, RequestLeave, RecordAttendance
├── pm.proto              # LogTimesheet, CreateProject, BillMilestone
├── notification.proto    # SendNotification, GetUnread
└── approval.proto        # RequestApproval, Approve, Reject, Escalate
```

### 3.2 Ví dụ Proto chính

```protobuf
// common.proto
syntax = "proto3";
package erp.common;

message UUID { string value = 1; }
message Money { int64 amount = 1; string currency = 2; } // amount in minor units
message Pagination { int32 page = 1; int32 size = 2; }
message Empty {}

// wms.proto - ví dụ service có throughput cao
syntax = "proto3";
package erp.wms;
import "common.proto";

service WMSService {
  rpc StockIn(StockInRequest) returns (StockMoveResponse);
  rpc StockOut(StockOutRequest) returns (StockMoveResponse);
  rpc ReserveStock(ReserveRequest) returns (ReserveResponse);
  rpc ReleaseReserve(ReleaseRequest) returns (common.Empty);
  rpc GetBalance(BalanceQuery) returns (BalanceResponse);
  rpc AdjustStock(AdjustRequest) returns (StockMoveResponse);
}

message StockInRequest {
  string warehouse_id = 1;
  string item_id = 2;
  int64 qty = 3;           // x1000 for 3 decimal places
  string lot_id = 4;
  string source_module = 5; // SCM, MFG, CRM
  string source_doc_id = 6;
  int64 unit_cost = 7;
}

// fin.proto - ví dụ service có logic phức tạp
service FinanceService {
  rpc CreateJournalEntry(JournalEntryRequest) returns (JournalEntryResponse);
  rpc PostJournalEntry(PostJERequest) returns (JournalEntryResponse);
  rpc ReverseJournalEntry(ReverseJERequest) returns (JournalEntryResponse);
  rpc GetTrialBalance(TrialBalanceQuery) returns (TrialBalanceResponse);
  rpc CheckBudget(BudgetCheckRequest) returns (BudgetCheckResponse);
}

// approval.proto - workflow engine dùng chung
service ApprovalService {
  rpc Submit(SubmitApprovalRequest) returns (ApprovalResponse);
  rpc Act(ApprovalActionRequest) returns (ApprovalResponse);
  rpc GetPending(PendingQuery) returns (PendingListResponse);
}
```

### 3.3 Service-to-Service gRPC Calls

```
Luồng gọi chính giữa các service:

CRM → WMS.ReserveStock()         # Khi tạo SO, reserve hàng
CRM → FIN.CreateJournalEntry()   # Khi tạo Sales Invoice → ghi AR
SCM → WMS.StockIn()              # Khi GRN posted → nhập kho
SCM → FIN.CreateJournalEntry()   # Khi Vendor Invoice matched → ghi AP
MFG → WMS.StockOut()             # Xuất NVL cho sản xuất
MFG → WMS.StockIn()              # Nhập thành phẩm
MFG → SCM.CreatePR()             # MRP thiếu NVL → tạo PR
HRM → FIN.CreateJournalEntry()   # Payroll → ghi bút toán lương
FIN → Notification.Send()        # Cảnh báo ngân sách, overdue
All  → Approval.Submit()         # Gửi yêu cầu phê duyệt
```

---

## 4. Workflow Chi Tiết

### 4.1 Order-to-Cash (O2C)

```mermaid
sequenceDiagram
    participant Client
    participant GW as Gateway (Go)
    participant CRM as CRM (Java)
    participant WMS as WMS (Go)
    participant FIN as FIN (Java)
    participant NOTIF as Notification (Go)

    Client->>GW: POST /sales-orders
    GW->>CRM: gRPC CreateSalesOrder()
    CRM->>CRM: Credit check (DB query customers)
    CRM->>WMS: gRPC ReserveStock(items)
    WMS->>WMS: Redis lock → update stock_balances
    WMS-->>CRM: ReserveResponse(ok)
    CRM-->>GW: SO created

    Note over CRM: SO Approved → tạo Delivery Order

    CRM->>WMS: gRPC StockOut(DO items)
    WMS->>WMS: Deduct stock, update Redis cache
    WMS-->>CRM: StockMoveResponse

    CRM->>FIN: gRPC CreateJournalEntry(AR entry)
    FIN->>FIN: Validate period open, balanced
    FIN-->>CRM: JE posted

    FIN->>NOTIF: gRPC Send(invoice to customer)
```

### 4.2 Procure-to-Pay (P2P)

```mermaid
sequenceDiagram
    participant SCM as SCM (Java)
    participant APR as Approval (Java)
    participant WMS as WMS (Go)
    participant FIN as FIN (Java)

    Note over WMS: Stock < reorder_point detected

    WMS->>SCM: gRPC AutoCreatePR(item, qty)
    SCM->>APR: gRPC Submit(PR, amount)
    APR->>APR: Match workflow → route to approver
    APR-->>SCM: Approved

    SCM->>SCM: Create PO from PR
    SCM->>APR: gRPC Submit(PO, amount)
    APR-->>SCM: Approved

    Note over SCM: Vendor ships goods

    SCM->>WMS: gRPC StockIn(GRN items)
    WMS-->>SCM: StockMoveResponse

    SCM->>SCM: 3-way match (PO + GRN + Invoice)
    SCM->>FIN: gRPC CreateJournalEntry(AP entry)
    FIN-->>SCM: JE posted

    SCM->>APR: gRPC Submit(Payment, amount)
    APR-->>SCM: CFO Approved
    SCM->>FIN: gRPC PostPayment()
```

### 4.3 Hire-to-Retire (H2R)

```mermaid
sequenceDiagram
    participant HRM as HRM (Java)
    participant AUTH as Auth (Go)
    participant FIN as FIN (Java)

    HRM->>HRM: Onboard employee
    HRM->>AUTH: gRPC CreateUser(emp data, default roles)
    AUTH-->>HRM: User created

    Note over HRM: Monthly payroll cycle

    HRM->>HRM: Collect attendance + leave
    HRM->>HRM: Calculate gross/deductions/net
    HRM->>FIN: gRPC CreateJournalEntry(salary JE)
    FIN->>FIN: Post salary journal
    FIN-->>HRM: JE posted
```

---

## 5. Docker Compose

```yaml
# docker-compose.yml
services:
  # --- Infrastructure ---
  postgres:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: erp
      POSTGRES_USER: erp_admin
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    volumes:
      - pg_data:/var/lib/postgresql/data
      - ./db/init.sql:/docker-entrypoint-initdb.d/01_schema.sql
    ports: ["5432:5432"]

  redis:
    image: redis:7-alpine
    command: redis-server --requirepass ${REDIS_PASSWORD} --maxmemory 512mb
    volumes:
      - redis_data:/data
    ports: ["6379:6379"]

  # --- Go Services ---
  api-gateway:
    build: ./services/api-gateway
    ports: ["8080:8080"]
    environment:
      AUTH_GRPC: auth-service:50051
      FIN_GRPC: fin-service:50052
      SCM_GRPC: scm-service:50053
      WMS_GRPC: wms-service:50054
      CRM_GRPC: crm-service:50055
      HRM_GRPC: hrm-service:50056
      MFG_GRPC: mfg-service:50057
      PM_GRPC: pm-service:50058
      REDIS_URL: redis://redis:6379
    depends_on: [redis]

  auth-service:
    build: ./services/auth-service
    environment:
      DB_URL: postgres://erp_admin:${DB_PASSWORD}@postgres:5432/erp?search_path=auth
      REDIS_URL: redis://redis:6379
      JWT_SECRET: ${JWT_SECRET}
    depends_on: [postgres, redis]

  wms-service:
    build: ./services/wms-service
    environment:
      DB_URL: postgres://erp_admin:${DB_PASSWORD}@postgres:5432/erp?search_path=wms
      REDIS_URL: redis://redis:6379
    depends_on: [postgres, redis]

  notification-service:
    build: ./services/notification-service
    environment:
      DB_URL: postgres://erp_admin:${DB_PASSWORD}@postgres:5432/erp?search_path=notif
      REDIS_URL: redis://redis:6379

  report-service:
    build: ./services/report-service
    environment:
      DB_URL: postgres://erp_admin:${DB_PASSWORD}@postgres:5432/erp
      REDIS_URL: redis://redis:6379

  # --- Java Services ---
  fin-service:
    build: ./services/fin-service
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/erp?currentSchema=fin
      REDIS_HOST: redis
    depends_on: [postgres, redis]

  scm-service:
    build: ./services/scm-service
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/erp?currentSchema=scm
      REDIS_HOST: redis
      WMS_GRPC: wms-service:50054
      FIN_GRPC: fin-service:50052
    depends_on: [postgres, redis]

  crm-service:
    build: ./services/crm-service
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/erp?currentSchema=crm
      REDIS_HOST: redis
      WMS_GRPC: wms-service:50054
      FIN_GRPC: fin-service:50052
    depends_on: [postgres, redis]

  mfg-service:
    build: ./services/mfg-service
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/erp?currentSchema=mfg
      REDIS_HOST: redis
      WMS_GRPC: wms-service:50054
      SCM_GRPC: scm-service:50053
      FIN_GRPC: fin-service:50052
    depends_on: [postgres, redis]

  hrm-service:
    build: ./services/hrm-service
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/erp?currentSchema=hrm
      REDIS_HOST: redis
      FIN_GRPC: fin-service:50052
      AUTH_GRPC: auth-service:50051
    depends_on: [postgres, redis]

  pm-service:
    build: ./services/pm-service
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/erp?currentSchema=pm
      REDIS_HOST: redis
      FIN_GRPC: fin-service:50052
      CRM_GRPC: crm-service:50055
    depends_on: [postgres, redis]

volumes:
  pg_data:
  redis_data:
```

---

## 6. Cấu Trúc Thư Mục Dự Án

```
erp/
├── proto/                          # Shared protobuf definitions
│   ├── common.proto
│   ├── auth.proto
│   ├── fin.proto
│   ├── scm.proto
│   ├── wms.proto
│   ├── crm.proto
│   ├── mfg.proto
│   ├── hrm.proto
│   ├── pm.proto
│   ├── approval.proto
│   └── notification.proto
│
├── services/
│   ├── api-gateway/                # Go
│   │   ├── cmd/main.go
│   │   ├── internal/
│   │   │   ├── middleware/         # auth, ratelimit, logging
│   │   │   ├── handler/           # REST → gRPC routing
│   │   │   └── config/
│   │   ├── Dockerfile
│   │   └── go.mod
│   │
│   ├── auth-service/               # Go
│   │   ├── cmd/main.go
│   │   ├── internal/
│   │   │   ├── server/            # gRPC server impl
│   │   │   ├── service/           # business logic
│   │   │   ├── repo/              # PostgreSQL queries
│   │   │   └── cache/             # Redis session/perm
│   │   ├── Dockerfile
│   │   └── go.mod
│   │
│   ├── wms-service/                # Go
│   │   ├── cmd/main.go
│   │   ├── internal/
│   │   │   ├── server/
│   │   │   ├── service/
│   │   │   ├── repo/
│   │   │   └── cache/             # Redis stock cache
│   │   ├── Dockerfile
│   │   └── go.mod
│   │
│   ├── fin-service/                # Java Spring Boot
│   │   ├── src/main/java/com/erp/fin/
│   │   │   ├── grpc/              # gRPC server impl
│   │   │   ├── service/           # JournalEntry, Budget, AP/AR
│   │   │   ├── repository/        # JPA repositories
│   │   │   ├── domain/            # Entity classes
│   │   │   └── config/
│   │   ├── src/main/resources/application.yml
│   │   ├── Dockerfile
│   │   └── pom.xml
│   │
│   ├── scm-service/                # Java (same structure as fin)
│   ├── crm-service/                # Java
│   ├── mfg-service/                # Java
│   ├── hrm-service/                # Java
│   ├── pm-service/                 # Java
│   ├── notification-service/       # Go
│   └── report-service/             # Go
│
├── db/
│   ├── init.sql                    # Create schemas + base tables
│   └── migrations/                 # Flyway/golang-migrate files
│
├── docker-compose.yml
├── .env
└── Makefile
```

---

## 7. PostgreSQL Strategy

**1 database, nhiều schema** — đơn giản, cho phép cross-schema JOIN khi cần:

```sql
CREATE SCHEMA auth;   -- users, roles, permissions, delegations
CREATE SCHEMA fin;    -- chart_of_accounts, journal_entries, budgets
CREATE SCHEMA scm;    -- purchase_requisitions, purchase_orders, goods_receipts, vendor_invoices
CREATE SCHEMA wms;    -- warehouses, stock_balances, stock_moves, stock_lots
CREATE SCHEMA crm;    -- customers, sales_orders, delivery_orders, sales_invoices, leads
CREATE SCHEMA mfg;    -- bill_of_materials, production_orders, qc_inspections, work_centers
CREATE SCHEMA hrm;    -- employees, payroll_runs, payslips, attendance, leave_requests
CREATE SCHEMA pm;     -- projects, tasks, timesheets
CREATE SCHEMA notif;  -- notifications
CREATE SCHEMA shared; -- organizations, fiscal_years, currencies, exchange_rates, items, uoms

-- Shared tables nằm trong schema "shared", mọi service đều read được
-- Mỗi service chỉ WRITE vào schema của mình
```

**Shared tables** (schema `shared`): `organizations`, `fiscal_years`, `fiscal_periods`, `currencies`, `exchange_rates`, `items`, `uoms`, `item_categories`, `number_sequences`

---

## 8. Redis Usage

| Key Pattern | Type | Service | TTL | Mục đích |
|---|---|---|---|---|
| `session:{id}` | HASH | auth | 1800s | JWT session data |
| `perm:{user_id}` | JSON | auth | 300s | Permission cache |
| `user:failed:{id}` | INCR | auth | 1800s | Login fail count |
| `stock:{wh}:{item}` | HASH | wms | none | Stock balance cache |
| `stock:lock:{item}:{wh}` | STRING | wms | 30s | Reserve lock |
| `seq:{org}:{doc}` | INCR | all | none | Doc number sequence |
| `approval:pending:{user}` | ZSET | approval | none | Pending approvals |
| `rl:api:{user}` | INCR | gateway | 60s | Rate limit |
| `rpt:dashboard:{role}:{org}` | JSON | report | 900s | Dashboard cache |
| `fx:{from}:{to}:{date}` | STRING | fin | 86400s | Exchange rate cache |
| `lock:payroll:{org}:{period}` | STRING | hrm | 600s | Distributed lock |
| `notif:unread:{user}` | INCR | notif | none | Unread badge count |

---

## 9. gRPC Communication Map

```
                    ┌──────────┐
           ┌───────│ GATEWAY  │───────┐
           │       └──────────┘       │
           │ REST→gRPC          REST→gRPC
           ▼                          ▼
      ┌─────────┐              ┌──────────┐
      │  AUTH    │              │  NOTIF   │
      └─────────┘              └──────────┘
                                    ▲
           ┌────────────────────────┤ (all services call)
           │                        │
     ┌─────┴───┐  ──gRPC──→  ┌─────┴───┐
     │   SCM   │              │   FIN   │ ←──gRPC── ┌─────────┐
     └────┬────┘              └─────────┘            │   HRM   │
          │ gRPC                   ▲                 └─────────┘
          ▼                        │ gRPC
     ┌─────────┐              ┌────┴────┐
     │   WMS   │ ←──gRPC──── │   CRM   │
     └─────────┘              └─────────┘
          ▲
          │ gRPC
     ┌────┴────┐
     │   MFG   │──gRPC──→ SCM (auto PR)
     └─────────┘
```

---

## 10. Approval Workflow Engine

Approval là **service chung**, mọi module gọi qua gRPC:

```
1. Module gửi: Approval.Submit(doc_type, doc_id, amount, requester)
2. Approval engine:
   - Query approval_workflows WHERE module + doc_type match
   - Evaluate conditions (amount thresholds)
   - Xác định approver từ approval_steps
   - Tạo approval_request + notification
   - Set timeout timer (Redis TTL)
3. Approver action: Approval.Act(request_id, approve/reject, comment)
4. Nếu timeout: auto escalate/approve/reject theo config
5. Khi complete: gRPC callback về module gốc để update doc status
```

> [!NOTE]
> Approval engine nằm trong **fin-service** (vì phần lớn approval liên quan tài chính) hoặc tách riêng thành service nếu muốn. Đề xuất: để trong fin-service giai đoạn đầu, tách sau khi cần scale.

---

## 11. Thứ Tự Triển Khai

| Phase | Services | Tiến trình |
|---|---|---|
| **Phase 1** | proto + api-gateway + auth-service + PostgreSQL + Redis | ✅ |
| **Phase 2** | fin-service (COA, JE, Budget) | ✅ |
| **Phase 3** | wms-service + scm-service (P2P flow) | ✅ |
| **Phase 4** | crm-service (O2C flow) | ⭕ |
| **Phase 5** | hrm-service (H2R flow) | ⭕ |
| **Phase 6** | mfg-service + pm-service | ⭕ |
| **Phase 7** | notification + report-service | ⭕ |

---