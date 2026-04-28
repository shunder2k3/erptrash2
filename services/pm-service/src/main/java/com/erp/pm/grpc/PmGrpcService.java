package com.erp.pm.grpc;

import com.erp.pm.domain.*;
import com.erp.pm.service.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Slf4j @GrpcService @RequiredArgsConstructor
public class PmGrpcService {
    private final ProjectService projectService;

    @SuppressWarnings("unchecked")
    public Map<String, Object> createProject(Map<String, Object> req) {
        List<String> phases = (List<String>) req.get("phases");
        var p = projectService.create(UUID.fromString((String) req.get("org_id")),
                (String) req.get("code"), (String) req.get("name"), (String) req.get("project_type"),
                req.get("customer_id") != null ? UUID.fromString((String) req.get("customer_id")) : null,
                (String) req.get("billing_model"),
                req.get("budget") != null ? toBD(req.get("budget")) : null,
                req.get("start_date") != null ? LocalDate.parse((String) req.get("start_date")) : null,
                req.get("end_date") != null ? LocalDate.parse((String) req.get("end_date")) : null,
                req.get("manager_id") != null ? UUID.fromString((String) req.get("manager_id")) : null,
                phases);
        return projectToMap(p);
    }

    public Map<String, Object> getProject(Map<String, Object> req) {
        return projectToMap(projectService.getById(UUID.fromString((String) req.get("id"))));
    }

    public Map<String, Object> listProjects(Map<String, Object> req) {
        var result = projectService.list(UUID.fromString((String) req.get("org_id")), (String) req.get("status"),
                req.get("page") != null ? ((Number) req.get("page")).intValue() : 0,
                req.get("size") != null ? ((Number) req.get("size")).intValue() : 20);
        return Map.of("projects", result.getContent().stream().map(this::projectToMap).toList(),
                "total", result.getTotalElements());
    }

    public Map<String, Object> logTime(Map<String, Object> req) {
        var ts = projectService.logTime(UUID.fromString((String) req.get("employee_id")),
                UUID.fromString((String) req.get("project_id")),
                req.get("task_id") != null ? UUID.fromString((String) req.get("task_id")) : null,
                LocalDate.parse((String) req.get("work_date")), toBD(req.get("hours")),
                req.get("billable") == null || Boolean.TRUE.equals(req.get("billable")),
                (String) req.get("description"));
        Map<String, Object> m = new HashMap<>();
        m.put("id", ts.getId().toString()); m.put("hours", ts.getHours()); m.put("status", ts.getStatus());
        return m;
    }

    public Map<String, Object> listTimesheets(Map<String, Object> req) {
        var result = projectService.listTimesheets(UUID.fromString((String) req.get("project_id")),
                req.get("page") != null ? ((Number) req.get("page")).intValue() : 0,
                req.get("size") != null ? ((Number) req.get("size")).intValue() : 20);
        return Map.of("timesheets", result.getContent().stream().map(t -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", t.getId().toString()); m.put("employee_id", t.getEmployeeId().toString());
            m.put("work_date", t.getWorkDate().toString()); m.put("hours", t.getHours());
            m.put("billable", t.getBillable());
            return m;
        }).toList(), "total", result.getTotalElements());
    }

    private Map<String, Object> projectToMap(Project p) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", p.getId().toString()); m.put("code", p.getCode()); m.put("name", p.getName());
        m.put("status", p.getStatus()); m.put("budget", p.getBudget()); m.put("actual_cost", p.getActualCost());
        m.put("budget_remaining", p.getBudgetRemaining());
        m.put("phases", p.getPhases().stream().map(ph -> Map.of(
                "id", ph.getId().toString(), "name", ph.getName(), "status", ph.getStatus()
        )).toList());
        return m;
    }

    private BigDecimal toBD(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(val.toString());
    }
}
