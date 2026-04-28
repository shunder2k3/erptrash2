package com.erp.pm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Entity @Table(name = "projects", schema = "pm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Project {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "org_id", nullable = false) private UUID orgId;
    @Column(nullable = false, length = 30) private String code;
    @Column(nullable = false, length = 300) private String name;
    @Column(name = "project_type", length = 20) @Builder.Default private String projectType = "internal";
    @Column(name = "customer_id") private UUID customerId;
    @Column(name = "billing_model", length = 20) @Builder.Default private String billingModel = "time_material";
    @Builder.Default private BigDecimal budget = BigDecimal.ZERO;
    @Column(name = "actual_cost") @Builder.Default private BigDecimal actualCost = BigDecimal.ZERO;
    @Column(name = "start_date") private LocalDate startDate;
    @Column(name = "end_date") private LocalDate endDate;
    @Column(length = 20) @Builder.Default private String status = "draft";
    @Column(name = "manager_id") private UUID managerId;
    @Column(name = "created_at") @Builder.Default private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default private List<ProjectPhase> phases = new ArrayList<>();

    public void addPhase(ProjectPhase p) { p.setProject(this); phases.add(p); }

    /** BR-PM-001: Budget control */
    public boolean isBudgetExceeded() { return actualCost.compareTo(budget) > 0; }
    public BigDecimal getBudgetRemaining() { return budget.subtract(actualCost); }
}
