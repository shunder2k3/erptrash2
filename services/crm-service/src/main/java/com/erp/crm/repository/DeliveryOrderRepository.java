package com.erp.crm.repository;

import com.erp.crm.domain.DeliveryOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface DeliveryOrderRepository extends JpaRepository<DeliveryOrder, UUID> {
    List<DeliveryOrder> findBySoId(UUID soId);
}
