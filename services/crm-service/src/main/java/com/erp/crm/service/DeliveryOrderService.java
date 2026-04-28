package com.erp.crm.service;

import com.erp.crm.domain.DeliveryOrder;
import com.erp.crm.domain.SalesOrder;
import com.erp.crm.repository.DeliveryOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryOrderService {

    private final DeliveryOrderRepository doRepo;
    private final SalesOrderService soService;
    private final StringRedisTemplate redis;

    @Transactional
    public DeliveryOrder createFromSO(UUID soId, UUID orgId, UUID createdBy) {
        var so = soService.getById(soId);
        if (!"approved".equals(so.getStatus())) {
            throw new RuntimeException("SO must be approved to create DO");
        }

        String key = "seq:" + orgId + ":DO";
        Long seq = redis.opsForValue().increment(key);
        String doNo = String.format("DO-%d-%05d", LocalDate.now().getYear(), seq);

        var deliveryOrder = DeliveryOrder.builder()
                .orgId(orgId)
                .doNo(doNo)
                .soId(soId)
                .customerId(so.getCustomerId())
                .scheduledDate(so.getDeliveryDate())
                .createdBy(createdBy)
                .build();

        return doRepo.save(deliveryOrder);
    }

    public DeliveryOrder getById(UUID id) {
        return doRepo.findById(id).orElseThrow(() -> new RuntimeException("DO not found: " + id));
    }

    @Transactional
    public DeliveryOrder ship(UUID doId) {
        var deliveryOrder = getById(doId);
        deliveryOrder.setStatus("shipped");
        deliveryOrder.setShippedDate(LocalDate.now());
        return doRepo.save(deliveryOrder);
    }

    @Transactional
    public DeliveryOrder confirmDelivery(UUID doId) {
        var deliveryOrder = getById(doId);
        deliveryOrder.setStatus("delivered");
        deliveryOrder.setDeliveredDate(LocalDate.now());
        return doRepo.save(deliveryOrder);
    }
}
