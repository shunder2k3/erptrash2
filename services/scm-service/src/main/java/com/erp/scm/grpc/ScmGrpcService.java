package com.erp.scm.grpc;

import com.erp.scm.domain.*;
import com.erp.scm.service.*;
import com.erp.scm.service.PurchaseRequisitionService.PRLineInput;
import com.erp.scm.service.GoodsReceiptService.GRNLineInput;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import java.math.BigDecimal;
import java.util.*;

/**
 * gRPC service for SCM module.
 * Uses JSON-based approach via grpc-spring-boot-starter (same pattern as FinGrpcService).
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class ScmGrpcService {

    private final VendorService vendorService;
    private final PurchaseRequisitionService prService;
    private final PurchaseOrderService poService;
    private final GoodsReceiptService grnService;
    private final VendorInvoiceService invoiceService;

    // ─── Vendor ───

    public Map<String, Object> createVendor(Map<String, Object> req) {
        var vendor = vendorService.create(
                UUID.fromString((String) req.get("org_id")),
                (String) req.get("code"),
                (String) req.get("name"),
                (String) req.get("tax_code"),
                req.get("payment_terms") != null ? ((Number) req.get("payment_terms")).shortValue() : null,
                req.get("credit_limit") != null ? toBigDecimal(req.get("credit_limit")) : null
        );
        return vendorToMap(vendor);
    }

    public Map<String, Object> getVendor(Map<String, Object> req) {
        return vendorToMap(vendorService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> listVendors(Map<String, Object> req) {
        UUID orgId = UUID.fromString((String) req.get("org_id"));
        int page = req.get("page") != null ? ((Number) req.get("page")).intValue() : 0;
        int size = req.get("size") != null ? ((Number) req.get("size")).intValue() : 20;
        var result = vendorService.listByOrg(orgId, page, size);
        return Map.of(
                "vendors", result.getContent().stream().map(this::vendorToMap).toList(),
                "total", result.getTotalElements()
        );
    }

    public Map<String, Object> updateVendorScore(Map<String, Object> req) {
        var vendor = vendorService.evaluateVendor(
                UUID.fromString((String) req.get("vendor_id")),
                ((Number) req.get("quality_score")).doubleValue(),
                ((Number) req.get("delivery_score")).doubleValue(),
                ((Number) req.get("price_score")).doubleValue()
        );
        return vendorToMap(vendor);
    }

    // ─── Purchase Requisition ───

    @SuppressWarnings("unchecked")
    public Map<String, Object> createPR(Map<String, Object> req) {
        List<Map<String, Object>> lineReqs = (List<Map<String, Object>>) req.get("lines");
        List<PRLineInput> lines = lineReqs.stream().map(l -> new PRLineInput(
                UUID.fromString((String) l.get("item_id")),
                toBigDecimal(l.get("qty")),
                toBigDecimal(l.get("est_unit_price")),
                (String) l.get("description")
        )).toList();

        var pr = prService.create(
                UUID.fromString((String) req.get("org_id")),
                req.get("vendor_id") != null ? UUID.fromString((String) req.get("vendor_id")) : null,
                req.get("requested_by") != null ? UUID.fromString((String) req.get("requested_by")) : null,
                (String) req.get("description"),
                lines
        );
        return prToMap(pr);
    }

    public Map<String, Object> getPR(Map<String, Object> req) {
        return prToMap(prService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> listPRs(Map<String, Object> req) {
        UUID orgId = UUID.fromString((String) req.get("org_id"));
        String status = (String) req.get("status");
        int page = req.get("page") != null ? ((Number) req.get("page")).intValue() : 0;
        int size = req.get("size") != null ? ((Number) req.get("size")).intValue() : 20;
        var result = prService.list(orgId, status, page, size);
        return Map.of(
                "prs", result.getContent().stream().map(this::prToMap).toList(),
                "total", result.getTotalElements()
        );
    }

    public Map<String, Object> approvePR(Map<String, Object> req) {
        var pr = prService.approve(
                UUID.fromString((String) req.get("id")),
                req.get("approved_by") != null ? UUID.fromString((String) req.get("approved_by")) : null
        );
        return prToMap(pr);
    }

    // ─── Purchase Order ───

    public Map<String, Object> createPO(Map<String, Object> req) {
        var po = poService.createFromPR(
                UUID.fromString((String) req.get("pr_id")),
                req.get("vendor_id") != null ? UUID.fromString((String) req.get("vendor_id")) : null,
                UUID.fromString((String) req.get("org_id"))
        );
        return poToMap(po);
    }

    public Map<String, Object> getPO(Map<String, Object> req) {
        return poToMap(poService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> listPOs(Map<String, Object> req) {
        UUID orgId = UUID.fromString((String) req.get("org_id"));
        String status = (String) req.get("status");
        int page = req.get("page") != null ? ((Number) req.get("page")).intValue() : 0;
        int size = req.get("size") != null ? ((Number) req.get("size")).intValue() : 20;
        var result = poService.list(orgId, status, page, size);
        return Map.of(
                "pos", result.getContent().stream().map(this::poToMap).toList(),
                "total", result.getTotalElements()
        );
    }

    public Map<String, Object> approvePO(Map<String, Object> req) {
        var po = poService.approve(
                UUID.fromString((String) req.get("id")),
                req.get("approved_by") != null ? UUID.fromString((String) req.get("approved_by")) : null
        );
        return poToMap(po);
    }

    // ─── Goods Receipt ───

    @SuppressWarnings("unchecked")
    public Map<String, Object> createGRN(Map<String, Object> req) {
        List<Map<String, Object>> lineReqs = (List<Map<String, Object>>) req.get("lines");
        List<GRNLineInput> lines = lineReqs.stream().map(l -> new GRNLineInput(
                UUID.fromString((String) l.get("po_line_id")),
                UUID.fromString((String) l.get("item_id")),
                toBigDecimal(l.get("qty_received")),
                (String) l.get("lot_number"),
                UUID.fromString((String) l.get("warehouse_id"))
        )).toList();

        var grn = grnService.create(
                UUID.fromString((String) req.get("po_id")),
                UUID.fromString((String) req.get("org_id")),
                req.get("received_by") != null ? UUID.fromString((String) req.get("received_by")) : null,
                lines
        );
        return grnToMap(grn);
    }

    public Map<String, Object> getGRN(Map<String, Object> req) {
        return grnToMap(grnService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> postGRN(Map<String, Object> req) {
        var grn = grnService.post(UUID.fromString((String) req.get("id")));
        return grnToMap(grn);
    }

    // ─── Vendor Invoice ───

    public Map<String, Object> createVendorInvoice(Map<String, Object> req) {
        var invoice = invoiceService.create(
                UUID.fromString((String) req.get("org_id")),
                UUID.fromString((String) req.get("vendor_id")),
                req.get("po_id") != null ? UUID.fromString((String) req.get("po_id")) : null,
                req.get("grn_id") != null ? UUID.fromString((String) req.get("grn_id")) : null,
                (String) req.get("invoice_number"),
                toBigDecimal(req.get("total_amount")),
                req.get("tax_amount") != null ? toBigDecimal(req.get("tax_amount")) : null
        );
        return invoiceToMap(invoice);
    }

    public Map<String, Object> getVendorInvoice(Map<String, Object> req) {
        return invoiceToMap(invoiceService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> matchInvoice(Map<String, Object> req) {
        var invoice = invoiceService.matchInvoice(UUID.fromString((String) req.get("id")));
        return invoiceToMap(invoice);
    }

    // ─── Helpers ───

    private Map<String, Object> vendorToMap(Vendor v) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", v.getId().toString());
        map.put("code", v.getCode());
        map.put("name", v.getName());
        map.put("tax_code", v.getTaxCode());
        map.put("payment_terms", v.getPaymentTerms());
        map.put("credit_limit", v.getCreditLimit());
        map.put("score", v.getScore());
        map.put("is_blacklisted", v.getIsBlacklisted());
        return map;
    }

    private Map<String, Object> prToMap(PurchaseRequisition pr) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", pr.getId().toString());
        map.put("pr_no", pr.getPrNo());
        map.put("status", pr.getStatus());
        map.put("description", pr.getDescription());
        map.put("total_amount", pr.getTotalAmount());
        map.put("created_at", pr.getCreatedAt().toString());
        map.put("lines", pr.getLines().stream().map(l -> Map.of(
                "item_id", l.getItemId().toString(),
                "qty", l.getQty(),
                "est_unit_price", l.getEstUnitPrice(),
                "total_price", l.getTotalPrice()
        )).toList());
        return map;
    }

    private Map<String, Object> poToMap(PurchaseOrder po) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", po.getId().toString());
        map.put("po_no", po.getPoNo());
        map.put("status", po.getStatus());
        map.put("vendor_id", po.getVendorId().toString());
        map.put("subtotal", po.getSubtotal());
        map.put("tax_amount", po.getTaxAmount());
        map.put("total_amount", po.getTotalAmount());
        map.put("created_at", po.getCreatedAt().toString());
        map.put("lines", po.getLines().stream().map(l -> Map.of(
                "id", l.getId().toString(),
                "item_id", l.getItemId().toString(),
                "qty", l.getQty(),
                "unit_price", l.getUnitPrice(),
                "total_price", l.getTotalPrice(),
                "qty_received", l.getQtyReceived()
        )).toList());
        return map;
    }

    private Map<String, Object> grnToMap(GoodsReceipt grn) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", grn.getId().toString());
        map.put("grn_no", grn.getGrnNo());
        map.put("status", grn.getStatus());
        map.put("po_id", grn.getPoId().toString());
        map.put("created_at", grn.getCreatedAt().toString());
        return map;
    }

    private Map<String, Object> invoiceToMap(VendorInvoice inv) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", inv.getId().toString());
        map.put("invoice_number", inv.getInvoiceNumber());
        map.put("status", inv.getStatus());
        map.put("matching_ok", inv.getMatchingOk());
        map.put("total_amount", inv.getTotalAmount());
        map.put("created_at", inv.getCreatedAt().toString());
        return map;
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(val.toString());
    }
}
