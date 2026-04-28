package com.erp.hrm.service;

import com.erp.hrm.domain.Employee;
import com.erp.hrm.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmployeeService {
    private final EmployeeRepository repo;

    @Transactional
    public Employee create(UUID orgId, String empCode, String fullName, String nationalId,
                           UUID deptId, UUID positionId, String contractType,
                           BigDecimal baseSalary, String email, String phone) {
        var emp = Employee.builder()
                .orgId(orgId).empCode(empCode).fullName(fullName).nationalId(nationalId)
                .deptId(deptId).positionId(positionId)
                .contractType(contractType != null ? contractType : "fulltime")
                .baseSalary(baseSalary != null ? baseSalary : BigDecimal.ZERO)
                .email(email).phone(phone)
                .build();
        return repo.save(emp);
    }

    public Employee getById(UUID id) {
        return repo.findById(id).orElseThrow(() -> new RuntimeException("Employee not found: " + id));
    }

    public Page<Employee> list(UUID orgId, String status, int page, int size) {
        if (status != null && !status.isEmpty()) {
            return repo.findByOrgIdAndStatus(orgId, status, PageRequest.of(page, size));
        }
        return repo.findByOrgId(orgId, PageRequest.of(page, size));
    }

    @Transactional
    public Employee terminate(UUID id) {
        var emp = getById(id);
        emp.setStatus("terminated");
        emp.setEndDate(LocalDate.now());
        return repo.save(emp);
    }
}
