package com.erp.mfg.repository;

import com.erp.mfg.domain.QcInspection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface QcInspectionRepository extends JpaRepository<QcInspection, UUID> {
    List<QcInspection> findByRefTypeAndRefId(String refType, UUID refId);
}
