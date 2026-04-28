package com.erp.mfg.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "qc_inspections", schema = "mfg")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class QcInspection {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "org_id", nullable = false) private UUID orgId;
    @Column(name = "ref_type", nullable = false, length = 30) private String refType;
    @Column(name = "ref_id", nullable = false) private UUID refId;
    @Column(name = "item_id", nullable = false) private UUID itemId;
    @Column(name = "lot_id") private UUID lotId;
    @Column(name = "inspect_date") private java.time.LocalDate inspectDate;
    @Column(name = "qty_inspected") private BigDecimal qtyInspected;
    @Column(name = "qty_passed") private BigDecimal qtyPassed;
    @Column(name = "qty_failed") private BigDecimal qtyFailed;
    @Column(nullable = false, length = 20) @Builder.Default private String result = "pass";
    private String notes;
    @Column(name = "inspector_id") private UUID inspectorId;
    @Column(name = "created_at") @Builder.Default private Instant createdAt = Instant.now();
}
