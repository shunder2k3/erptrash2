package com.erp.fin.service;

import com.erp.fin.domain.Budget;
import com.erp.fin.domain.FiscalPeriod;
import com.erp.fin.repository.BudgetRepository;
import com.erp.fin.repository.FiscalPeriodRepository;
import com.erp.fin.repository.JournalEntryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BudgetService {

    private final BudgetRepository budgetRepo;
    private final JournalEntryRepository jeRepo;
    private final FiscalPeriodRepository periodRepo;

    /**
     * Check if spending amount is within budget.
     * BR: > 90% → warning, > 100% → blocked (requires additional approval)
     */
    @Transactional(readOnly = true)
    public BudgetCheckResult checkBudget(UUID orgId, UUID costCenterId,
                                          UUID accountId, int month, BigDecimal amount) {
        // Find period for the given month
        FiscalPeriod period = periodRepo.findAll().stream()
                .filter(p -> p.getPeriodNo() == month)
                .findFirst()
                .orElse(null);

        if (period == null) {
            return new BudgetCheckResult(true, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, 0, "No fiscal period found for month " + month);
        }

        // Find budget
        Budget budget = budgetRepo
                .findByOrgIdAndFiscalYearIdAndCostCenterIdAndAccountId(
                    orgId, period.getFiscalYearId(), costCenterId, accountId)
                .orElse(null);

        if (budget == null) {
            // No budget defined → allow but warn
            return new BudgetCheckResult(true, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, 0, "No budget defined for this account/cost center");
        }

        BigDecimal budgetAmount = budget.getMonthAmount(month);
        if (budgetAmount.compareTo(BigDecimal.ZERO) == 0) {
            return new BudgetCheckResult(true, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, 0, "Budget is zero for this month");
        }

        // Get actual spending
        BigDecimal actualSpent = jeRepo.sumActualDebit(orgId, period.getId(), accountId, costCenterId);
        BigDecimal projectedTotal = actualSpent.add(amount);
        BigDecimal remaining = budgetAmount.subtract(projectedTotal);
        int usagePct = projectedTotal.multiply(BigDecimal.valueOf(100))
                .divide(budgetAmount, 0, RoundingMode.HALF_UP)
                .intValue();

        String warning = "";
        boolean allowed = true;

        if (usagePct > 100) {
            allowed = false;
            warning = "BLOCKED: Budget exceeded. Usage " + usagePct + "%. Requires budget amendment approval.";
            log.warn("Budget exceeded for org={} account={} month={}: {}% used", orgId, accountId, month, usagePct);
        } else if (usagePct >= 90) {
            warning = "WARNING: Budget usage at " + usagePct + "%. Approaching limit.";
            log.info("Budget warning for org={} account={} month={}: {}% used", orgId, accountId, month, usagePct);
        }

        return new BudgetCheckResult(allowed, budgetAmount, actualSpent, remaining, usagePct, warning);
    }

    public record BudgetCheckResult(
            boolean allowed,
            BigDecimal budgetAmount,
            BigDecimal actualSpent,
            BigDecimal remaining,
            int usagePct,
            String warning
    ) {}
}
