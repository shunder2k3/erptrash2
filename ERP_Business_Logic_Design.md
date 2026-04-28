# 🏢 THIẾT KẾ BUSINESS LOGIC HỆ THỐNG ERP HIỆN ĐẠI QUY MÔ VỪA

> **Phiên bản:** 1.0  
> **Phạm vi:** Doanh nghiệp vừa (50–500 nhân viên)  
> **Kiến trúc:** Modular Monolith → Microservices-ready  
> **Ngày:** 2026

---

## MỤC LỤC

1. [Tổng quan kiến trúc](#1-tổng-quan-kiến-trúc)
2. [Module Tài chính – Kế toán (FIN)](#2-module-tài-chính--kế-toán-fin)
3. [Module Mua hàng & Chuỗi cung ứng (SCM)](#3-module-mua-hàng--chuỗi-cung-ứng-scm)
4. [Module Kho vận & Hàng tồn kho (WMS)](#4-module-kho-vận--hàng-tồn-kho-wms)
5. [Module Bán hàng & CRM (CRM/SLS)](#5-module-bán-hàng--crm-crmsls)
6. [Module Sản xuất (MFG)](#6-module-sản-xuất-mfg)
7. [Module Nhân sự & Tiền lương (HRM)](#7-module-nhân-sự--tiền-lương-hrm)
8. [Module Dự án (PM)](#8-module-dự-án-pm)
9. [Module Báo cáo & BI (RPT)](#9-module-báo-cáo--bi-rpt)
10. [Kiến trúc dữ liệu & Tích hợp](#10-kiến-trúc-dữ-liệu--tích-hợp)
11. [Quy tắc phê duyệt & Workflow Engine](#11-quy-tắc-phê-duyệt--workflow-engine)
12. [Bảo mật & Phân quyền (RBAC)](#12-bảo-mật--phân-quyền-rbac)
13. [Audit Trail & Compliance](#13-audit-trail--compliance)
14. [Sơ đồ luồng nghiệp vụ tích hợp](#14-sơ-đồ-luồng-nghiệp-vụ-tích-hợp)

---

## 1. TỔNG QUAN KIẾN TRÚC

### 1.1 Nguyên tắc thiết kế

| Nguyên tắc | Mô tả |
|---|---|
| **Single Source of Truth** | Mỗi thực thể dữ liệu có một nguồn gốc duy nhất |
| **Event-Driven** | Các module giao tiếp qua domain events, không gọi trực tiếp |
| **Audit-by-Default** | Mọi thay đổi dữ liệu đều được ghi log tự động |
| **Approval-Gate** | Mọi giao dịch tài chính ≥ ngưỡng đều cần phê duyệt |
| **Multi-Currency / Multi-Branch** | Hỗ trợ đa tiền tệ, đa chi nhánh từ đầu |
| **Soft Delete** | Không xóa vật lý dữ liệu nghiệp vụ |

### 1.2 Bản đồ module

```
┌─────────────────────────────────────────────────────────────┐
│                     ERP CORE PLATFORM                        │
│                                                              │
│  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────┐          │
│  │  FIN │  │  SCM │  │  WMS │  │  CRM │  │  MFG │          │
│  └──┬───┘  └──┬───┘  └──┬───┘  └──┬───┘  └──┬───┘          │
│     │         │         │         │         │               │
│  ┌──┴─────────┴─────────┴─────────┴─────────┴──┐            │
│  │              EVENT BUS / DOMAIN EVENTS        │            │
│  └──────────────────────────────────────────────┘            │
│                                                              │
│  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────────────────┐         │
│  │  HRM │  │  PM  │  │  RPT │  │  AUTH / RBAC / IAM│         │
│  └──────┘  └──────┘  └──────┘  └──────────────────┘         │
└─────────────────────────────────────────────────────────────┘
```

### 1.3 Các entity nền tảng (Shared Kernel)

```
Organization           → Công ty, chi nhánh, phòng ban
FiscalYear / Period    → Kỳ kế toán
Currency / ExchangeRate→ Tỷ giá hối đoái
User / Role / Permission→ Người dùng, phân quyền
AuditLog               → Nhật ký hệ thống
NumberSequence         → Sinh số tự động (SO-2026-00001...)
Attachment             → File đính kèm đa module
Notification           → Thông báo nội bộ
```

---

## 2. MODULE TÀI CHÍNH – KẾ TOÁN (FIN)

### 2.1 Sơ đồ thực thể chính

```
ChartOfAccounts (COA)
  ├── AccountGroup
  ├── Account (Tài khoản kế toán)
  │     ├── accountCode: string (4–10 ký tự)
  │     ├── accountType: ASSET | LIABILITY | EQUITY | REVENUE | EXPENSE
  │     ├── currency: multi | single
  │     └── isControlAccount: boolean

JournalEntry (Bút toán)
  ├── entryDate, postingDate
  ├── reference, description
  ├── status: DRAFT → POSTED → REVERSED
  ├── lines[]:
  │     ├── account, debit, credit
  │     ├── costCenter, project (optional)
  │     └── currency, exchangeRate
  └── sourceDocument: {module, docType, docId}

GeneralLedger           → Sổ cái (aggregate từ JournalEntry)
TrialBalance            → Bảng cân đối thử
FinancialStatement      → BCTC (BS, IS, CF)
```

### 2.2 Business Rules – Kế toán

**BR-FIN-001: Nguyên tắc bút toán kép**
```
RULE: sum(debit_lines) == sum(credit_lines)
ACTION: Từ chối lưu nếu vi phạm
MESSAGE: "Bút toán không cân bằng: Chênh lệch {delta}"
```

**BR-FIN-002: Khóa kỳ kế toán**
```
RULE: Không được POST bút toán vào kỳ đã đóng (period.status = CLOSED)
EXCEPTION: Chỉ CFO / Kế toán trưởng được mở lại kỳ với lý do ghi chép
```

**BR-FIN-003: Đa tiền tệ**
```
RULE: Mọi giao dịch ngoại tệ phải quy đổi về VND theo tỷ giá tại ngày giao dịch
      Tỷ giá lấy từ bảng ExchangeRate, nếu không có → yêu cầu nhập thủ công
RULE: Cuối kỳ, chênh lệch tỷ giá được ghi nhận vào tài khoản 413x
```

**BR-FIN-004: Kiểm soát tài khoản điều phối (Control Account)**
```
RULE: Tài khoản isControlAccount=true KHÔNG được nhập bút toán thủ công
      Chỉ được cập nhật từ các module: SCM, CRM, HRM
```

### 2.3 Quy trình Thanh toán (AP/AR)

```
AP (Accounts Payable – Phải trả NCC):
  Purchase Invoice → Approved → Scheduled Payment → Payment Voucher → Posted → Bank Reconciliation

AR (Accounts Receivable – Phải thu KH):
  Sales Invoice → Sent → Partially Paid / Paid → Bank Reconciliation
  
RULE: Hóa đơn quá hạn > 30 ngày → tự động gửi cảnh báo cho Sales Manager
RULE: Hóa đơn quá hạn > 60 ngày → tạo task cho Kế toán trưởng + block new order từ KH này
```

### 2.4 Ngân sách (Budgeting)

```
BudgetPlan
  ├── fiscalYear, department, costCenter
  ├── lines[]: { account, monthlyBudget[12] }
  └── status: DRAFT → APPROVED → ACTIVE → CLOSED

RULE: Khi chi phí thực tế vượt 90% ngân sách → cảnh báo cấp trưởng phòng
RULE: Khi chi phí thực tế vượt 100% ngân sách → yêu cầu phê duyệt bổ sung ngân sách
RULE: So sánh Budget vs Actual xuất hiện trên dashboard CFO theo thời gian thực
```

---

## 3. MODULE MUA HÀNG & CHUỖI CUNG ỨNG (SCM)

### 3.1 Luồng nghiệp vụ chính

```
Purchase Requisition (PR)
    ↓ [Approved by Manager]
Request for Quotation (RFQ) → Vendor Quotations
    ↓ [Compare & Select Vendor]
Purchase Order (PO)
    ↓ [Vendor Confirms]
Goods Receipt Note (GRN) ←→ WMS (nhập kho)
    ↓
Vendor Invoice (matched với PO + GRN)
    ↓ [3-way matching]
Payment (AP Module)
```

### 3.2 Business Rules – Mua hàng

**BR-SCM-001: Hạn mức phê duyệt theo cấp bậc**
```
PR / PO Value     | Phê duyệt
< 5,000,000 VND   | Trưởng bộ phận
5M – 50M VND      | Giám đốc bộ phận
50M – 500M VND    | COO hoặc CFO
> 500M VND        | CEO + Board approval
```

**BR-SCM-002: 3-Way Matching**
```
RULE: Invoice chỉ được thanh toán khi:
  ✓ Có PO tương ứng (đã được approve)
  ✓ Có GRN tương ứng (số lượng nhận ≥ số lượng hóa đơn)
  ✓ Giá trên Invoice ≤ Giá PO + tolerance (default 2%)
EXCEPTION: Invoice không có PO → Yêu cầu giải trình + approve CFO
```

**BR-SCM-003: Đánh giá nhà cung cấp**
```
VendorScore = (QualityScore * 40%) + (DeliveryScore * 35%) + (PriceScore * 25%)
RULE: Score < 60 → Cảnh báo, yêu cầu cải thiện
RULE: Score < 40 sau 3 đánh giá liên tiếp → Blacklist vendor, không tạo PO mới
TRIGGER: Đánh giá tự động sau mỗi GRN hoàn tất
```

**BR-SCM-004: Lead Time & Reorder Point**
```
ReorderPoint = (AverageDailyUsage × LeadTimeDays) + SafetyStock
RULE: Khi tồn kho xuống dưới ReorderPoint → Tự động tạo PR nháp
RULE: EOQ (Economic Order Quantity) được gợi ý khi tạo PO
```

### 3.3 Quản lý hợp đồng NCC

```
VendorContract
  ├── contractType: FRAME | SPOT | ANNUAL
  ├── validFrom, validTo
  ├── paymentTerms: NET30 | NET60 | CASH | COD
  ├── pricelist[] (item, price, minQty)
  └── status: DRAFT → ACTIVE → EXPIRING → EXPIRED

RULE: PO tự động áp giá từ hợp đồng khung đang hiệu lực
RULE: Hợp đồng hết hạn trong 30 ngày → gửi nhắc nhở Purchasing Manager
```

---

## 4. MODULE KHO VẬN & HÀNG TỒN KHO (WMS)

### 4.1 Cấu trúc kho

```
Warehouse
  └── Zone (khu vực: chứa hàng, lạnh, hàng nguy hiểm...)
        └── Aisle → Row → Bin (vị trí lưu trữ cụ thể)

StockItem
  ├── sku, barcode, description
  ├── uomBase (đơn vị cơ bản), uomConversions[]
  ├── lotTracking: boolean (FEFO / FIFO)
  ├── serialTracking: boolean
  └── category, dimensions, weight
```

### 4.2 Các phương thức nhập/xuất kho

```
Stock Movements (StockMove):
  IN:   GoodsReceipt (từ SCM), ProductionOutput (từ MFG), ReturnFromCustomer
  OUT:  SalesDelivery (từ CRM), MaterialIssue (từ MFG), ReturnToVendor
  XFER: InternalTransfer (giữa các kho/bin)
  ADJ:  StockAdjustment (kiểm kê, hư hỏng, hao hụt)
```

### 4.3 Business Rules – Kho

**BR-WMS-001: Phương pháp tính giá xuất kho**
```
RULE: Mỗi danh mục hàng hóa có thể cấu hình:
  - FIFO (First In First Out) – mặc định
  - FEFO (First Expired First Out) – hàng có hạn sử dụng
  - AVCO (Average Cost) – hàng hóa phổ thông
  - Standard Cost – sản phẩm sản xuất
RULE: Thay đổi phương pháp tính giá yêu cầu phê duyệt CFO + chỉ hiệu lực từ đầu kỳ mới
```

**BR-WMS-002: Kiểm soát số lượng âm**
```
RULE: Mặc định KHÔNG cho phép tồn kho âm
EXCEPTION: Một số mặt hàng được phép tồn âm tạm thời (max 48h) nếu:
  - Có Delivery Order đã được approve
  - Manager kho xác nhận hàng đang trên đường về
RULE: Tồn kho âm > 48h → tự động escalate lên COO
```

**BR-WMS-003: Kiểm kê định kỳ (Cycle Count)**
```
A-items (top 20% giá trị): Kiểm kê hàng tháng
B-items: Kiểm kê hàng quý
C-items: Kiểm kê hàng năm
RULE: Chênh lệch > 1% giá trị → Yêu cầu đếm lại (recount)
RULE: Chênh lệch được xác nhận → Tự động tạo StockAdjustment + Journal Entry
```

**BR-WMS-004: Quản lý Lot & Serial**
```
RULE: Hàng có lotTracking=true bắt buộc nhập Lot# khi nhập/xuất kho
RULE: Hàng có serialTracking=true → mỗi đơn vị có Serial# duy nhất
RULE: Hỗ trợ truy vết ngược (full traceability): Serial# → Lot → GRN → Vendor
```

---

## 5. MODULE BÁN HÀNG & CRM (CRM/SLS)

### 5.1 Luồng bán hàng

```
Lead → Opportunity → Quotation (Quote)
    ↓ [Customer Accepts]
Sales Order (SO)
    ↓ [Warehouse picks & packs]
Delivery Order (DO) → Shipped → Delivered (POD confirmed)
    ↓
Sales Invoice → AR → Payment Received → Reconciled
    ↓ [Return]
Return Merchandise Authorization (RMA) → Credit Note
```

### 5.2 Business Rules – Bán hàng

**BR-SLS-001: Kiểm tra tín dụng khách hàng**
```
CreditCheck khi tạo SO:
  1. Kiểm tra CreditLimit (hạn mức tín dụng)
  2. Kiểm tra OverdueAmount (số nợ quá hạn)
  3. Tính AvailableCredit = CreditLimit - OutstandingBalance - OverdueAmount

IF AvailableCredit < SO.totalAmount:
  → WARN: Yêu cầu phê duyệt Sales Manager
  
IF OverdueAmount > 0 AND OverdueDays > 60:
  → BLOCK: Không cho tạo SO mới cho đến khi thanh toán
```

**BR-SLS-002: Chính sách giá & Chiết khấu**
```
PriceHierarchy (ưu tiên từ cao xuống thấp):
  1. Customer-specific contract price
  2. Customer-group pricelist
  3. Promotion/Campaign price (theo thời gian)
  4. Base pricelist

DiscountPolicy:
  RULE: Discount ≤ 10% → Sales Rep tự quyết định
  RULE: Discount 10–20% → Sales Manager approve
  RULE: Discount > 20% → Director approve
  RULE: Selling below cost price → CFO approve
```

**BR-SLS-003: Quản lý hoa hồng**
```
CommissionRule:
  - baseRate theo product category
  - bonusRate khi đạt target
  - adjustedRate nếu khách hàng trả chậm > 90 ngày (giảm 50% hoa hồng)

TRIGGER: Tính hoa hồng khi Invoice được thanh toán đầy đủ
RULE: Hoa hồng tích lũy hàng tháng, thanh toán vào lương kỳ tiếp theo
```

**BR-SLS-004: Lead Scoring & Pipeline**
```
LeadScore = (BudgetScore * 30%) + (AuthorityScore * 25%) + 
            (NeedScore * 25%) + (TimelineScore * 20%)

StageConversion Rules:
  Lead → Qualified:        Score ≥ 40 + Meeting confirmed
  Qualified → Proposal:   Needs assessment completed
  Proposal → Negotiation: Quote sent + verbal interest
  Negotiation → Won:      PO/Contract signed
  
RULE: Opportunity idle > 14 ngày không update → cảnh báo Sales Rep
RULE: Opportunity idle > 30 ngày → escalate Sales Manager
```

### 5.3 Quản lý trả hàng (RMA)

```
RMA Process:
  Customer Request → RMA Created → Inspection (QC) → Decision:
    ├── Replace:  Tạo DO mới + ghi nhận return cost
    ├── Refund:   Tạo Credit Note → AP refund
    └── Repair:   Gửi MFG/Service department

RULE: RMA value > 10M VND → Sales Director approve
RULE: RMA rate > 5% của revenue tháng → Alert CEO
```

---

## 6. MODULE SẢN XUẤT (MFG)

### 6.1 Cấu trúc dữ liệu sản xuất

```
BillOfMaterials (BOM)
  ├── finishedProduct, bomVersion
  ├── quantity (base output qty)
  ├── components[]: { material, qty, uom, scrapFactor }
  └── byProducts[]: { product, qty } (phế phẩm có giá trị)

WorkCenter
  ├── name, capacity (hours/day)
  ├── costPerHour (machine + labor)
  └── efficiencyFactor (%)

RoutingOperation
  ├── sequence, workCenter
  ├── setupTime, cycleTime, teardownTime
  └── qcCheckpoint: boolean

ProductionOrder (MO)
  ├── bom, routing
  ├── plannedQty, plannedStart, plannedEnd
  ├── status: DRAFT → RELEASED → IN_PROGRESS → DONE → CLOSED
  └── actualMaterials[], actualLabor[], actualOutputs[]
```

### 6.2 Business Rules – Sản xuất

**BR-MFG-001: Kế hoạch vật tư (MRP)**
```
MRP Run (hàng ngày):
  INPUT: Demand (SO + Forecast) + Current Stock + Pending PO/MO
  OUTPUT: 
    - Planned Production Orders (nếu thiếu thành phẩm)
    - Planned Purchase Requisitions (nếu thiếu nguyên vật liệu)
    
RULE: MRP chạy tự động lúc 23:00 hàng ngày
RULE: Planner review kết quả và convert "Planned" → "Firm" trước 08:00 hôm sau
```

**BR-MFG-002: Kiểm soát chất lượng (QC)**
```
QCCheckpoint tại:
  - Nhập nguyên vật liệu (Incoming QC)
  - Trong quá trình sản xuất (In-Process QC)
  - Thành phẩm xuất xưởng (Final QC)

QCResult: PASS | FAIL | CONDITIONAL_PASS
RULE: Material FAIL Incoming QC → Quarantine, không được dùng sản xuất
RULE: WO không được chuyển bước tiếp nếu In-Process QC = FAIL
RULE: Thành phẩm FAIL Final QC → Không được chuyển vào kho thành phẩm
```

**BR-MFG-003: Tính giá thành**
```
ProductionCost = MaterialCost + LaborCost + OverheadCost

MaterialCost   = Σ(actualQty × movingAverageCost)
LaborCost      = Σ(actualHours × laborRate)
OverheadCost   = Σ(machineHours × overheadRate)

Variance Analysis (Budget vs Actual):
  MaterialVariance = (StandardQty - ActualQty) × StandardPrice
  LaborVariance    = (StandardHours - ActualHours) × StandardRate
  
RULE: Variance > 10% → Alert Production Manager + CFO
```

---

## 7. MODULE NHÂN SỰ & TIỀN LƯƠNG (HRM)

### 7.1 Cấu trúc nhân sự

```
Employee
  ├── employeeCode, fullName, nationalId
  ├── department, position, directManager
  ├── contractType: FULLTIME | PARTTIME | PROBATION | CONTRACT
  ├── startDate, endDate (null = còn làm)
  ├── salaryInfo: { base, allowances[], bankAccount }
  └── status: ACTIVE | ON_LEAVE | RESIGNED | TERMINATED

OrgChart: Dynamic tree, hỗ trợ matrix organization
```

### 7.2 Business Rules – Nhân sự

**BR-HRM-001: Quy trình tuyển dụng**
```
JobRequisition → Approved → Posted (internal + external)
  → Applications → Screening → Interviews → Offer Letter
  → Onboarding Checklist (IT access, uniform, training...)

RULE: Tạo headcount mới phải có Budget approval
RULE: Offer salary > budget band → HR Director + CFO approve
RULE: Onboarding checklist chưa hoàn thành 100% → không active employee account
```

**BR-HRM-002: Chấm công & Nghỉ phép**
```
Attendance Sources: Fingerprint | App check-in | Manual (approved)

LeavePolicy:
  AnnualLeave:    1.5 ngày/tháng, carry-forward tối đa 12 ngày
  SickLeave:      30 ngày/năm (có xác nhận y tế nếu > 3 ngày)
  MaternityLeave: 6 tháng theo luật
  
RULE: Leave request phải được approve trước ngày nghỉ (trừ sick leave khẩn cấp)
RULE: Leave > 3 ngày liên tiếp → Manager + HR approve
RULE: Leave overlap với critical project → cảnh báo Project Manager
```

**BR-HRM-003: Tính lương**
```
GrossSalary = BaseSalary + OvertimePay + Allowances + Commissions + Bonuses

OvertimePay:
  Ngày thường: 150% lương giờ
  Cuối tuần:   200% lương giờ
  Ngày lễ:     300% lương giờ

Deductions = BHXH (8%) + BHYT (1.5%) + BHTN (1%) + PIT (theo bậc thuế)
NetSalary   = GrossSalary - Deductions

RULE: Payroll run chỉ được thực hiện bởi HR Manager, approved bởi CFO
RULE: Bất kỳ thay đổi lương nào cũng cần HR Director + Department Head approve
RULE: Xuất file lương ngân hàng → yêu cầu chữ ký điện tử CFO
```

**BR-HRM-004: Đánh giá hiệu suất (KPI)**
```
ReviewCycle: Mid-year (tháng 6) + Annual (tháng 12)

Rating Scale: 1 (Needs Improvement) → 5 (Outstanding)
  ≥ 4.5: Fast-track promotion candidate
  3.0–4.4: Standard performance
  < 3.0 (2 kỳ liên tiếp): Performance Improvement Plan (PIP)

RULE: Tăng lương hàng năm liên kết tự động với KPI rating
RULE: KPI < 2.5 → không được xét thưởng
```

---

## 8. MODULE DỰ ÁN (PM)

### 8.1 Cấu trúc dự án

```
Project
  ├── projectCode, name, customer (optional)
  ├── projectType: INTERNAL | CUSTOMER | CAPEX | OPEX
  ├── budget, actualCost, billedAmount
  ├── startDate, endDate, status
  ├── phases[]:
  │     └── tasks[]: { name, assignee, estimatedHours, actualHours, status }
  └── team[]: { employee, role, allocationPercent }
```

### 8.2 Business Rules – Dự án

**BR-PM-001: Kiểm soát ngân sách dự án**
```
RULE: Actual cost vượt 80% budget → Alert Project Manager
RULE: Actual cost vượt 100% budget → BLOCK thêm timesheet mới, yêu cầu Budget Amendment
RULE: Budget Amendment phải được approve bởi người approve dự án ban đầu
```

**BR-PM-002: Resource Allocation**
```
RULE: Tổng allocation của 1 nhân viên không được vượt 100% (across all projects)
RULE: Allocation > 80% → cảnh báo khi assign task mới
RULE: Conflict schedule → hiển thị visual conflict và yêu cầu giải quyết trước khi lưu
```

**BR-PM-003: Billing (dự án có khách hàng)**
```
BillingModel: TIME_AND_MATERIAL | FIXED_PRICE | MILESTONE_BASED

TIME_AND_MATERIAL:
  → Timesheet approved → Billable Hours × Rate → Draft Invoice (hàng tháng)
  
MILESTONE_BASED:
  → Milestone marked COMPLETE + Customer signoff → Trigger Invoice

RULE: Invoice dự án phải có PM sign-off trước khi gửi khách
```

---

## 9. MODULE BÁO CÁO & BI (RPT)

### 9.1 Báo cáo tài chính bắt buộc

| Báo cáo | Tần suất | Người nhận |
|---|---|---|
| Balance Sheet (Bảng CĐKT) | Hàng tháng | CFO, CEO, Board |
| Income Statement (P&L) | Hàng tháng | CFO, CEO, Dept Heads |
| Cash Flow Statement | Hàng tháng | CFO, CEO |
| AR/AP Aging Report | Hàng tuần | CFO, AR/AP Teams |
| Budget vs Actual | Hàng tháng | All Dept Heads |
| Inventory Valuation | Hàng tháng | CFO, Warehouse Mgr |

### 9.2 KPI Dashboard theo vai trò

**CEO Dashboard:**
```
- Revenue vs Target (MTD, YTD)
- Gross Margin %
- Net Profit %
- Cash & Cash Equivalents
- Headcount & Cost per Employee
- Top 10 Customers by Revenue
- Pipeline Value (CRM)
```

**CFO Dashboard:**
```
- Cash Flow Forecast (13-week rolling)
- AR Days Outstanding (DSO)
- AP Days Outstanding (DPO)
- Working Capital Ratio
- Budget Utilization by Department
- Overdue Invoices (AR/AP)
```

**Operations Dashboard:**
```
- On-Time Delivery Rate
- Inventory Turnover
- Production Efficiency (OEE)
- Vendor Performance Score
- Stock Outs & Overstock Alerts
```

### 9.3 Business Rules – Báo cáo

```
RULE: Báo cáo tài chính chỉ được xuất ra sau khi kỳ kế toán được "soft-close"
RULE: Số liệu real-time trên dashboard cập nhật mỗi 15 phút
RULE: Báo cáo gửi email tự động đúng ngày được cấu hình trong lịch
RULE: Mọi export dữ liệu nhạy cảm (lương, tài chính) được ghi vào AuditLog
```

---

## 10. KIẾN TRÚC DỮ LIỆU & TÍCH HỢP

### 10.1 Nguyên tắc tích hợp giữa các module

```
Trigger                          → Action (Module khác)
─────────────────────────────────────────────────────────
GRN Posted (SCM)                 → StockIn (WMS) + AP Invoice Draft (FIN)
Sales Delivery Confirmed (CRM)   → StockOut (WMS) + AR Invoice (FIN)
Production Order Done (MFG)      → StockIn Finished Goods (WMS) + Cost Entry (FIN)
Employee Approved (HRM)          → User Account Created (AUTH) + Payroll Setup
Payroll Run Approved (HRM)       → Journal Entry (FIN) + Bank Transfer File
Invoice Payment Received (FIN)   → Commission Trigger (CRM) + AR Updated
```

### 10.2 Tích hợp bên ngoài (External APIs)

```
Banking:         Napas / SWIFT → Xác nhận thanh toán, bank statement import
E-Invoice:       VNPT / Misa → Phát hành hóa đơn điện tử theo TT78
Tax Reporting:   HTKK → Xuất file khai thuế GTGT, TNDN, TNCN
Logistics:       GHN / GHTK / ViettelPost → Tracking đơn hàng, phí ship
HR Biometrics:   Fingerprint / Face ID devices → Chấm công tự động
Email/SMS:       SendGrid / Twilio → Thông báo, nhắc nhở
```

### 10.3 Cấu trúc dữ liệu đa chi nhánh

```
RULE: Mọi bảng dữ liệu nghiệp vụ đều có trường: branchId, orgId
RULE: Người dùng chỉ thấy dữ liệu của chi nhánh họ được phép truy cập
RULE: Consolidated report: tổng hợp tự động từ tất cả chi nhánh
RULE: Intercompany transactions phải có 2 bút toán đối ứng (loại trừ khi consolidate)
```

---

## 11. QUY TẮC PHÊ DUYỆT & WORKFLOW ENGINE

### 11.1 Thiết kế Approval Matrix

```
ApprovalWorkflow:
  ├── triggerModule: SCM | FIN | HR | CRM | MFG | PM
  ├── documentType: PO | Payment | Leave | Discount | MO | ...
  ├── conditions[]: { field, operator, value }
  ├── steps[]:
  │     ├── stepOrder
  │     ├── approverType: ROLE | SPECIFIC_USER | DIRECT_MANAGER | DEPARTMENT_HEAD
  │     ├── approver
  │     ├── timeoutHours (SLA)
  │     └── timeoutAction: ESCALATE | AUTO_APPROVE | AUTO_REJECT
  └── parallelApproval: boolean (tất cả phải approve hay chỉ 1)
```

### 11.2 Quy tắc SLA phê duyệt

```
Document Type        | SLA       | Timeout Action
─────────────────────|───────────|──────────────────
Purchase Requisition | 4 hours   | Escalate to next level
Purchase Order       | 8 hours   | Escalate to Department Head
Leave Request        | 24 hours  | Auto-approve (nếu không conflict)
Payment (< 10M)      | 4 hours   | Escalate to CFO
Payment (> 10M)      | 8 hours   | Escalate to CEO
Sales Discount       | 2 hours   | Escalate to Sales Director
```

### 11.3 Delegation

```
RULE: User có thể delegate quyền approve cho người khác trong khoảng thời gian xác định
RULE: Delegation phải được HR ghi nhận (linked với leave record)
RULE: Delegate không được delegate tiếp cho người khác (no chain delegation)
RULE: Tất cả actions trong thời gian delegate ghi tên người delegate + người được ủy quyền
```

---

## 12. BẢO MẬT & PHÂN QUYỀN (RBAC)

### 12.1 Mô hình phân quyền

```
Permission = Action × Resource × Condition

Actions:  CREATE | READ | UPDATE | DELETE | APPROVE | EXPORT | PRINT
Resource: Module.Entity (vd: SCM.PurchaseOrder, FIN.JournalEntry)
Condition: ownRecord | ownDepartment | ownBranch | allBranches

Role (tập hợp permissions):
  └── User (được gán 1 hoặc nhiều Role)

Ví dụ:
  Role "Sales Rep":
    CRM.Lead: CREATE, READ(ownRecord), UPDATE(ownRecord)
    CRM.SalesOrder: CREATE, READ(ownRecord), UPDATE(ownRecord, status≠DONE)
    CRM.Invoice: READ(ownRecord)
    
  Role "Finance Viewer":
    FIN.*: READ(ownBranch)
    [Không có CREATE/UPDATE/DELETE]
```

### 12.2 Các quy tắc bảo mật đặc biệt

```
BR-SEC-001: Segregation of Duties (SoD)
  RULE: Cùng 1 người KHÔNG được giữ đồng thời:
    - Tạo Vendor + Approve PO
    - Tạo Employee + Approve Payroll
    - Tạo Invoice + Approve Payment
  → Hệ thống tự động phát hiện và cảnh báo khi cấu hình role vi phạm SoD

BR-SEC-002: Sensitive Data Masking
  - Số tài khoản ngân hàng: hiển thị 4 số cuối
  - CMND/CCCD: hiển thị dạng ***-***-XXXX
  - Lương nhân viên: chỉ HR Manager và CFO được xem full

BR-SEC-003: Session & Access
  - Session timeout: 30 phút không hoạt động
  - Concurrent login: tối đa 3 thiết bị
  - Failed login 5 lần → lock account 30 phút
  - MFA bắt buộc cho: CFO, CEO, HR Director, System Admin

BR-SEC-004: API Security
  - Mọi API call phải có JWT token
  - Rate limiting: 100 req/min per user
  - IP whitelist cho integration accounts
```

---

## 13. AUDIT TRAIL & COMPLIANCE

### 13.1 Cấu trúc AuditLog

```
AuditLog:
  ├── id, timestamp
  ├── userId, userName, userRole
  ├── ipAddress, deviceInfo
  ├── module, entity, entityId
  ├── action: CREATE | UPDATE | DELETE | APPROVE | REJECT | LOGIN | EXPORT
  ├── oldValue (JSON), newValue (JSON)
  ├── changeReason (required for financial updates)
  └── correlationId (để trace 1 business flow qua nhiều modules)
```

### 13.2 Quy tắc Audit

```
RULE: Mọi thay đổi trên bảng tài chính/nhân sự đều tự động ghi AuditLog
RULE: DELETE bị cấm tuyệt đối trên dữ liệu nghiệp vụ → chỉ dùng status=CANCELLED
RULE: AuditLog không bao giờ bị xóa, chỉ archive sau 7 năm
RULE: Export dữ liệu hàng loạt (> 1000 records) yêu cầu ghi lý do
RULE: Truy cập vào dữ liệu lương/tài chính nhạy cảm → ghi log ngay cả khi chỉ READ
```

### 13.3 Compliance – Pháp luật Việt Nam

```
BHXH/BHYT/BHTN:    Tự động tính theo tỷ lệ hiện hành, xuất file khai báo BHXH
Thuế GTGT:         Hỗ trợ thuế suất 0%, 5%, 10%; phát hành HĐ điện tử TT78
Thuế TNDN:         Báo cáo QT thuế TNDN theo năm
Thuế TNCN:         Quyết toán TNCN, bảng kê PIT-1, PIT-2
Sổ kế toán:        Xuất sổ nhật ký chung, sổ cái, sổ chi tiết theo TT200/TT133
Lưu trữ chứng từ:  Tự động lưu chứng từ điện tử, retention policy 10 năm
```

---

## 14. SƠ ĐỒ LUỒNG NGHIỆP VỤ TÍCH HỢP

### 14.1 Order-to-Cash (O2C) – Toàn bộ vòng đời đơn hàng bán

```
[CUSTOMER]
    │ Request
    ▼
[CRM] Lead → Opportunity → Quotation
    │ Customer accepts quote
    ▼
[CRM] Sales Order (SO) created
    │ Credit check passed
    ├─── [FIN] Reserve credit limit
    │
    ▼
[WMS] Picking List generated
    │ Items picked & packed
    ▼
[WMS] Delivery Order → Shipped → POD Confirmed
    │ Stock decremented
    ├─── [WMS] Stock Movement: OUT
    │
    ▼
[CRM/FIN] Sales Invoice generated
    │ Sent to customer
    ▼
[FIN] Accounts Receivable entry
    │ Payment received
    ▼
[FIN] Bank Reconciliation → AR Cleared
    │
    ├─── [CRM] Commission triggered → [HRM] Payroll next cycle
    └─── [FIN] Revenue recognized
```

### 14.2 Procure-to-Pay (P2P) – Toàn bộ vòng đời mua hàng

```
[WMS/MFG] Stock below ReorderPoint
    │ Auto-generate
    ▼
[SCM] Purchase Requisition (PR)
    │ Manager approves
    ▼
[SCM] Request for Quotation → Vendor Quotes
    │ Best quote selected
    ▼
[SCM] Purchase Order (PO) → Vendor confirms
    │ Goods arrive
    ▼
[WMS] Goods Receipt Note (GRN) → Stock IN
    │
    ├─── [WMS] Inventory updated
    ├─── [QC] Incoming QC check
    │
    ▼
[FIN] Vendor Invoice matched (3-way: PO + GRN + Invoice)
    │ CFO approves payment
    ▼
[FIN] Payment Voucher → Bank Transfer
    │
    └─── [FIN] AP cleared + Journal Entry posted
```

### 14.3 Hire-to-Retire (H2R) – Vòng đời nhân viên

```
[HRM] Job Requisition (approved headcount budget)
    │
    ▼
[HRM] Recruitment: Post → Screen → Interview → Offer
    │ Offer accepted
    ▼
[HRM] Employee Onboarding Checklist
    ├─── [AUTH] User account created with default roles
    ├─── [FIN] Payroll profile setup
    └─── [PM] Added to organization chart
    │
    ▼ (Monthly cycle)
[HRM] Attendance Collection → Leave Balance Update
    │
    ▼
[HRM] Payroll Calculation → CFO Approve
    │
    ├─── [FIN] Salary Journal Entry
    ├─── [FIN] Tax/Social Insurance filing
    └─── [FIN] Bank Transfer file generated
    │
    ▼ (Annual)
[HRM] KPI Review → Salary Adjustment → Promotion/PIP
    │
    ▼ (Offboarding)
[HRM] Resignation/Termination → Final Settlement
    ├─── [AUTH] Account deactivated
    ├─── [FIN] Final payroll + severance
    └─── [HRM] Knowledge transfer checklist
```

---

## PHỤ LỤC – BẢNG TỔNG HỢP MODULE

| Module | Entities chính | Workflows chính | Tích hợp với |
|---|---|---|---|
| FIN | COA, JournalEntry, Budget | Bút toán, Ngân sách, Ngân hàng | Tất cả |
| SCM | PR, PO, GRN, Vendor | P2P, Vendor Eval, RFQ | FIN, WMS |
| WMS | StockItem, Bin, StockMove | Nhập/xuất kho, Kiểm kê | SCM, CRM, MFG, FIN |
| CRM | Lead, SO, Invoice, Customer | O2C, RMA, Commission | FIN, WMS, HRM |
| MFG | BOM, MO, WorkCenter | MRP, QC, Costing | SCM, WMS, FIN |
| HRM | Employee, Payroll, Leave | H2R, Payroll, KPI | FIN, AUTH |
| PM | Project, Task, Timesheet | Budget ctrl, Billing | FIN, HRM, CRM |
| RPT | Dashboard, Report | BI, Auto-report | Tất cả |

---

*Tài liệu này là nền tảng thiết kế business logic. Mỗi module cần được tiếp tục chi tiết hóa thành Use Case Specification, Entity Relationship Diagram (ERD), và API Contract trong giai đoạn phân tích chi tiết.*

---
**© ERP Business Logic Design v1.0 – Confidential**
