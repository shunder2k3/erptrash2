package com.erp.scm.repository;

import com.erp.scm.domain.PurchaseRequisition;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface PurchaseRequisitionRepository extends JpaRepository<PurchaseRequisition, UUID> {
    Page<PurchaseRequisition> findByOrgId(UUID orgId, Pageable pageable);
    Page<PurchaseRequisition> findByOrgIdAndStatus(UUID orgId, String status, Pageable pageable);
}
