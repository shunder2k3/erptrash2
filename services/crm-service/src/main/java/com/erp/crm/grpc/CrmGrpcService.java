package com.erp.crm.grpc;

import com.erp.crm.domain.*;
import com.erp.crm.service.*;
import com.erp.crm.service.SalesOrderService.SOLineInput;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Slf4j
@GrpcService
@RequiredArgsConstructor
public class CrmGrpcService {

    private final CustomerService customerService;
    private final SalesLeadService leadService;
    private final SalesOrderService soService;
    private final DeliveryOrderService doService;
    private final SalesInvoiceService invoiceService;

    // ─── Customer ───
    public Map<String, Object> createCustomer(Map<String, Object> req) {
        var c = customerService.create(
                UUID.fromString((String) req.get("org_id")), (String) req.get("code"),
                (String) req.get("name"), (String) req.get("tax_code"),
                (String) req.get("contact_name"), (String) req.get("contact_email"),
                req.get("credit_limit") != null ? toBD(req.get("credit_limit")) : null);
        return customerToMap(c);
    }

    public Map<String, Object> getCustomer(Map<String, Object> req) {
        return customerToMap(customerService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> listCustomers(Map<String, Object> req) {
        UUID orgId = UUID.fromString((String) req.get("org_id"));
        int page = req.get("page") != null ? ((Number) req.get("page")).intValue() : 0;
        int size = req.get("size") != null ? ((Number) req.get("size")).intValue() : 20;
        var result = customerService.list(orgId, page, size);
        return Map.of("customers", result.getContent().stream().map(this::customerToMap).toList(),
                "total", result.getTotalElements());
    }

    public Map<String, Object> creditCheck(Map<String, Object> req) {
        var r = customerService.checkCredit(UUID.fromString((String) req.get("customer_id")), toBD(req.get("amount")));
        return Map.of("allowed", r.allowed(), "available_credit", r.availableCredit(),
                "overdue_blocked", r.overdueBlocked(), "warning", r.warning() != null ? r.warning() : "");
    }

    // ─── Sales Lead ───
    public Map<String, Object> createLead(Map<String, Object> req) {
        var lead = leadService.create(UUID.fromString((String) req.get("org_id")),
                (String) req.get("title"), (String) req.get("contact_name"), (String) req.get("contact_email"),
                (String) req.get("source"),
                req.get("est_value") != null ? toBD(req.get("est_value")) : null,
                req.get("expected_close") != null ? LocalDate.parse((String) req.get("expected_close")) : null,
                req.get("owner_id") != null ? UUID.fromString((String) req.get("owner_id")) : null);
        return leadToMap(lead);
    }

    public Map<String, Object> getLead(Map<String, Object> req) {
        return leadToMap(leadService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> listLeads(Map<String, Object> req) {
        UUID orgId = UUID.fromString((String) req.get("org_id"));
        String stage = (String) req.get("stage");
        int page = req.get("page") != null ? ((Number) req.get("page")).intValue() : 0;
        int size = req.get("size") != null ? ((Number) req.get("size")).intValue() : 20;
        var result = leadService.list(orgId, stage, page, size);
        return Map.of("leads", result.getContent().stream().map(this::leadToMap).toList(),
                "total", result.getTotalElements());
    }

    public Map<String, Object> updateLeadStage(Map<String, Object> req) {
        return leadToMap(leadService.updateStage(UUID.fromString((String) req.get("id")), (String) req.get("stage")));
    }

    // ─── Sales Order ───
    @SuppressWarnings("unchecked")
    public Map<String, Object> createSO(Map<String, Object> req) {
        List<Map<String, Object>> lineReqs = (List<Map<String, Object>>) req.get("lines");
        List<SOLineInput> lines = lineReqs.stream().map(l -> new SOLineInput(
                UUID.fromString((String) l.get("item_id")), toBD(l.get("qty")),
                UUID.fromString((String) l.get("uom_id")), toBD(l.get("unit_price")),
                l.get("discount_pct") != null ? toBD(l.get("discount_pct")) : null,
                l.get("tax_pct") != null ? toBD(l.get("tax_pct")) : null
        )).toList();

        var so = soService.create(UUID.fromString((String) req.get("org_id")),
                UUID.fromString((String) req.get("customer_id")),
                req.get("warehouse_id") != null ? UUID.fromString((String) req.get("warehouse_id")) : null,
                req.get("sales_rep_id") != null ? UUID.fromString((String) req.get("sales_rep_id")) : null,
                req.get("created_by") != null ? UUID.fromString((String) req.get("created_by")) : null,
                (String) req.get("notes"), lines);
        return soToMap(so);
    }

    public Map<String, Object> getSO(Map<String, Object> req) {
        return soToMap(soService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> listSOs(Map<String, Object> req) {
        UUID orgId = UUID.fromString((String) req.get("org_id"));
        String status = (String) req.get("status");
        int page = req.get("page") != null ? ((Number) req.get("page")).intValue() : 0;
        int size = req.get("size") != null ? ((Number) req.get("size")).intValue() : 20;
        var result = soService.list(orgId, status, page, size);
        return Map.of("sales_orders", result.getContent().stream().map(this::soToMap).toList(),
                "total", result.getTotalElements());
    }

    public Map<String, Object> approveSO(Map<String, Object> req) {
        return soToMap(soService.approve(UUID.fromString((String) req.get("id")),
                req.get("approved_by") != null ? UUID.fromString((String) req.get("approved_by")) : null));
    }

    // ─── Delivery Order ───
    public Map<String, Object> createDO(Map<String, Object> req) {
        return doToMap(doService.createFromSO(UUID.fromString((String) req.get("so_id")),
                UUID.fromString((String) req.get("org_id")),
                req.get("created_by") != null ? UUID.fromString((String) req.get("created_by")) : null));
    }

    public Map<String, Object> getDO(Map<String, Object> req) {
        return doToMap(doService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> shipDO(Map<String, Object> req) {
        return doToMap(doService.ship(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> confirmDelivery(Map<String, Object> req) {
        return doToMap(doService.confirmDelivery(UUID.fromString((String) req.get("id"))));
    }

    // ─── Sales Invoice ───
    public Map<String, Object> createInvoice(Map<String, Object> req) {
        return invoiceToMap(invoiceService.create(
                UUID.fromString((String) req.get("org_id")),
                UUID.fromString((String) req.get("customer_id")),
                req.get("so_id") != null ? UUID.fromString((String) req.get("so_id")) : null,
                req.get("do_id") != null ? UUID.fromString((String) req.get("do_id")) : null,
                toBD(req.get("subtotal")), toBD(req.get("tax_amount")), toBD(req.get("total_amount")),
                req.get("created_by") != null ? UUID.fromString((String) req.get("created_by")) : null,
                req.get("payment_terms_days") != null ? ((Number) req.get("payment_terms_days")).intValue() : 30));
    }

    public Map<String, Object> getInvoice(Map<String, Object> req) {
        return invoiceToMap(invoiceService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> recordPayment(Map<String, Object> req) {
        return invoiceToMap(invoiceService.recordPayment(UUID.fromString((String) req.get("id")),
                toBD(req.get("amount")),
                req.get("sales_rep_id") != null ? UUID.fromString((String) req.get("sales_rep_id")) : null));
    }

    // ─── Helpers ───
    private Map<String, Object> customerToMap(Customer c) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", c.getId().toString()); m.put("code", c.getCode()); m.put("name", c.getName());
        m.put("credit_limit", c.getCreditLimit()); m.put("outstanding_bal", c.getOutstandingBal());
        m.put("overdue_amount", c.getOverdueAmount()); m.put("is_active", c.getIsActive());
        return m;
    }
    private Map<String, Object> leadToMap(SalesLead l) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", l.getId().toString()); m.put("title", l.getTitle()); m.put("stage", l.getStage());
        m.put("score", l.getScore()); m.put("est_value", l.getEstValue());
        m.put("created_at", l.getCreatedAt().toString());
        return m;
    }
    private Map<String, Object> soToMap(SalesOrder so) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", so.getId().toString()); m.put("so_no", so.getSoNo()); m.put("status", so.getStatus());
        m.put("customer_id", so.getCustomerId().toString()); m.put("total_amount", so.getTotalAmount());
        m.put("created_at", so.getCreatedAt().toString());
        m.put("lines", so.getLines().stream().map(l -> Map.of(
                "item_id", l.getItemId().toString(), "qty_ordered", l.getQtyOrdered(),
                "unit_price", l.getUnitPrice(), "line_total", l.getLineTotal()
        )).toList());
        return m;
    }
    private Map<String, Object> doToMap(DeliveryOrder d) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", d.getId().toString()); m.put("do_no", d.getDoNo()); m.put("status", d.getStatus());
        m.put("so_id", d.getSoId().toString()); m.put("created_at", d.getCreatedAt().toString());
        return m;
    }
    private Map<String, Object> invoiceToMap(SalesInvoice inv) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", inv.getId().toString()); m.put("invoice_no", inv.getInvoiceNo());
        m.put("status", inv.getStatus()); m.put("total_amount", inv.getTotalAmount());
        m.put("paid_amount", inv.getPaidAmount()); m.put("created_at", inv.getCreatedAt().toString());
        return m;
    }
    private BigDecimal toBD(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(val.toString());
    }
}
