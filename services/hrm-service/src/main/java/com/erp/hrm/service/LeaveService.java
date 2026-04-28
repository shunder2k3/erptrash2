package com.erp.hrm.service;

import com.erp.hrm.domain.LeaveRequest;
import com.erp.hrm.repository.LeaveRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaveService {
    private final LeaveRequestRepository repo;

    @Transactional
    public LeaveRequest create(UUID employeeId, String leaveType, LocalDate from, LocalDate to, String reason) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        var req = LeaveRequest.builder()
                .employeeId(employeeId).leaveType(leaveType)
                .fromDate(from).toDate(to).days(BigDecimal.valueOf(days)).reason(reason)
                .build();
        return repo.save(req);
    }

    public LeaveRequest getById(UUID id) {
        return repo.findById(id).orElseThrow(() -> new RuntimeException("Leave not found: " + id));
    }

    public Page<LeaveRequest> list(UUID employeeId, int page, int size) {
        return repo.findByEmployeeId(employeeId, PageRequest.of(page, size));
    }

    @Transactional
    public LeaveRequest approve(UUID id, UUID approvedBy) {
        var req = getById(id);
        req.setStatus("approved");
        req.setApprovedBy(approvedBy);
        req.setApprovedAt(java.time.Instant.now());
        return repo.save(req);
    }

    @Transactional
    public LeaveRequest reject(UUID id, UUID rejectedBy) {
        var req = getById(id);
        req.setStatus("rejected");
        req.setApprovedBy(rejectedBy);
        return repo.save(req);
    }
}
