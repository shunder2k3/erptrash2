package com.erp.crm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "sales_orders", schema = "crm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SalesOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "so_no", nullable = false, unique = true, length = 30)
    private String soNo;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "lead_id")
    private UUID leadId;

    @Column(name = "order_date")
    @Builder.Default
    private LocalDate orderDate = LocalDate.now();

    @Column(name = "delivery_date")
    private LocalDate deliveryDate;

    @Column(name = "pricelist_id")
    private UUID pricelistId;

    @Column(length = 3)
    @Builder.Default
    private String currency = "VND";

    @Column(name = "exchange_rate")
    @Builder.Default
    private BigDecimal exchangeRate = BigDecimal.ONE;

    @Builder.Default
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "discount_amount")
    @Builder.Default
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount")
    @Builder.Default
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount")
    @Builder.Default
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(length = 20)
    @Builder.Default
    private String status = "draft";

    @Column(name = "warehouse_id")
    private UUID warehouseId;

    @Column(name = "sales_rep_id")
    private UUID salesRepId;

    private String notes;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "salesOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<SOLine> lines = new ArrayList<>();

    // --- Domain methods ---

    public void addLine(SOLine line) {
        line.setSalesOrder(this);
        this.lines.add(line);
    }

    public void recalculateTotals() {
        this.subtotal = lines.stream()
                .map(SOLine::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        this.totalAmount = subtotal.subtract(discountAmount).add(taxAmount);
    }
}
