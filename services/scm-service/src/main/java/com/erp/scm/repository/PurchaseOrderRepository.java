package com.erp.scm.repository;

import com.erp.scm.domain.PurchaseOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {
    Page<PurchaseOrder> findByOrgId(UUID orgId, Pageable pageable);
    Page<PurchaseOrder> findByOrgIdAndStatus(UUID orgId, String status, Pageable pageable);
}
