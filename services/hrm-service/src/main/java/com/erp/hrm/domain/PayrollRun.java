package com.erp.hrm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "payroll_runs", schema = "hrm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PayrollRun {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "org_id", nullable = false) private UUID orgId;
    @Column(name = "period_month", nullable = false, length = 7) private String periodMonth;
    @Column(name = "run_date") private java.time.LocalDate runDate;
    @Column(length = 20) @Builder.Default private String status = "draft";
    @Column(name = "total_gross") @Builder.Default private BigDecimal totalGross = BigDecimal.ZERO;
    @Column(name = "total_net") @Builder.Default private BigDecimal totalNet = BigDecimal.ZERO;
    @Column(name = "je_id") private UUID jeId;
    @Column(name = "approved_by") private UUID approvedBy;
    @Column(name = "approved_at") private Instant approvedAt;
    @Column(name = "created_at") @Builder.Default private Instant createdAt = Instant.now();
}
