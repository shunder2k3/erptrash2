package com.erp.fin.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Maps to shared.fiscal_periods — read-only from fin-service.
 */
@Entity
@Table(name = "fiscal_periods", schema = "shared")
@Getter @Setter @NoArgsConstructor
public class FiscalPeriod {

    @Id
    private UUID id;

    @Column(name = "fiscal_year_id")
    private UUID fiscalYearId;

    @Column(name = "period_no")
    private Short periodNo;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    private String status; // open | closed
}
