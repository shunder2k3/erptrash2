package com.erp.hrm.grpc;

import com.erp.hrm.domain.*;
import com.erp.hrm.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Slf4j @GrpcService @RequiredArgsConstructor
public class HrmGrpcService {
    private final EmployeeService empService;
    private final LeaveService leaveService;
    private final PayrollService payrollService;

    public Map<String, Object> createEmployee(Map<String, Object> req) {
        var emp = empService.create(UUID.fromString((String) req.get("org_id")),
                (String) req.get("emp_code"), (String) req.get("full_name"), (String) req.get("national_id"),
                req.get("dept_id") != null ? UUID.fromString((String) req.get("dept_id")) : null,
                req.get("position_id") != null ? UUID.fromString((String) req.get("position_id")) : null,
                (String) req.get("contract_type"),
                req.get("base_salary") != null ? toBD(req.get("base_salary")) : null,
                (String) req.get("email"), (String) req.get("phone"));
        return empToMap(emp);
    }
    public Map<String, Object> getEmployee(Map<String, Object> req) {
        return empToMap(empService.getById(UUID.fromString((String) req.get("id"))));
    }
    public Map<String, Object> listEmployees(Map<String, Object> req) {
        UUID orgId = UUID.fromString((String) req.get("org_id"));
        String status = (String) req.get("status");
        int page = req.get("page") != null ? ((Number) req.get("page")).intValue() : 0;
        int size = req.get("size") != null ? ((Number) req.get("size")).intValue() : 20;
        var result = empService.list(orgId, status, page, size);
        return Map.of("employees", result.getContent().stream().map(this::empToMap).toList(),
                "total", result.getTotalElements());
    }

    public Map<String, Object> createLeave(Map<String, Object> req) {
        var leave = leaveService.create(UUID.fromString((String) req.get("employee_id")),
                (String) req.get("leave_type"),
                LocalDate.parse((String) req.get("from_date")), LocalDate.parse((String) req.get("to_date")),
                (String) req.get("reason"));
        return leaveToMap(leave);
    }
    public Map<String, Object> approveLeave(Map<String, Object> req) {
        return leaveToMap(leaveService.approve(UUID.fromString((String) req.get("id")),
                req.get("approved_by") != null ? UUID.fromString((String) req.get("approved_by")) : null));
    }

    public Map<String, Object> runPayroll(Map<String, Object> req) {
        var run = payrollService.createRun(UUID.fromString((String) req.get("org_id")), (String) req.get("period_month"));
        return payrollToMap(run);
    }
    public Map<String, Object> getPayroll(Map<String, Object> req) {
        return payrollToMap(payrollService.getById(UUID.fromString((String) req.get("id"))));
    }
    public Map<String, Object> approvePayroll(Map<String, Object> req) {
        return payrollToMap(payrollService.approve(UUID.fromString((String) req.get("id")),
                req.get("approved_by") != null ? UUID.fromString((String) req.get("approved_by")) : null));
    }
    public Map<String, Object> getPayslips(Map<String, Object> req) {
        var slips = payrollService.getPayslips(UUID.fromString((String) req.get("payroll_run_id")));
        return Map.of("payslips", slips.stream().map(s -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", s.getId().toString()); m.put("employee_id", s.getEmployeeId().toString());
            m.put("gross_salary", s.getGrossSalary()); m.put("net_salary", s.getNetSalary());
            m.put("total_deductions", s.getTotalDeductions());
            return m;
        }).toList());
    }

    // ─── Helpers ───
    private Map<String, Object> empToMap(Employee e) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", e.getId().toString()); m.put("emp_code", e.getEmpCode());
        m.put("full_name", e.getFullName()); m.put("status", e.getStatus());
        m.put("base_salary", e.getBaseSalary()); m.put("created_at", e.getCreatedAt().toString());
        return m;
    }
    private Map<String, Object> leaveToMap(LeaveRequest l) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", l.getId().toString()); m.put("leave_type", l.getLeaveType());
        m.put("from_date", l.getFromDate().toString()); m.put("to_date", l.getToDate().toString());
        m.put("days", l.getDays()); m.put("status", l.getStatus());
        return m;
    }
    private Map<String, Object> payrollToMap(PayrollRun r) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", r.getId().toString()); m.put("period_month", r.getPeriodMonth());
        m.put("status", r.getStatus()); m.put("total_gross", r.getTotalGross());
        m.put("total_net", r.getTotalNet());
        return m;
    }
    private BigDecimal toBD(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(val.toString());
    }
}
