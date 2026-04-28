package com.erp.mfg.repository;

import com.erp.mfg.domain.ProductionOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface ProductionOrderRepository extends JpaRepository<ProductionOrder, UUID> {
    Page<ProductionOrder> findByOrgIdAndStatus(UUID orgId, String status, Pageable pageable);
    Page<ProductionOrder> findByOrgId(UUID orgId, Pageable pageable);
}
