package com.erp.crm.repository;

import com.erp.crm.domain.SalesLead;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface SalesLeadRepository extends JpaRepository<SalesLead, UUID> {
    Page<SalesLead> findByOrgId(UUID orgId, Pageable pageable);
    Page<SalesLead> findByOrgIdAndStage(UUID orgId, String stage, Pageable pageable);
    Page<SalesLead> findByOwnerId(UUID ownerId, Pageable pageable);
}
