package com.erp.mfg.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity @Table(name = "bom_components", schema = "mfg")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class BomComponent {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "bom_id", nullable = false) private BillOfMaterials bom;
    @Column(name = "item_id", nullable = false) private UUID itemId;
    @Column(nullable = false) private BigDecimal qty;
    @Column(name = "uom_id", nullable = false) private UUID uomId;
    @Column(name = "scrap_factor") @Builder.Default private BigDecimal scrapFactor = BigDecimal.ZERO;
}
