package com.erp.scm.repository;

import com.erp.scm.domain.VendorInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface VendorInvoiceRepository extends JpaRepository<VendorInvoice, UUID> {
}
