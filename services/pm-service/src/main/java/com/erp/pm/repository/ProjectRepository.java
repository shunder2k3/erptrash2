package com.erp.pm.repository;

import com.erp.pm.domain.Project;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {
    Page<Project> findByOrgId(UUID orgId, Pageable pageable);
    Page<Project> findByOrgIdAndStatus(UUID orgId, String status, Pageable pageable);
}
