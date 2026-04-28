package com.erp.hrm.repository;

import com.erp.hrm.domain.Employee;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {
    Page<Employee> findByOrgId(UUID orgId, Pageable pageable);
    Page<Employee> findByOrgIdAndStatus(UUID orgId, String status, Pageable pageable);
    List<Employee> findByOrgIdAndStatus(UUID orgId, String status);
    List<Employee> findByDeptId(UUID deptId);
}
