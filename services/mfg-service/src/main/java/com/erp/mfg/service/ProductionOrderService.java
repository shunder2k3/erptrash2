package com.erp.mfg.service;

import com.erp.mfg.domain.*;
import com.erp.mfg.repository.*;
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
import java.util.List;
import java.util.UUID;

@Slf4j @Service @RequiredArgsConstructor
public class ProductionOrderService {
    private final ProductionOrderRepository moRepo;
    private final BomRepository bomRepo;
    private final StringRedisTemplate redis;

    public record BomComponentInput(UUID itemId, BigDecimal qty, UUID uomId, BigDecimal scrapFactor) {}

    @Transactional
    public BillOfMaterials createBom(UUID orgId, UUID finishedItemId, UUID uomId, List<BomComponentInput> components) {
        var bom = BillOfMaterials.builder().orgId(orgId).finishedItemId(finishedItemId).uomId(uomId).build();
        for (var c : components) {
            bom.addComponent(BomComponent.builder().itemId(c.itemId).qty(c.qty).uomId(c.uomId)
                    .scrapFactor(c.scrapFactor != null ? c.scrapFactor : BigDecimal.ZERO).build());
        }
        return bomRepo.save(bom);
    }

    public BillOfMaterials getBom(UUID id) {
        return bomRepo.findById(id).orElseThrow(() -> new RuntimeException("BOM not found: " + id));
    }

    @Transactional
    public ProductionOrder createMO(UUID orgId, UUID bomId, BigDecimal plannedQty,
                                     UUID warehouseId, LocalDate plannedStart, LocalDate plannedEnd, UUID createdBy) {
        var bom = getBom(bomId);
        String key = "seq:" + orgId + ":MO";
        Long seq = redis.opsForValue().increment(key);
        String moNo = String.format("MO-%d-%05d", LocalDate.now().getYear(), seq);

        var mo = ProductionOrder.builder()
                .orgId(orgId).moNo(moNo).bomId(bomId).finishedItemId(bom.getFinishedItemId())
                .plannedQty(plannedQty).warehouseId(warehouseId)
                .plannedStart(plannedStart).plannedEnd(plannedEnd).createdBy(createdBy)
                .build();
        return moRepo.save(mo);
    }

    public ProductionOrder getMO(UUID id) {
        return moRepo.findById(id).orElseThrow(() -> new RuntimeException("MO not found: " + id));
    }

    public Page<ProductionOrder> listMOs(UUID orgId, String status, int page, int size) {
        if (status != null && !status.isEmpty()) return moRepo.findByOrgIdAndStatus(orgId, status, PageRequest.of(page, size));
        return moRepo.findByOrgId(orgId, PageRequest.of(page, size));
    }

    @Transactional
    public ProductionOrder startMO(UUID moId) {
        var mo = getMO(moId);
        mo.setStatus("in_progress");
        mo.setActualStart(Instant.now());
        return moRepo.save(mo);
    }

    @Transactional
    public ProductionOrder completeMO(UUID moId, BigDecimal actualQty) {
        var mo = getMO(moId);
        mo.setStatus("completed");
        mo.setActualQty(actualQty);
        mo.setActualEnd(Instant.now());
        mo.setTotalCost(mo.getMaterialCost().add(mo.getLaborCost()).add(mo.getOverheadCost()));
        return moRepo.save(mo);
    }
}
