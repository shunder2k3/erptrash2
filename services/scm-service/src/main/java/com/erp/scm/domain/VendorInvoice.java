package com.erp.scm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "vendor_invoices", schema = "scm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class VendorInvoice {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "vendor_id", nullable = false)
    private UUID vendorId;

    @Column(name = "po_id")
    private UUID poId;

    @Column(name = "grn_id")
    private UUID grnId;

    @Column(name = "invoice_number", nullable = false, length = 50)
    private String invoiceNumber;

    @Column(name = "invoice_date")
    @Builder.Default
    private LocalDate invoiceDate = LocalDate.now();

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "total_amount", nullable = false)
    private BigDecimal totalAmount;

    @Column(name = "tax_amount")
    @Builder.Default
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(length = 20)
    @Builder.Default
    private String status = "pending";

    @Column(name = "matching_ok")
    @Builder.Default
    private Boolean matchingOk = false;

    @Column(name = "je_id")
    private UUID jeId;

    private String notes;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();
}
