package com.erp.mfg.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity @Table(name = "production_orders", schema = "mfg")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProductionOrder {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "org_id", nullable = false) private UUID orgId;
    @Column(name = "mo_no", nullable = false, unique = true, length = 30) private String moNo;
    @Column(name = "bom_id", nullable = false) private UUID bomId;
    @Column(name = "finished_item_id", nullable = false) private UUID finishedItemId;
    @Column(name = "planned_qty", nullable = false) private BigDecimal plannedQty;
    @Column(name = "actual_qty") @Builder.Default private BigDecimal actualQty = BigDecimal.ZERO;
    @Column(name = "planned_start") private LocalDate plannedStart;
    @Column(name = "planned_end") private LocalDate plannedEnd;
    @Column(name = "actual_start") private Instant actualStart;
    @Column(name = "actual_end") private Instant actualEnd;
    @Column(name = "warehouse_id") private UUID warehouseId;
    @Column(name = "work_center_id") private UUID workCenterId;
    @Column(length = 20) @Builder.Default private String status = "draft";
    @Column(name = "so_id") private UUID soId;
    @Column(name = "material_cost") @Builder.Default private BigDecimal materialCost = BigDecimal.ZERO;
    @Column(name = "labor_cost") @Builder.Default private BigDecimal laborCost = BigDecimal.ZERO;
    @Column(name = "overhead_cost") @Builder.Default private BigDecimal overheadCost = BigDecimal.ZERO;
    @Column(name = "total_cost") @Builder.Default private BigDecimal totalCost = BigDecimal.ZERO;
    @Column(name = "je_id") private UUID jeId;
    @Column(name = "created_by") private UUID createdBy;
    @Column(name = "created_at") @Builder.Default private Instant createdAt = Instant.now();
}
