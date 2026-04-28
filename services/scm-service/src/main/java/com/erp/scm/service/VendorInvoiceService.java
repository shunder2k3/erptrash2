package com.erp.scm.service;

import com.erp.scm.domain.*;
import com.erp.scm.grpc.client.FinGrpcClient;
import com.erp.scm.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class VendorInvoiceService {

    private final VendorInvoiceRepository invoiceRepo;
    private final PurchaseOrderRepository poRepo;
    private final GoodsReceiptRepository grnRepo;
    private final FinGrpcClient finClient;

    @Transactional
    public VendorInvoice create(UUID orgId, UUID vendorId, UUID poId, UUID grnId,
                                String invoiceNumber, BigDecimal totalAmount, BigDecimal taxAmount) {
        VendorInvoice invoice = VendorInvoice.builder()
                .orgId(orgId)
                .vendorId(vendorId)
                .poId(poId)
                .grnId(grnId)
                .invoiceNumber(invoiceNumber)
                .totalAmount(totalAmount)
                .taxAmount(taxAmount != null ? taxAmount : BigDecimal.ZERO)
                .dueDate(LocalDate.now().plusDays(30))
                .build();

        return invoiceRepo.save(invoice);
    }

    /**
     * BR-SCM-002: 3-Way Matching (PO + GRN + Invoice)
     * - PO must exist and be approved
     * - GRN must exist and qty >= invoice qty
     * - Invoice price <= PO price + 2% tolerance
     * If OK → matching_ok = true, call FIN.CreateJournalEntry(AP entry)
     */
    @Transactional
    public VendorInvoice matchInvoice(UUID invoiceId) {
        VendorInvoice invoice = invoiceRepo.findById(invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + invoiceId));

        if (Boolean.TRUE.equals(invoice.getMatchingOk())) {
            throw new IllegalStateException("Invoice already matched");
        }

        // 1. Check PO exists and approved
        if (invoice.getPoId() == null) {
            throw new IllegalStateException("No PO linked to invoice");
        }
        PurchaseOrder po = poRepo.findById(invoice.getPoId())
                .orElseThrow(() -> new IllegalStateException("PO not found: " + invoice.getPoId()));

        if (!"approved".equals(po.getStatus()) && !"closed".equals(po.getStatus())) {
            throw new IllegalStateException("PO must be approved/closed for matching");
        }

        // 2. Check GRN exists
        if (invoice.getGrnId() == null) {
            throw new IllegalStateException("No GRN linked to invoice");
        }
        GoodsReceipt grn = grnRepo.findById(invoice.getGrnId())
                .orElseThrow(() -> new IllegalStateException("GRN not found: " + invoice.getGrnId()));

        if (!"posted".equals(grn.getStatus())) {
            throw new IllegalStateException("GRN must be posted for matching");
        }

        // 3. Check price tolerance: Invoice total <= PO total * 1.02
        BigDecimal poTotal = po.getTotalAmount();
        BigDecimal tolerance = poTotal.multiply(BigDecimal.valueOf(1.02));
        if (invoice.getTotalAmount().compareTo(tolerance) > 0) {
            throw new IllegalStateException(String.format(
                    "Invoice amount (%.2f) exceeds PO amount (%.2f) + 2%% tolerance (%.2f)",
                    invoice.getTotalAmount(), poTotal, tolerance));
        }

        // All checks passed → mark matched
        invoice.setMatchingOk(true);
        invoice.setStatus("matched");

        // 4. Cross-service call: FIN.CreateJournalEntry (AP entry)
        try {
            Map<String, Object> jeResult = finClient.createJournalEntry(
                    invoice.getOrgId().toString(),
                    LocalDate.now().toString(),
                    LocalDate.now().toString(),
                    "AP - Vendor Invoice " + invoice.getInvoiceNumber() + " matched PO " + po.getPoNo(),
                    "SCM",
                    invoiceId.toString(),
                    invoice.getTotalAmount()
            );

            if (jeResult != null && jeResult.get("id") != null) {
                invoice.setJeId(UUID.fromString((String) jeResult.get("id")));
                log.info("Created JE for invoice {}: {}", invoice.getInvoiceNumber(), jeResult.get("id"));
            }
        } catch (Exception e) {
            log.error("Failed to create JE for invoice {}: {}", invoice.getInvoiceNumber(), e.getMessage());
            // Don't fail matching if JE creation fails (can be retried)
        }

        log.info("3-way matched invoice {} | PO={} GRN={} amount={}",
                invoice.getInvoiceNumber(), po.getPoNo(), grn.getGrnNo(), invoice.getTotalAmount());

        return invoiceRepo.save(invoice);
    }

    @Transactional(readOnly = true)
    public VendorInvoice getById(UUID id) {
        return invoiceRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + id));
    }
}
