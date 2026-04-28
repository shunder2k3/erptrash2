package com.erp.hrm.service;

import com.erp.hrm.domain.*;
import com.erp.hrm.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * BR-HRM-003: Payroll calculation with Vietnamese social insurance rates.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayrollService {
    private final PayrollRunRepository runRepo;
    private final PayslipRepository slipRepo;
    private final EmployeeRepository empRepo;

    private static final BigDecimal BHXH_RATE = new BigDecimal("0.08");
    private static final BigDecimal BHYT_RATE = new BigDecimal("0.015");
    private static final BigDecimal BHTN_RATE = new BigDecimal("0.01");

    @Transactional
    public PayrollRun createRun(UUID orgId, String periodMonth) {
        runRepo.findByOrgIdAndPeriodMonth(orgId, periodMonth).ifPresent(r -> {
            throw new RuntimeException("Payroll already exists for " + periodMonth);
        });
        var run = PayrollRun.builder().orgId(orgId).periodMonth(periodMonth).runDate(LocalDate.now()).build();
        run = runRepo.save(run);

        List<Employee> activeEmps = empRepo.findByOrgIdAndStatus(orgId, "active");
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;

        for (Employee emp : activeEmps) {
            BigDecimal base = emp.getBaseSalary();
            BigDecimal gross = base; // simplified: no overtime/allowance calc here
            BigDecimal bhxh = base.multiply(BHXH_RATE).setScale(0, RoundingMode.HALF_UP);
            BigDecimal bhyt = base.multiply(BHYT_RATE).setScale(0, RoundingMode.HALF_UP);
            BigDecimal bhtn = base.multiply(BHTN_RATE).setScale(0, RoundingMode.HALF_UP);
            BigDecimal deductions = bhxh.add(bhyt).add(bhtn);
            BigDecimal net = gross.subtract(deductions);

            var slip = Payslip.builder()
                    .payrollRunId(run.getId()).employeeId(emp.getId())
                    .baseSalary(base).grossSalary(gross)
                    .bhxhEmp(bhxh).bhytEmp(bhyt).bhtnEmp(bhtn)
                    .totalDeductions(deductions).netSalary(net)
                    .build();
            slipRepo.save(slip);
            totalGross = totalGross.add(gross);
            totalNet = totalNet.add(net);
        }

        run.setTotalGross(totalGross);
        run.setTotalNet(totalNet);
        return runRepo.save(run);
    }

    public PayrollRun getById(UUID id) {
        return runRepo.findById(id).orElseThrow(() -> new RuntimeException("Payroll run not found: " + id));
    }

    public List<Payslip> getPayslips(UUID runId) {
        return slipRepo.findByPayrollRunId(runId);
    }

    @Transactional
    public PayrollRun approve(UUID runId, UUID approvedBy) {
        var run = getById(runId);
        if (!"draft".equals(run.getStatus())) throw new RuntimeException("Payroll not in draft status");
        run.setStatus("approved");
        run.setApprovedBy(approvedBy);
        run.setApprovedAt(java.time.Instant.now());
        return runRepo.save(run);
    }
}
