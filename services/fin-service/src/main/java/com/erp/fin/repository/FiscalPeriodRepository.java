package com.erp.fin.repository;

import com.erp.fin.domain.FiscalPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface FiscalPeriodRepository extends JpaRepository<FiscalPeriod, UUID> {

    /**
     * Find the fiscal period that contains a given date.
     */
    Optional<FiscalPeriod> findByStartDateLessThanEqualAndEndDateGreaterThanEqual(
        LocalDate date1, LocalDate date2
    );
}
