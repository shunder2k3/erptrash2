package com.erp.fin.repository;

import com.erp.fin.domain.ChartOfAccount;
import com.erp.fin.domain.ChartOfAccount.AccountType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChartOfAccountRepository extends JpaRepository<ChartOfAccount, UUID> {

    Optional<ChartOfAccount> findByOrgIdAndCode(UUID orgId, String code);

    List<ChartOfAccount> findByOrgIdAndIsActiveTrue(UUID orgId);

    List<ChartOfAccount> findByOrgIdAndAccountTypeAndIsActiveTrue(UUID orgId, AccountType type);

    boolean existsByOrgIdAndCode(UUID orgId, String code);
}
