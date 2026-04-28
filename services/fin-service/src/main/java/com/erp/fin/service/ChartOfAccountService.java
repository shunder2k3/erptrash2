package com.erp.fin.service;

import com.erp.fin.domain.ChartOfAccount;
import com.erp.fin.domain.ChartOfAccount.AccountType;
import com.erp.fin.repository.ChartOfAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ChartOfAccountService {

    private final ChartOfAccountRepository repo;

    @Transactional
    public ChartOfAccount create(UUID orgId, String code, String name,
                                  AccountType type, UUID parentId,
                                  boolean isControl, boolean allowMultiCurr) {
        if (repo.existsByOrgIdAndCode(orgId, code)) {
            throw new IllegalArgumentException("Account code " + code + " already exists");
        }

        var account = ChartOfAccount.builder()
                .orgId(orgId)
                .code(code)
                .name(name)
                .accountType(type)
                .parentId(parentId)
                .isControlAcct(isControl)
                .allowMultiCurr(allowMultiCurr)
                .build();
        return repo.save(account);
    }

    @Transactional(readOnly = true)
    public ChartOfAccount getById(UUID id) {
        return repo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<ChartOfAccount> listByOrg(UUID orgId, AccountType typeFilter) {
        if (typeFilter != null) {
            return repo.findByOrgIdAndAccountTypeAndIsActiveTrue(orgId, typeFilter);
        }
        return repo.findByOrgIdAndIsActiveTrue(orgId);
    }
}
