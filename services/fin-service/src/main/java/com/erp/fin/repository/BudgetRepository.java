package com.erp.fin.repository;

import com.erp.fin.domain.Budget;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface BudgetRepository extends JpaRepository<Budget, UUID> {

    Optional<Budget> findByOrgIdAndFiscalYearIdAndCostCenterIdAndAccountId(
        UUID orgId, UUID fiscalYearId, UUID costCenterId, UUID accountId
    );
}
