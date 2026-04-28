package com.erp.crm.service;

import com.erp.crm.domain.Commission;
import com.erp.crm.domain.SalesInvoice;
import com.erp.crm.repository.CommissionRepository;
import com.erp.crm.repository.SalesInvoiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SalesInvoiceService {

    private final SalesInvoiceRepository invoiceRepo;
    private final CommissionRepository commissionRepo;
    private final CustomerService customerService;
    private final StringRedisTemplate redis;

    private static final BigDecimal DEFAULT_COMMISSION_RATE = new BigDecimal("0.05"); // 5%

    @Transactional
    public SalesInvoice create(UUID orgId, UUID customerId, UUID soId, UUID doId,
                               BigDecimal subtotal, BigDecimal taxAmount, BigDecimal totalAmount,
                               UUID createdBy, int paymentTermsDays) {
        String key = "seq:" + orgId + ":INV";
        Long seq = redis.opsForValue().increment(key);
        String invoiceNo = String.format("INV-%d-%05d", LocalDate.now().getYear(), seq);

        var invoice = SalesInvoice.builder()
                .orgId(orgId)
                .invoiceNo(invoiceNo)
                .customerId(customerId)
                .soId(soId)
                .doId(doId)
                .subtotal(subtotal)
                .taxAmount(taxAmount)
                .totalAmount(totalAmount)
                .dueDate(LocalDate.now().plusDays(paymentTermsDays))
                .createdBy(createdBy)
                .build();

        invoice = invoiceRepo.save(invoice);

        // Update customer outstanding balance
        customerService.updateOutstanding(customerId, totalAmount);

        return invoice;
    }

    public SalesInvoice getById(UUID id) {
        return invoiceRepo.findById(id).orElseThrow(() -> new RuntimeException("Invoice not found: " + id));
    }

    public Page<SalesInvoice> list(UUID orgId, String status, int page, int size) {
        return invoiceRepo.findByOrgIdAndStatus(orgId, status, PageRequest.of(page, size));
    }

    /**
     * BR-SLS-003: Calculate commission when invoice is paid
     */
    @Transactional
    public SalesInvoice recordPayment(UUID invoiceId, BigDecimal amount, UUID salesRepId) {
        var invoice = getById(invoiceId);
        invoice.setPaidAmount(invoice.getPaidAmount().add(amount));

        if (invoice.getPaidAmount().compareTo(invoice.getTotalAmount()) >= 0) {
            invoice.setStatus("paid");

            // Trigger commission calculation
            if (salesRepId != null) {
                String periodMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
                var commission = Commission.builder()
                        .salesRepId(salesRepId)
                        .invoiceId(invoiceId)
                        .baseAmount(invoice.getTotalAmount())
                        .rate(DEFAULT_COMMISSION_RATE)
                        .commissionAmt(invoice.getTotalAmount().multiply(DEFAULT_COMMISSION_RATE))
                        .periodMonth(periodMonth)
                        .build();
                commissionRepo.save(commission);
                log.info("Commission created for rep {} on invoice {}: {}",
                        salesRepId, invoiceId, commission.getCommissionAmt());
            }

            // Update customer outstanding balance
            customerService.updateOutstanding(invoice.getCustomerId(), invoice.getTotalAmount().negate());
        } else {
            invoice.setStatus("partial");
        }

        return invoiceRepo.save(invoice);
    }
}
