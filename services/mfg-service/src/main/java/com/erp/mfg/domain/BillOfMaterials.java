package com.erp.mfg.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Entity @Table(name = "bill_of_materials", schema = "mfg")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class BillOfMaterials {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "org_id", nullable = false) private UUID orgId;
    @Column(name = "finished_item_id", nullable = false) private UUID finishedItemId;
    @Column(length = 20) @Builder.Default private String version = "1.0";
    @Column(name = "base_qty") @Builder.Default private BigDecimal baseQty = BigDecimal.ONE;
    @Column(name = "uom_id", nullable = false) private UUID uomId;
    @Column(name = "is_active") @Builder.Default private Boolean isActive = true;
    @Column(name = "created_at") @Builder.Default private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "bom", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default private List<BomComponent> components = new ArrayList<>();

    public void addComponent(BomComponent c) { c.setBom(this); components.add(c); }
}
