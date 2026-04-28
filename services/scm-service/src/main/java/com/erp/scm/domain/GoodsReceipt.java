package com.erp.scm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "goods_receipts", schema = "scm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class GoodsReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "grn_no", nullable = false, unique = true, length = 30)
    private String grnNo;

    @Column(name = "po_id", nullable = false)
    private UUID poId;

    @Column(length = 20)
    @Builder.Default
    private String status = "draft";

    @Column(name = "received_by")
    private UUID receivedBy;

    @Column(name = "received_date")
    @Builder.Default
    private LocalDate receivedDate = LocalDate.now();

    private String notes;

    @Column(name = "posted_at")
    private Instant postedAt;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "goodsReceipt", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<GRNLine> lines = new ArrayList<>();

    public void addLine(GRNLine line) {
        line.setGoodsReceipt(this);
        this.lines.add(line);
    }
}
