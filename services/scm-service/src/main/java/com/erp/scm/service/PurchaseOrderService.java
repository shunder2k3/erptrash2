package com.erp.scm.service;

import com.erp.scm.domain.*;
import com.erp.scm.repository.PurchaseOrderRepository;
import com.erp.scm.repository.PurchaseRequisitionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseOrderService {

    private final PurchaseOrderRepository poRepo;
    private final PurchaseRequisitionRepository prRepo;
    private final StringRedisTemplate redis;

    /**
     * Create PO from an approved PR.
     * Copies PR lines into PO lines with pricing.
     */
    @Transactional
    public PurchaseOrder createFromPR(UUID prId, UUID vendorId, UUID orgId) {
        PurchaseRequisition pr = prRepo.findById(prId)
                .orElseThrow(() -> new IllegalArgumentException("PR not found: " + prId));

        if (!"approved".equals(pr.getStatus())) {
            throw new IllegalStateException("PR must be approved before creating PO. Current: " + pr.getStatus());
        }

        String poNo = generatePONo(orgId);

        PurchaseOrder po = PurchaseOrder.builder()
                .orgId(orgId)
                .poNo(poNo)
                .prId(prId)
                .vendorId(vendorId != null ? vendorId : pr.getVendorId())
                .build();

        short lineNo = 1;
        for (PRLine prLine : pr.getLines()) {
            BigDecimal totalPrice = prLine.getQty().multiply(prLine.getEstUnitPrice());
            POLine poLine = POLine.builder()
                    .lineNo(lineNo++)
                    .itemId(prLine.getItemId())
                    .qty(prLine.getQty())
                    .unitPrice(prLine.getEstUnitPrice())
                    .totalPrice(totalPrice)
                    .description(prLine.getDescription())
                    .build();
            po.addLine(poLine);
        }

        po.recalculateTotal();

        log.info("Created PO {} from PR {} | total={}", poNo, pr.getPrNo(), po.getTotalAmount());
        return poRepo.save(po);
    }

    /**
     * BR-SCM-001: Approve PO with amount threshold checks
     */
    @Transactional
    public PurchaseOrder approve(UUID poId, UUID approvedBy) {
        PurchaseOrder po = poRepo.findById(poId)
                .orElseThrow(() -> new IllegalArgumentException("PO not found: " + poId));

        if (!"draft".equals(po.getStatus())) {
            throw new IllegalStateException("Only draft POs can be approved. Current: " + po.getStatus());
        }

        // BR-SCM-001: Amount threshold checks could go here
        // e.g., if total > 500M → requires CFO approval

        po.setStatus("approved");
        po.setApprovedBy(approvedBy);
        po.setApprovedAt(Instant.now());

        log.info("Approved PO {} | total={}", po.getPoNo(), po.getTotalAmount());
        return poRepo.save(po);
    }

    @Transactional(readOnly = true)
    public PurchaseOrder getById(UUID id) {
        return poRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("PO not found: " + id));
    }

    @Transactional(readOnly = true)
    public Page<PurchaseOrder> list(UUID orgId, String status, int page, int size) {
        if (status != null && !status.isEmpty()) {
            return poRepo.findByOrgIdAndStatus(orgId, status, PageRequest.of(page, size));
        }
        return poRepo.findByOrgId(orgId, PageRequest.of(page, size));
    }

    private String generatePONo(UUID orgId) {
        String key = "seq:" + orgId + ":PO";
        Long seq = redis.opsForValue().increment(key);
        int year = LocalDate.now().getYear();
        return String.format("PO-%d-%05d", year, seq);
    }
}
