package com.erp.scm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "grn_lines", schema = "scm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class GRNLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grn_id", nullable = false)
    private GoodsReceipt goodsReceipt;

    @Column(name = "po_line_id", nullable = false)
    private UUID poLineId;

    @Column(name = "item_id", nullable = false)
    private UUID itemId;

    @Column(name = "qty_received", nullable = false)
    private BigDecimal qtyReceived;

    @Column(name = "qty_accepted")
    private BigDecimal qtyAccepted;

    @Column(name = "qty_rejected")
    @Builder.Default
    private BigDecimal qtyRejected = BigDecimal.ZERO;

    @Column(name = "lot_number", length = 50)
    private String lotNumber;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    private String notes;
}
