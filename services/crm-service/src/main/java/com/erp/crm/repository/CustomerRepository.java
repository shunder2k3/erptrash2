package com.erp.crm.repository;

import com.erp.crm.domain.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    Page<Customer> findByOrgId(UUID orgId, Pageable pageable);
    Page<Customer> findByOrgIdAndIsActive(UUID orgId, Boolean isActive, Pageable pageable);
}
