package com.erp.crm.repository;

import com.erp.crm.domain.Commission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface CommissionRepository extends JpaRepository<Commission, UUID> {
    List<Commission> findBySalesRepIdAndPeriodMonth(UUID salesRepId, String periodMonth);
    List<Commission> findBySalesRepIdAndStatus(UUID salesRepId, String status);
}
