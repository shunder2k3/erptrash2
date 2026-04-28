package com.erp.mfg.repository;

import com.erp.mfg.domain.BillOfMaterials;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface BomRepository extends JpaRepository<BillOfMaterials, UUID> {
    Optional<BillOfMaterials> findByFinishedItemIdAndIsActiveTrue(UUID finishedItemId);
}
