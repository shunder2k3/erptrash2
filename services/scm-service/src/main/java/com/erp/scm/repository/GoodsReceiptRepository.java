package com.erp.scm.repository;

import com.erp.scm.domain.GoodsReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt, UUID> {
}
