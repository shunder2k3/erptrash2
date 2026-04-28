package com.erp.fin.grpc;

import com.erp.fin.domain.ChartOfAccount;
import com.erp.fin.domain.ChartOfAccount.AccountType;
import com.erp.fin.domain.JournalEntry;
import com.erp.fin.service.BudgetService;
import com.erp.fin.service.ChartOfAccountService;
import com.erp.fin.service.JournalEntryService;
import com.erp.fin.service.JournalEntryService.CreateJEInput;

import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import com.google.protobuf.*;
import com.google.protobuf.util.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * gRPC service for Finance module.
 *
 * Since we don't have protoc-generated stubs in this environment,
 * this uses a JSON-based approach via grpc-spring-boot-starter's
 * generic service registration. Each method receives/returns JSON maps.
 *
 * In production, replace with protoc-generated FinanceServiceGrpc.FinanceServiceImplBase.
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class FinGrpcService {

    private final ChartOfAccountService coaService;
    private final JournalEntryService jeService;
    private final BudgetService budgetService;

    // ─── Chart of Accounts ───

    public Map<String, Object> createAccount(Map<String, Object> req) {
        var account = coaService.create(
                UUID.fromString((String) req.get("org_id")),
                (String) req.get("code"),
                (String) req.get("name"),
                AccountType.valueOf((String) req.get("account_type")),
                req.get("parent_id") != null ? UUID.fromString((String) req.get("parent_id")) : null,
                Boolean.TRUE.equals(req.get("is_control")),
                Boolean.TRUE.equals(req.get("allow_multi_curr"))
        );
        return accountToMap(account);
    }

    public Map<String, Object> getAccount(Map<String, Object> req) {
        var account = coaService.getById(UUID.fromString((String) req.get("id")));
        return accountToMap(account);
    }

    public Map<String, Object> listAccounts(Map<String, Object> req) {
        UUID orgId = UUID.fromString((String) req.get("org_id"));
        AccountType typeFilter = req.get("account_type") != null
                ? AccountType.valueOf((String) req.get("account_type"))
                : null;
        var accounts = coaService.listByOrg(orgId, typeFilter);
        return Map.of("accounts", accounts.stream().map(this::accountToMap).toList());
    }

    // ─── Journal Entry ───

    public Map<String, Object> createJournalEntry(Map<String, Object> req) {
        List<Map<String, Object>> lineReqs = (List<Map<String, Object>>) req.get("lines");
        List<CreateJEInput.Line> lines = lineReqs.stream().map(l -> new CreateJEInput.Line(
                UUID.fromString((String) l.get("account_id")),
                l.get("cost_center_id") != null ? UUID.fromString((String) l.get("cost_center_id")) : null,
                l.get("project_id") != null ? UUID.fromString((String) l.get("project_id")) : null,
                toBigDecimal(l.get("debit")),
                toBigDecimal(l.get("credit")),
                (String) l.get("description"),
                (String) l.get("currency"),
                l.get("fx_amount") != null ? toBigDecimal(l.get("fx_amount")) : null
        )).toList();

        CreateJEInput input = new CreateJEInput(
                UUID.fromString((String) req.get("org_id")),
                LocalDate.parse((String) req.get("entry_date")),
                LocalDate.parse((String) req.get("posting_date")),
                (String) req.get("description"),
                (String) req.getOrDefault("currency", "VND"),
                toBigDecimal(req.getOrDefault("exchange_rate", 1)),
                (String) req.get("source_module"),
                req.get("source_doc_id") != null ? UUID.fromString((String) req.get("source_doc_id")) : null,
                req.get("created_by") != null ? UUID.fromString((String) req.get("created_by")) : null,
                lines
        );

        JournalEntry je = jeService.create(input);
        return jeToMap(je);
    }

    public Map<String, Object> postJournalEntry(Map<String, Object> req) {
        JournalEntry je = jeService.post(
                UUID.fromString((String) req.get("id")),
                req.get("posted_by") != null ? UUID.fromString((String) req.get("posted_by")) : null
        );
        return jeToMap(je);
    }

    public Map<String, Object> reverseJournalEntry(Map<String, Object> req) {
        JournalEntry je = jeService.reverse(
                UUID.fromString((String) req.get("id")),
                LocalDate.parse((String) req.get("reversal_date")),
                req.get("created_by") != null ? UUID.fromString((String) req.get("created_by")) : null,
                (String) req.get("reason")
        );
        return jeToMap(je);
    }

    public Map<String, Object> getJournalEntry(Map<String, Object> req) {
        JournalEntry je = jeService.getById(UUID.fromString((String) req.get("id")));
        return jeToMap(je);
    }

    // ─── Budget ───

    public Map<String, Object> checkBudget(Map<String, Object> req) {
        var result = budgetService.checkBudget(
                UUID.fromString((String) req.get("org_id")),
                req.get("cost_center_id") != null ? UUID.fromString((String) req.get("cost_center_id")) : null,
                UUID.fromString((String) req.get("account_id")),
                ((Number) req.get("month")).intValue(),
                toBigDecimal(req.get("amount"))
        );
        return Map.of(
                "allowed", result.allowed(),
                "budget_amount", result.budgetAmount(),
                "actual_spent", result.actualSpent(),
                "remaining", result.remaining(),
                "usage_pct", result.usagePct(),
                "warning", result.warning() != null ? result.warning() : ""
        );
    }

    // ─── Trial Balance ───

    public Map<String, Object> getTrialBalance(Map<String, Object> req) {
        var rows = jeService.getTrialBalance(
                UUID.fromString((String) req.get("org_id")),
                UUID.fromString((String) req.get("period_id"))
        );

        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;
        List<Map<String, Object>> rowMaps = new ArrayList<>();

        for (Object[] row : rows) {
            BigDecimal debit = (BigDecimal) row[3];
            BigDecimal credit = (BigDecimal) row[4];
            totalDebit = totalDebit.add(debit);
            totalCredit = totalCredit.add(credit);
            rowMaps.add(Map.of(
                    "account_code", row[0],
                    "account_name", row[1],
                    "account_type", row[2],
                    "debit_total", debit,
                    "credit_total", credit,
                    "balance", debit.subtract(credit)
            ));
        }

        return Map.of(
                "rows", rowMaps,
                "total_debit", totalDebit,
                "total_credit", totalCredit
        );
    }

    // ─── Helpers ───

    private Map<String, Object> accountToMap(ChartOfAccount a) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", a.getId().toString());
        map.put("org_id", a.getOrgId().toString());
        map.put("code", a.getCode());
        map.put("name", a.getName());
        map.put("account_type", a.getAccountType().name());
        map.put("parent_id", a.getParentId() != null ? a.getParentId().toString() : null);
        map.put("is_control", a.getIsControlAcct());
        map.put("is_active", a.getIsActive());
        return map;
    }

    private Map<String, Object> jeToMap(JournalEntry je) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", je.getId().toString());
        map.put("entry_no", je.getEntryNo());
        map.put("entry_date", je.getEntryDate().toString());
        map.put("posting_date", je.getPostingDate().toString());
        map.put("status", je.getStatus());
        map.put("description", je.getDescription());
        map.put("total_debit", je.getTotalDebit());
        map.put("total_credit", je.getTotalCredit());
        map.put("source_module", je.getSourceModule());
        map.put("lines", je.getLines().stream().map(l -> Map.of(
                "account_id", l.getAccountId().toString(),
                "debit", l.getDebit(),
                "credit", l.getCredit(),
                "description", l.getDescription() != null ? l.getDescription() : ""
        )).toList());
        return map;
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(val.toString());
    }
}
