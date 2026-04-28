package com.erp.crm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "delivery_orders", schema = "crm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DeliveryOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "do_no", nullable = false, unique = true, length = 30)
    private String doNo;

    @Column(name = "so_id", nullable = false)
    private UUID soId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "scheduled_date")
    private LocalDate scheduledDate;

    @Column(name = "shipped_date")
    private LocalDate shippedDate;

    @Column(name = "delivered_date")
    private LocalDate deliveredDate;

    @Column(length = 20)
    @Builder.Default
    private String status = "draft";

    @Column(length = 100)
    private String carrier;

    @Column(name = "tracking_no", length = 100)
    private String trackingNo;

    private String notes;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();
}
