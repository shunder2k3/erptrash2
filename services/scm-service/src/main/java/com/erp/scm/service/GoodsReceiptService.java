package com.erp.scm.service;

import com.erp.scm.domain.*;
import com.erp.scm.grpc.client.WmsGrpcClient;
import com.erp.scm.repository.GoodsReceiptRepository;
import com.erp.scm.repository.POLineRepository;
import com.erp.scm.repository.PurchaseOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GoodsReceiptService {

    private final GoodsReceiptRepository grnRepo;
    private final PurchaseOrderRepository poRepo;
    private final POLineRepository poLineRepo;
    private final WmsGrpcClient wmsClient;
    private final StringRedisTemplate redis;

    public record GRNLineInput(UUID poLineId, UUID itemId, BigDecimal qtyReceived, String lotNumber, UUID warehouseId) {}

    /**
     * Create GRN from a PO.
     */
    @Transactional
    public GoodsReceipt create(UUID poId, UUID orgId, UUID receivedBy, List<GRNLineInput> lineInputs) {
        PurchaseOrder po = poRepo.findById(poId)
                .orElseThrow(() -> new IllegalArgumentException("PO not found: " + poId));

        if (!"approved".equals(po.getStatus())) {
            throw new IllegalStateException("PO must be approved. Current: " + po.getStatus());
        }

        String grnNo = generateGRNNo(orgId);

        GoodsReceipt grn = GoodsReceipt.builder()
                .orgId(orgId)
                .grnNo(grnNo)
                .poId(poId)
                .receivedBy(receivedBy)
                .build();

        for (var input : lineInputs) {
            // Validate qty doesn't exceed PO line
            POLine poLine = poLineRepo.findById(input.poLineId())
                    .orElseThrow(() -> new IllegalArgumentException("PO Line not found: " + input.poLineId()));

            BigDecimal maxAllowed = poLine.getQty().subtract(poLine.getQtyReceived());
            if (input.qtyReceived().compareTo(maxAllowed) > 0) {
                throw new IllegalStateException("Qty received (" + input.qtyReceived() +
                        ") exceeds remaining qty (" + maxAllowed + ") for PO line " + poLine.getLineNo());
            }

            GRNLine line = GRNLine.builder()
                    .poLineId(input.poLineId())
                    .itemId(input.itemId())
                    .qtyReceived(input.qtyReceived())
                    .qtyAccepted(input.qtyReceived()) // default all accepted
                    .lotNumber(input.lotNumber())
                    .warehouseId(input.warehouseId())
                    .build();
            grn.addLine(line);
        }

        log.info("Created GRN {} for PO {}", grnNo, po.getPoNo());
        return grnRepo.save(grn);
    }

    /**
     * Post GRN: triggers WMS.StockIn for each line and updates PO line qty_received.
     * Cross-service call to wms-service via gRPC.
     */
    @Transactional
    public GoodsReceipt post(UUID grnId) {
        GoodsReceipt grn = grnRepo.findById(grnId)
                .orElseThrow(() -> new IllegalArgumentException("GRN not found: " + grnId));

        if (!"draft".equals(grn.getStatus())) {
            throw new IllegalStateException("Only draft GRNs can be posted. Current: " + grn.getStatus());
        }

        PurchaseOrder po = poRepo.findById(grn.getPoId())
                .orElseThrow(() -> new IllegalStateException("PO not found for GRN"));

        for (GRNLine line : grn.getLines()) {
            // Call WMS.StockIn for each line
            try {
                POLine poLine = poLineRepo.findById(line.getPoLineId())
                        .orElseThrow(() -> new IllegalStateException("PO Line not found"));

                Map<String, Object> stockInResult = wmsClient.stockIn(
                        grn.getOrgId().toString(),
                        line.getWarehouseId().toString(),
                        line.getItemId().toString(),
                        line.getQtyReceived().doubleValue(),
                        poLine.getUnitPrice().doubleValue(),
                        "SCM",
                        grnId.toString()
                );
                log.info("WMS StockIn for GRN line: item={}, qty={}, result={}",
                        line.getItemId(), line.getQtyReceived(), stockInResult);
            } catch (Exception e) {
                log.error("Failed to call WMS.StockIn for item {}: {}", line.getItemId(), e.getMessage());
                throw new RuntimeException("WMS StockIn failed: " + e.getMessage(), e);
            }

            // Update PO line qty_received
            POLine poLine = poLineRepo.findById(line.getPoLineId()).orElse(null);
            if (poLine != null) {
                poLine.setQtyReceived(poLine.getQtyReceived().add(line.getQtyReceived()));
                poLineRepo.save(poLine);
            }
        }

        grn.setStatus("posted");
        grn.setPostedAt(Instant.now());

        log.info("Posted GRN {} → WMS StockIn completed", grn.getGrnNo());
        return grnRepo.save(grn);
    }

    @Transactional(readOnly = true)
    public GoodsReceipt getById(UUID id) {
        return grnRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("GRN not found: " + id));
    }

    private String generateGRNNo(UUID orgId) {
        String key = "seq:" + orgId + ":GRN";
        Long seq = redis.opsForValue().increment(key);
        int year = LocalDate.now().getYear();
        return String.format("GRN-%d-%05d", year, seq);
    }
}
