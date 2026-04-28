package com.erp.crm.repository;

import com.erp.crm.domain.SalesInvoice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.UUID;

public interface SalesInvoiceRepository extends JpaRepository<SalesInvoice, UUID> {
    Page<SalesInvoice> findByOrgIdAndStatus(UUID orgId, String status, Pageable pageable);
    List<SalesInvoice> findByCustomerIdAndStatusNot(UUID customerId, String status);

    @Query("SELECT si FROM SalesInvoice si WHERE si.dueDate < CURRENT_DATE AND si.status NOT IN ('paid','cancelled')")
    List<SalesInvoice> findOverdueInvoices();
}
