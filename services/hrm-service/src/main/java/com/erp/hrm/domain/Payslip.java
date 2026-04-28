package com.erp.hrm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity @Table(name = "payslips", schema = "hrm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Payslip {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "payroll_run_id", nullable = false) private UUID payrollRunId;
    @Column(name = "employee_id", nullable = false) private UUID employeeId;
    @Column(name = "base_salary") private BigDecimal baseSalary;
    @Builder.Default private BigDecimal allowances = BigDecimal.ZERO;
    @Column(name = "overtime_pay") @Builder.Default private BigDecimal overtimePay = BigDecimal.ZERO;
    @Builder.Default private BigDecimal commissions = BigDecimal.ZERO;
    @Builder.Default private BigDecimal bonuses = BigDecimal.ZERO;
    @Column(name = "gross_salary", nullable = false) private BigDecimal grossSalary;
    @Column(name = "bhxh_emp") @Builder.Default private BigDecimal bhxhEmp = BigDecimal.ZERO;
    @Column(name = "bhyt_emp") @Builder.Default private BigDecimal bhytEmp = BigDecimal.ZERO;
    @Column(name = "bhtn_emp") @Builder.Default private BigDecimal bhtnEmp = BigDecimal.ZERO;
    @Builder.Default private BigDecimal pit = BigDecimal.ZERO;
    @Column(name = "total_deductions") @Builder.Default private BigDecimal totalDeductions = BigDecimal.ZERO;
    @Column(name = "net_salary", nullable = false) private BigDecimal netSalary;
}
