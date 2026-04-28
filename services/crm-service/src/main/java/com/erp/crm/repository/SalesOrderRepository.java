package com.erp.crm.repository;

import com.erp.crm.domain.SalesOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, UUID> {
    Page<SalesOrder> findByOrgId(UUID orgId, Pageable pageable);
    Page<SalesOrder> findByOrgIdAndStatus(UUID orgId, String status, Pageable pageable);
    Page<SalesOrder> findByCustomerId(UUID customerId, Pageable pageable);
}
