package com.erp.scm.repository;

import com.erp.scm.domain.POLine;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface POLineRepository extends JpaRepository<POLine, UUID> {
    List<POLine> findByPurchaseOrderId(UUID poId);
}
