package com.erp.crm.service;

import com.erp.crm.domain.*;
import com.erp.crm.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SalesOrderService {

    private final SalesOrderRepository soRepo;
    private final CustomerService customerService;
    private final StringRedisTemplate redis;

    public record SOLineInput(UUID itemId, BigDecimal qty, UUID uomId,
                              BigDecimal unitPrice, BigDecimal discountPct, BigDecimal taxPct) {}

    @Transactional
    public SalesOrder create(UUID orgId, UUID customerId, UUID warehouseId,
                             UUID salesRepId, UUID createdBy, String notes, List<SOLineInput> lineInputs) {
        // Generate SO number
        String key = "seq:" + orgId + ":SO";
        Long seq = redis.opsForValue().increment(key);
        String soNo = String.format("SO-%d-%05d", LocalDate.now().getYear(), seq);

        var so = SalesOrder.builder()
                .orgId(orgId)
                .soNo(soNo)
                .customerId(customerId)
                .warehouseId(warehouseId)
                .salesRepId(salesRepId)
                .createdBy(createdBy)
                .notes(notes)
                .build();

        short lineNo = 1;
        BigDecimal totalTax = BigDecimal.ZERO;
        for (var input : lineInputs) {
            BigDecimal discount = input.discountPct != null ? input.discountPct : BigDecimal.ZERO;
            BigDecimal tax = input.taxPct != null ? input.taxPct : BigDecimal.TEN;
            BigDecimal lineTotal = input.qty.multiply(input.unitPrice)
                    .multiply(BigDecimal.ONE.subtract(discount.divide(BigDecimal.valueOf(100))));
            BigDecimal lineTax = lineTotal.multiply(tax.divide(BigDecimal.valueOf(100)));
            totalTax = totalTax.add(lineTax);

            var line = SOLine.builder()
                    .lineNo(lineNo++)
                    .itemId(input.itemId)
                    .qtyOrdered(input.qty)
                    .uomId(input.uomId)
                    .unitPrice(input.unitPrice)
                    .discountPct(discount)
                    .taxPct(tax)
                    .lineTotal(lineTotal)
                    .build();
            so.addLine(line);
        }

        so.setTaxAmount(totalTax);
        so.recalculateTotals();

        // Credit check (warning only, don't block here)
        var creditCheck = customerService.checkCredit(customerId, so.getTotalAmount());
        if (!creditCheck.allowed()) {
            log.warn("SO {} credit check warning: {}", soNo, creditCheck.warning());
        }

        return soRepo.save(so);
    }

    public SalesOrder getById(UUID id) {
        return soRepo.findById(id).orElseThrow(() -> new RuntimeException("SO not found: " + id));
    }

    public Page<SalesOrder> list(UUID orgId, String status, int page, int size) {
        if (status != null && !status.isEmpty()) {
            return soRepo.findByOrgIdAndStatus(orgId, status, PageRequest.of(page, size));
        }
        return soRepo.findByOrgId(orgId, PageRequest.of(page, size));
    }

    @Transactional
    public SalesOrder approve(UUID soId, UUID approvedBy) {
        var so = getById(soId);
        if (!"draft".equals(so.getStatus())) {
            throw new RuntimeException("SO must be in draft status to approve");
        }
        so.setStatus("approved");
        so.setApprovedBy(approvedBy);
        so.setApprovedAt(java.time.Instant.now());
        return soRepo.save(so);
    }

    @Transactional
    public SalesOrder updateDeliveredQty(UUID soId, UUID itemId, BigDecimal qtyDelivered) {
        var so = getById(soId);
        so.getLines().stream()
                .filter(l -> l.getItemId().equals(itemId))
                .findFirst()
                .ifPresent(l -> l.setQtyDelivered(l.getQtyDelivered().add(qtyDelivered)));
        return soRepo.save(so);
    }
}
