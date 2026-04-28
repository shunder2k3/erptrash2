package com.erp.crm.service;

import com.erp.crm.domain.Customer;
import com.erp.crm.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository repo;

    @Transactional
    public Customer create(UUID orgId, String code, String name, String taxCode,
                           String contactName, String contactEmail, BigDecimal creditLimit) {
        var customer = Customer.builder()
                .orgId(orgId)
                .code(code)
                .name(name)
                .taxCode(taxCode)
                .contactName(contactName)
                .contactEmail(contactEmail)
                .creditLimit(creditLimit != null ? creditLimit : BigDecimal.ZERO)
                .build();
        return repo.save(customer);
    }

    public Customer getById(UUID id) {
        return repo.findById(id).orElseThrow(() -> new RuntimeException("Customer not found: " + id));
    }

    public Page<Customer> list(UUID orgId, int page, int size) {
        return repo.findByOrgId(orgId, PageRequest.of(page, size));
    }

    /**
     * BR-SLS-001: Credit check for sales order
     */
    public record CreditCheckResult(boolean allowed, BigDecimal availableCredit, boolean overdueBlocked, String warning) {}

    public CreditCheckResult checkCredit(UUID customerId, BigDecimal orderAmount) {
        var customer = getById(customerId);
        BigDecimal available = customer.getAvailableCredit();
        boolean overdueBlocked = customer.isOverdueBlocked();
        boolean allowed = available.compareTo(orderAmount) >= 0 && !overdueBlocked;

        String warning = null;
        if (overdueBlocked) {
            warning = "Customer has overdue invoices. New orders blocked.";
        } else if (!allowed) {
            warning = String.format("Insufficient credit: available=%s, requested=%s", available, orderAmount);
        }
        return new CreditCheckResult(allowed, available, overdueBlocked, warning);
    }

    @Transactional
    public Customer updateOutstanding(UUID customerId, BigDecimal delta) {
        var customer = getById(customerId);
        customer.setOutstandingBal(customer.getOutstandingBal().add(delta));
        return repo.save(customer);
    }
}
