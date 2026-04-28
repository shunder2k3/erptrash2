package com.erp.fin.repository;

import com.erp.fin.domain.JournalEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, UUID> {

    List<JournalEntry> findByOrgIdAndPeriodIdAndStatus(UUID orgId, UUID periodId, String status);

    /**
     * Get actual spend for a cost center + account in a period.
     * Used for budget checking.
     */
    @Query("""
        SELECT COALESCE(SUM(l.debit), 0)
        FROM JournalEntryLine l
        JOIN l.journalEntry je
        WHERE je.orgId = :orgId
          AND je.periodId = :periodId
          AND je.status = 'posted'
          AND l.accountId = :accountId
          AND (:costCenterId IS NULL OR l.costCenterId = :costCenterId)
    """)
    BigDecimal sumActualDebit(
        @Param("orgId") UUID orgId,
        @Param("periodId") UUID periodId,
        @Param("accountId") UUID accountId,
        @Param("costCenterId") UUID costCenterId
    );

    /**
     * Trial balance: sum debit/credit per account for a period.
     */
    @Query(value = """
        SELECT a.code AS account_code, a.name AS account_name,
               CAST(a.account_type AS TEXT) AS account_type,
               COALESCE(SUM(l.debit), 0) AS total_debit,
               COALESCE(SUM(l.credit), 0) AS total_credit
        FROM fin.journal_entry_lines l
        JOIN fin.journal_entries je ON je.id = l.je_id
        JOIN fin.chart_of_accounts a ON a.id = l.account_id
        WHERE je.org_id = :orgId
          AND je.period_id = :periodId
          AND je.status = 'posted'
        GROUP BY a.code, a.name, a.account_type
        ORDER BY a.code
    """, nativeQuery = true)
    List<Object[]> getTrialBalance(
        @Param("orgId") UUID orgId,
        @Param("periodId") UUID periodId
    );
}
