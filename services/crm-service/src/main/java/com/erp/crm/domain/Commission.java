package com.erp.crm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "commissions", schema = "crm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Commission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "sales_rep_id", nullable = false)
    private UUID salesRepId;

    @Column(name = "invoice_id", nullable = false)
    private UUID invoiceId;

    @Column(name = "base_amount")
    private BigDecimal baseAmount;

    private BigDecimal rate;

    @Column(name = "commission_amt")
    private BigDecimal commissionAmt;

    @Column(name = "period_month", nullable = false, length = 7)
    private String periodMonth;

    @Column(length = 20)
    @Builder.Default
    private String status = "pending";
}
