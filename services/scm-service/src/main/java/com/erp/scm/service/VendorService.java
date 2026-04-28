package com.erp.scm.service;

import com.erp.scm.domain.Vendor;
import com.erp.scm.repository.VendorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VendorService {

    private final VendorRepository vendorRepo;

    @Transactional
    public Vendor create(UUID orgId, String code, String name, String taxCode, Short paymentTerms, BigDecimal creditLimit) {
        if (vendorRepo.existsByOrgIdAndCode(orgId, code)) {
            throw new IllegalArgumentException("Vendor code already exists: " + code);
        }

        Vendor vendor = Vendor.builder()
                .orgId(orgId)
                .code(code)
                .name(name)
                .taxCode(taxCode)
                .paymentTerms(paymentTerms != null ? paymentTerms : 30)
                .creditLimit(creditLimit != null ? creditLimit : BigDecimal.ZERO)
                .build();

        return vendorRepo.save(vendor);
    }

    @Transactional(readOnly = true)
    public Vendor getById(UUID id) {
        return vendorRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vendor not found: " + id));
    }

    @Transactional(readOnly = true)
    public Page<Vendor> listByOrg(UUID orgId, int page, int size) {
        return vendorRepo.findByOrgIdAndIsActiveTrue(orgId, PageRequest.of(page, size));
    }

    /**
     * BR-SCM-003: Vendor Scoring
     * VendorScore = Quality(40%) + Delivery(35%) + Price(25%)
     * Score < 40 after 3 evaluations → auto-blacklist
     */
    @Transactional
    public Vendor evaluateVendor(UUID vendorId, double qualityScore, double deliveryScore, double priceScore) {
        Vendor vendor = getById(vendorId);

        double weightedScore = qualityScore * 0.40 + deliveryScore * 0.35 + priceScore * 0.25;
        BigDecimal newScore = BigDecimal.valueOf(weightedScore).setScale(2, RoundingMode.HALF_UP);

        // Running average
        int count = vendor.getEvalCount() + 1;
        BigDecimal avgScore = vendor.getScore()
                .multiply(BigDecimal.valueOf(count - 1))
                .add(newScore)
                .divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);

        vendor.setScore(avgScore);
        vendor.setEvalCount((short) count);

        // Auto-blacklist if score < 40 after 3 evaluations
        if (count >= 3 && avgScore.compareTo(BigDecimal.valueOf(40)) < 0) {
            vendor.setIsBlacklisted(true);
            log.warn("Vendor {} auto-blacklisted: score={}, eval_count={}", vendor.getCode(), avgScore, count);
        }

        return vendorRepo.save(vendor);
    }
}
