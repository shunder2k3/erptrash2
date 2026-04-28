package com.erp.scm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "purchase_orders", schema = "scm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PurchaseOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "po_no", nullable = false, unique = true, length = 30)
    private String poNo;

    @Column(name = "pr_id")
    private UUID prId;

    @Column(name = "vendor_id", nullable = false)
    private UUID vendorId;

    @Column(length = 20)
    @Builder.Default
    private String status = "draft";

    @Column(name = "order_date")
    @Builder.Default
    private LocalDate orderDate = LocalDate.now();

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    @Builder.Default
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "tax_amount")
    @Builder.Default
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount")
    @Builder.Default
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(length = 3)
    @Builder.Default
    private String currency = "VND";

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<POLine> lines = new ArrayList<>();

    public void addLine(POLine line) {
        line.setPurchaseOrder(this);
        this.lines.add(line);
    }

    public void recalculateTotal() {
        this.subtotal = lines.stream()
                .map(POLine::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        this.taxAmount = lines.stream()
                .map(l -> l.getTotalPrice().multiply(l.getTaxRate()).divide(BigDecimal.valueOf(100)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        this.totalAmount = this.subtotal.add(this.taxAmount);
    }

    public boolean isFullyReceived() {
        return lines.stream()
                .allMatch(l -> l.getQtyReceived().compareTo(l.getQty()) >= 0);
    }
}
