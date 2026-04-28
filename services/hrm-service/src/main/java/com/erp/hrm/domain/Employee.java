package com.erp.hrm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "employees", schema = "hrm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Employee {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "org_id", nullable = false) private UUID orgId;
    @Column(name = "emp_code", nullable = false, length = 20) private String empCode;
    @Column(name = "user_id") private UUID userId;
    @Column(name = "full_name", nullable = false, length = 200) private String fullName;
    @Column(name = "national_id", length = 20) private String nationalId;
    private LocalDate dob;
    @Column(length = 1) private String gender;
    @Column(length = 20) private String phone;
    @Column(length = 200) private String email;
    @Column(name = "dept_id") private UUID deptId;
    @Column(name = "position_id") private UUID positionId;
    @Column(name = "manager_id") private UUID managerId;
    @Column(name = "contract_type", nullable = false, length = 20) @Builder.Default private String contractType = "fulltime";
    @Column(name = "start_date", nullable = false) @Builder.Default private LocalDate startDate = LocalDate.now();
    @Column(name = "end_date") private LocalDate endDate;
    @Column(name = "base_salary", nullable = false) @Builder.Default private BigDecimal baseSalary = BigDecimal.ZERO;
    @Column(name = "bank_account", length = 30) private String bankAccount;
    @Column(name = "bank_name", length = 100) private String bankName;
    @Column(length = 20) @Builder.Default private String status = "active";
    @Column(name = "created_at") @Builder.Default private Instant createdAt = Instant.now();
}
