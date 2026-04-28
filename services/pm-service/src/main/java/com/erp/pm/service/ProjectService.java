package com.erp.pm.service;

import com.erp.pm.domain.*;
import com.erp.pm.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service @RequiredArgsConstructor
public class ProjectService {
    private final ProjectRepository projectRepo;
    private final TimesheetRepository tsRepo;

    @Transactional
    public Project create(UUID orgId, String code, String name, String projectType,
                          UUID customerId, String billingModel, BigDecimal budget,
                          LocalDate startDate, LocalDate endDate, UUID managerId, List<String> phaseNames) {
        var project = Project.builder().orgId(orgId).code(code).name(name)
                .projectType(projectType != null ? projectType : "internal")
                .customerId(customerId).billingModel(billingModel != null ? billingModel : "time_material")
                .budget(budget != null ? budget : BigDecimal.ZERO)
                .startDate(startDate).endDate(endDate).managerId(managerId).build();
        if (phaseNames != null) {
            short seq = 1;
            for (String pn : phaseNames) {
                project.addPhase(ProjectPhase.builder().name(pn).seq(seq++).build());
            }
        }
        return projectRepo.save(project);
    }

    public Project getById(UUID id) {
        return projectRepo.findById(id).orElseThrow(() -> new RuntimeException("Project not found: " + id));
    }

    public Page<Project> list(UUID orgId, String status, int page, int size) {
        if (status != null) return projectRepo.findByOrgIdAndStatus(orgId, status, PageRequest.of(page, size));
        return projectRepo.findByOrgId(orgId, PageRequest.of(page, size));
    }

    @Transactional
    public Timesheet logTime(UUID employeeId, UUID projectId, UUID taskId, LocalDate workDate,
                             BigDecimal hours, boolean billable, String description) {
        var ts = Timesheet.builder().employeeId(employeeId).projectId(projectId).taskId(taskId)
                .workDate(workDate).hours(hours).billable(billable).description(description).build();
        ts = tsRepo.save(ts);
        // Update project actual cost
        var project = getById(projectId);
        project.setActualCost(project.getActualCost().add(hours.multiply(BigDecimal.valueOf(100)))); // simplified rate
        projectRepo.save(project);
        return ts;
    }

    public Page<Timesheet> listTimesheets(UUID projectId, int page, int size) {
        return tsRepo.findByProjectId(projectId, PageRequest.of(page, size));
    }
}
