package com.erp.crm.service;

import com.erp.crm.domain.SalesLead;
import com.erp.crm.repository.SalesLeadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SalesLeadService {

    private final SalesLeadRepository repo;

    @Transactional
    public SalesLead create(UUID orgId, String title, String contactName, String contactEmail,
                            String source, BigDecimal estValue, LocalDate expectedClose, UUID ownerId) {
        var lead = SalesLead.builder()
                .orgId(orgId).title(title).contactName(contactName).contactEmail(contactEmail)
                .source(source).estValue(estValue).expectedClose(expectedClose).ownerId(ownerId)
                .build();
        return repo.save(lead);
    }

    public SalesLead getById(UUID id) {
        return repo.findById(id).orElseThrow(() -> new RuntimeException("Lead not found: " + id));
    }

    public Page<SalesLead> list(UUID orgId, String stage, int page, int size) {
        if (stage != null && !stage.isEmpty()) {
            return repo.findByOrgIdAndStage(orgId, stage, PageRequest.of(page, size));
        }
        return repo.findByOrgId(orgId, PageRequest.of(page, size));
    }

    @Transactional
    public SalesLead updateStage(UUID id, String newStage) {
        var lead = getById(id);
        lead.setStage(newStage);
        return repo.save(lead);
    }
}
