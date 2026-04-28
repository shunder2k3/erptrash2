package com.erp.mfg.grpc;

import com.erp.mfg.domain.*;
import com.erp.mfg.service.*;
import com.erp.mfg.service.ProductionOrderService.BomComponentInput;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Slf4j @GrpcService @RequiredArgsConstructor
public class MfgGrpcService {
    private final ProductionOrderService moService;
    private final QcService qcService;

    @SuppressWarnings("unchecked")
    public Map<String, Object> createBom(Map<String, Object> req) {
        List<Map<String, Object>> comps = (List<Map<String, Object>>) req.get("components");
        var bom = moService.createBom(UUID.fromString((String) req.get("org_id")),
                UUID.fromString((String) req.get("finished_item_id")),
                UUID.fromString((String) req.get("uom_id")),
                comps.stream().map(c -> new BomComponentInput(
                        UUID.fromString((String) c.get("item_id")), toBD(c.get("qty")),
                        UUID.fromString((String) c.get("uom_id")),
                        c.get("scrap_factor") != null ? toBD(c.get("scrap_factor")) : null
                )).toList());
        return bomToMap(bom);
    }
    public Map<String, Object> getBom(Map<String, Object> req) {
        return bomToMap(moService.getBom(UUID.fromString((String) req.get("id"))));
    }
    public Map<String, Object> createMO(Map<String, Object> req) {
        var mo = moService.createMO(UUID.fromString((String) req.get("org_id")),
                UUID.fromString((String) req.get("bom_id")), toBD(req.get("planned_qty")),
                req.get("warehouse_id") != null ? UUID.fromString((String) req.get("warehouse_id")) : null,
                req.get("planned_start") != null ? LocalDate.parse((String) req.get("planned_start")) : null,
                req.get("planned_end") != null ? LocalDate.parse((String) req.get("planned_end")) : null,
                req.get("created_by") != null ? UUID.fromString((String) req.get("created_by")) : null);
        return moToMap(mo);
    }
    public Map<String, Object> getMO(Map<String, Object> req) { return moToMap(moService.getMO(UUID.fromString((String) req.get("id")))); }
    public Map<String, Object> listMOs(Map<String, Object> req) {
        var result = moService.listMOs(UUID.fromString((String) req.get("org_id")), (String) req.get("status"),
                req.get("page") != null ? ((Number) req.get("page")).intValue() : 0,
                req.get("size") != null ? ((Number) req.get("size")).intValue() : 20);
        return Map.of("production_orders", result.getContent().stream().map(this::moToMap).toList(), "total", result.getTotalElements());
    }
    public Map<String, Object> startMO(Map<String, Object> req) { return moToMap(moService.startMO(UUID.fromString((String) req.get("id")))); }
    public Map<String, Object> completeMO(Map<String, Object> req) {
        return moToMap(moService.completeMO(UUID.fromString((String) req.get("id")), toBD(req.get("actual_qty"))));
    }
    public Map<String, Object> createQC(Map<String, Object> req) {
        var qc = qcService.create(UUID.fromString((String) req.get("org_id")), (String) req.get("ref_type"),
                UUID.fromString((String) req.get("ref_id")), UUID.fromString((String) req.get("item_id")),
                toBD(req.get("qty_inspected")), toBD(req.get("qty_passed")), toBD(req.get("qty_failed")),
                (String) req.get("result"), (String) req.get("notes"),
                req.get("inspector_id") != null ? UUID.fromString((String) req.get("inspector_id")) : null);
        Map<String, Object> m = new HashMap<>();
        m.put("id", qc.getId().toString()); m.put("result", qc.getResult()); m.put("qty_passed", qc.getQtyPassed());
        return m;
    }

    private Map<String, Object> bomToMap(BillOfMaterials b) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", b.getId().toString()); m.put("finished_item_id", b.getFinishedItemId().toString());
        m.put("version", b.getVersion());
        m.put("components", b.getComponents().stream().map(c -> Map.of(
                "item_id", c.getItemId().toString(), "qty", c.getQty())).toList());
        return m;
    }
    private Map<String, Object> moToMap(ProductionOrder mo) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", mo.getId().toString()); m.put("mo_no", mo.getMoNo()); m.put("status", mo.getStatus());
        m.put("planned_qty", mo.getPlannedQty()); m.put("actual_qty", mo.getActualQty());
        m.put("total_cost", mo.getTotalCost()); m.put("created_at", mo.getCreatedAt().toString());
        return m;
    }
    private BigDecimal toBD(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(val.toString());
    }
}
