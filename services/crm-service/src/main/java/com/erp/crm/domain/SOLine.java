package com.erp.crm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "so_lines", schema = "crm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SOLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "so_id", nullable = false)
    private SalesOrder salesOrder;

    @Column(name = "line_no", nullable = false)
    private Short lineNo;

    @Column(name = "item_id", nullable = false)
    private UUID itemId;

    @Column(name = "qty_ordered", nullable = false)
    private BigDecimal qtyOrdered;

    @Column(name = "qty_delivered")
    @Builder.Default
    private BigDecimal qtyDelivered = BigDecimal.ZERO;

    @Column(name = "qty_invoiced")
    @Builder.Default
    private BigDecimal qtyInvoiced = BigDecimal.ZERO;

    @Column(name = "uom_id", nullable = false)
    private UUID uomId;

    @Column(name = "unit_price", nullable = false)
    private BigDecimal unitPrice;

    @Column(name = "discount_pct")
    @Builder.Default
    private BigDecimal discountPct = BigDecimal.ZERO;

    @Column(name = "tax_pct")
    @Builder.Default
    private BigDecimal taxPct = BigDecimal.TEN;

    @Column(name = "line_total", nullable = false)
    private BigDecimal lineTotal;
}
