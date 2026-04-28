package com.erp.fin.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "budgets", schema = "fin")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Budget {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "fiscal_year_id", nullable = false)
    private UUID fiscalYearId;

    @Column(name = "cost_center_id")
    private UUID costCenterId;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Builder.Default private BigDecimal jan = BigDecimal.ZERO;
    @Builder.Default private BigDecimal feb = BigDecimal.ZERO;
    @Builder.Default private BigDecimal mar = BigDecimal.ZERO;
    @Builder.Default private BigDecimal apr = BigDecimal.ZERO;
    @Builder.Default private BigDecimal may = BigDecimal.ZERO;
    @Builder.Default private BigDecimal jun = BigDecimal.ZERO;
    @Builder.Default private BigDecimal jul = BigDecimal.ZERO;
    @Builder.Default private BigDecimal aug = BigDecimal.ZERO;
    @Builder.Default private BigDecimal sep = BigDecimal.ZERO;
    @Builder.Default private BigDecimal oct = BigDecimal.ZERO;
    @Builder.Default private BigDecimal nov = BigDecimal.ZERO;

    @Column(name = "dec_amt")
    @Builder.Default private BigDecimal decAmt = BigDecimal.ZERO;

    @Builder.Default
    private String status = "draft";

    @Column(name = "approved_by")
    private UUID approvedBy;

    /**
     * Get budget amount for a specific month (1-12).
     */
    public BigDecimal getMonthAmount(int month) {
        return switch (month) {
            case 1  -> jan;  case 2  -> feb;  case 3  -> mar;
            case 4  -> apr;  case 5  -> may;  case 6  -> jun;
            case 7  -> jul;  case 8  -> aug;  case 9  -> sep;
            case 10 -> oct;  case 11 -> nov;  case 12 -> decAmt;
            default -> BigDecimal.ZERO;
        };
    }
}
