package com.erp.scm.service;

import com.erp.scm.domain.PRLine;
import com.erp.scm.domain.PurchaseRequisition;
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
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseRequisitionService {

    private final PurchaseRequisitionRepository prRepo;
    private final StringRedisTemplate redis;

    public record PRLineInput(UUID itemId, BigDecimal qty, BigDecimal estUnitPrice, String description) {}

    @Transactional
    public PurchaseRequisition create(UUID orgId, UUID vendorId, UUID requestedBy, String description, List<PRLineInput> lineInputs) {
        String prNo = generatePRNo(orgId);

        PurchaseRequisition pr = PurchaseRequisition.builder()
                .orgId(orgId)
                .prNo(prNo)
                .vendorId(vendorId)
                .requestedBy(requestedBy)
                .description(description)
                .build();

        short lineNo = 1;
        for (var input : lineInputs) {
            BigDecimal totalPrice = input.qty().multiply(input.estUnitPrice());
            PRLine line = PRLine.builder()
                    .lineNo(lineNo++)
                    .itemId(input.itemId())
                    .qty(input.qty())
                    .estUnitPrice(input.estUnitPrice())
                    .totalPrice(totalPrice)
                    .description(input.description())
                    .build();
            pr.addLine(line);
        }

        pr.recalculateTotal();
        log.info("Created PR {} | total={}", prNo, pr.getTotalAmount());
        return prRepo.save(pr);
    }

    @Transactional
    public PurchaseRequisition approve(UUID prId, UUID approvedBy) {
        PurchaseRequisition pr = prRepo.findById(prId)
                .orElseThrow(() -> new IllegalArgumentException("PR not found: " + prId));

        if (!"draft".equals(pr.getStatus())) {
            throw new IllegalStateException("Only draft PRs can be approved. Current: " + pr.getStatus());
        }

        pr.setStatus("approved");
        pr.setApprovedBy(approvedBy);
        pr.setApprovedAt(Instant.now());

        log.info("Approved PR {} by {}", pr.getPrNo(), approvedBy);
        return prRepo.save(pr);
    }

    @Transactional(readOnly = true)
    public PurchaseRequisition getById(UUID id) {
        return prRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("PR not found: " + id));
    }

    @Transactional(readOnly = true)
    public Page<PurchaseRequisition> list(UUID orgId, String status, int page, int size) {
        if (status != null && !status.isEmpty()) {
            return prRepo.findByOrgIdAndStatus(orgId, status, PageRequest.of(page, size));
        }
        return prRepo.findByOrgId(orgId, PageRequest.of(page, size));
    }

    private String generatePRNo(UUID orgId) {
        String key = "seq:" + orgId + ":PR";
        Long seq = redis.opsForValue().increment(key);
        int year = LocalDate.now().getYear();
        return String.format("PR-%d-%05d", year, seq);
    }
}
