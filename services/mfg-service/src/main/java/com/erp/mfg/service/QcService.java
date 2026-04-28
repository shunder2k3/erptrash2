package com.erp.mfg.service;

import com.erp.mfg.domain.QcInspection;
import com.erp.mfg.repository.QcInspectionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service @RequiredArgsConstructor
public class QcService {
    private final QcInspectionRepository repo;

    @Transactional
    public QcInspection create(UUID orgId, String refType, UUID refId, UUID itemId,
                               BigDecimal qtyInspected, BigDecimal qtyPassed, BigDecimal qtyFailed,
                               String result, String notes, UUID inspectorId) {
        var qc = QcInspection.builder()
                .orgId(orgId).refType(refType).refId(refId).itemId(itemId)
                .inspectDate(LocalDate.now())
                .qtyInspected(qtyInspected).qtyPassed(qtyPassed).qtyFailed(qtyFailed)
                .result(result).notes(notes).inspectorId(inspectorId)
                .build();
        return repo.save(qc);
    }

    public List<QcInspection> listByRef(String refType, UUID refId) {
        return repo.findByRefTypeAndRefId(refType, refId);
    }
}
