package com.erp.pm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity @Table(name = "timesheets", schema = "pm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Timesheet {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "employee_id", nullable = false) private UUID employeeId;
    @Column(name = "project_id", nullable = false) private UUID projectId;
    @Column(name = "task_id") private UUID taskId;
    @Column(name = "work_date", nullable = false) private LocalDate workDate;
    @Column(nullable = false) private BigDecimal hours;
    @Builder.Default private Boolean billable = true;
    private String description;
    @Column(length = 20) @Builder.Default private String status = "draft";
    @Column(name = "approved_by") private UUID approvedBy;
    @Column(name = "created_at") @Builder.Default private Instant createdAt = Instant.now();
}
