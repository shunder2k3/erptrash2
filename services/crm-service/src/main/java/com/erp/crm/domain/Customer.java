package com.erp.crm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customers", schema = "crm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 300)
    private String name;

    @Column(name = "tax_code", length = 20)
    private String taxCode;

    private String address;

    @Column(name = "contact_name", length = 200)
    private String contactName;

    @Column(name = "contact_phone", length = 30)
    private String contactPhone;

    @Column(name = "contact_email", length = 200)
    private String contactEmail;

    @Column(name = "payment_terms")
    @Builder.Default
    private Short paymentTerms = 0;

    @Column(length = 3)
    @Builder.Default
    private String currency = "VND";

    @Column(name = "credit_limit")
    @Builder.Default
    private BigDecimal creditLimit = BigDecimal.ZERO;

    @Column(name = "outstanding_bal")
    @Builder.Default
    private BigDecimal outstandingBal = BigDecimal.ZERO;

    @Column(name = "overdue_amount")
    @Builder.Default
    private BigDecimal overdueAmount = BigDecimal.ZERO;

    @Column(name = "sales_rep_id")
    private UUID salesRepId;

    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();

    // --- Domain methods ---

    /**
     * BR-SLS-001: Credit check
     * AvailableCredit = CreditLimit - OutstandingBalance - OverdueAmount
     */
    public BigDecimal getAvailableCredit() {
        return creditLimit.subtract(outstandingBal).subtract(overdueAmount);
    }

    public boolean canPlaceOrder(BigDecimal orderAmount) {
        return getAvailableCredit().compareTo(orderAmount) >= 0;
    }

    public boolean isOverdueBlocked() {
        return overdueAmount.compareTo(BigDecimal.ZERO) > 0;
    }
}
