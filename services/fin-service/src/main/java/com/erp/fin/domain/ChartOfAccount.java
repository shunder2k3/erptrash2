package com.erp.fin.domain;

import jakarta.persistence.*;
import lombok.*;
import java.util.UUID;

@Entity
@Table(name = "chart_of_accounts", schema = "fin")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ChartOfAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "account_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private AccountType accountType;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(name = "is_control_acct")
    @Builder.Default
    private Boolean isControlAcct = false;

    @Column(name = "allow_multi_curr")
    @Builder.Default
    private Boolean allowMultiCurr = false;

    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    public enum AccountType {
        asset, liability, equity, revenue, expense
    }
}
