package com.erp.crm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "sales_leads", schema = "crm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SalesLead {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(length = 300)
    private String title;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "contact_name", length = 200)
    private String contactName;

    @Column(name = "contact_email", length = 200)
    private String contactEmail;

    @Column(length = 50)
    private String source;

    @Builder.Default
    private BigDecimal score = BigDecimal.ZERO;

    @Column(length = 30)
    @Builder.Default
    private String stage = "new";

    @Column(name = "est_value")
    private BigDecimal estValue;

    @Column(name = "expected_close")
    private LocalDate expectedClose;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "lost_reason")
    private String lostReason;

    private String notes;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();
}
