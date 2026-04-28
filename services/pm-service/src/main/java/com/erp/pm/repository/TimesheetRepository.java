package com.erp.pm.repository;

import com.erp.pm.domain.Timesheet;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface TimesheetRepository extends JpaRepository<Timesheet, UUID> {
    Page<Timesheet> findByProjectId(UUID projectId, Pageable pageable);
    Page<Timesheet> findByEmployeeId(UUID employeeId, Pageable pageable);
}
