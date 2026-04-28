package com.erp.scm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "pr_lines", schema = "scm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PRLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pr_id", nullable = false)
    private PurchaseRequisition purchaseRequisition;

    @Column(name = "line_no", nullable = false)
    private Short lineNo;

    @Column(name = "item_id", nullable = false)
    private UUID itemId;

    @Column(nullable = false)
    private BigDecimal qty;

    @Column(name = "est_unit_price")
    @Builder.Default
    private BigDecimal estUnitPrice = BigDecimal.ZERO;

    @Column(name = "total_price")
    @Builder.Default
    private BigDecimal totalPrice = BigDecimal.ZERO;

    private String description;
}
