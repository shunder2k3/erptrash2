package com.erp.scm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "purchase_requisitions", schema = "scm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PurchaseRequisition {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "pr_no", nullable = false, unique = true, length = 30)
    private String prNo;

    @Column(length = 20)
    @Builder.Default
    private String status = "draft";

    @Column(name = "requested_by")
    private UUID requestedBy;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "vendor_id")
    private UUID vendorId;

    private String description;

    @Column(name = "total_amount")
    @Builder.Default
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "purchaseRequisition", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<PRLine> lines = new ArrayList<>();

    public void addLine(PRLine line) {
        line.setPurchaseRequisition(this);
        this.lines.add(line);
    }

    public void recalculateTotal() {
        this.totalAmount = lines.stream()
                .map(PRLine::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
