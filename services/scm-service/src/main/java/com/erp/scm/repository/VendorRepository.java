package com.erp.scm.repository;

import com.erp.scm.domain.Vendor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface VendorRepository extends JpaRepository<Vendor, UUID> {
    Optional<Vendor> findByOrgIdAndCode(UUID orgId, String code);
    Page<Vendor> findByOrgIdAndIsActiveTrue(UUID orgId, Pageable pageable);
    boolean existsByOrgIdAndCode(UUID orgId, String code);
}
