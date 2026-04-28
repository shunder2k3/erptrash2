package com.erp.fin.service;

import com.erp.fin.domain.*;
import com.erp.fin.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@Service
@RequiredArgsConstructor
public class JournalEntryService {

    private final JournalEntryRepository jeRepo;
    private final ChartOfAccountRepository coaRepo;
    private final FiscalPeriodRepository periodRepo;
    private final StringRedisTemplate redis;

    // ─────────────────────────────────────────────
    // CREATE Journal Entry
    // BR-FIN-001: Double-entry must balance
    // BR-FIN-004: Control accounts → no manual JE
    // ─────────────────────────────────────────────

    @Transactional
    public JournalEntry create(CreateJEInput input) {
        // 1. Resolve fiscal period from posting date
        LocalDate postingDate = input.postingDate();
        FiscalPeriod period = periodRepo
                .findByStartDateLessThanEqualAndEndDateGreaterThanEqual(postingDate, postingDate)
                .orElseThrow(() -> new IllegalArgumentException(
                    "No fiscal period found for date: " + postingDate));

        // BR-FIN-002: Check period is open
        if ("closed".equals(period.getStatus())) {
            throw new IllegalStateException(
                "Fiscal period " + period.getPeriodNo() + " is closed. Cannot create journal entry.");
        }

        // Generate entry number
        String entryNo = generateEntryNo(input.orgId());

        // Build JE
        JournalEntry je = JournalEntry.builder()
                .orgId(input.orgId())
                .entryNo(entryNo)
                .entryDate(input.entryDate())
                .postingDate(postingDate)
                .periodId(period.getId())
                .currency(input.currency())
                .exchangeRate(input.exchangeRate())
                .description(input.description())
                .sourceModule(input.sourceModule())
                .sourceDocId(input.sourceDocId())
                .createdBy(input.createdBy())
                .build();

        // Add lines
        short lineNo = 1;
        boolean isManualEntry = (input.sourceModule() == null || input.sourceModule().isEmpty());

        for (var lineInput : input.lines()) {
            // BR-FIN-004: Block manual JE on control accounts
            if (isManualEntry) {
                ChartOfAccount account = coaRepo.findById(lineInput.accountId())
                        .orElseThrow(() -> new IllegalArgumentException(
                            "Account not found: " + lineInput.accountId()));
                if (Boolean.TRUE.equals(account.getIsControlAcct())) {
                    throw new IllegalStateException(
                        "Account " + account.getCode() + " is a control account. " +
                        "Manual journal entries are not allowed.");
                }
            }

            JournalEntryLine line = JournalEntryLine.builder()
                    .lineNo(lineNo++)
                    .accountId(lineInput.accountId())
                    .costCenterId(lineInput.costCenterId())
                    .projectId(lineInput.projectId())
                    .debit(lineInput.debit())
                    .credit(lineInput.credit())
                    .description(lineInput.description())
                    .currency(lineInput.currency())
                    .fxAmount(lineInput.fxAmount())
                    .build();
            je.addLine(line);
        }

        // BR-FIN-001: Validate balanced
        if (!je.isBalanced()) {
            BigDecimal delta = je.getTotalDebit().subtract(je.getTotalCredit()).abs();
            throw new IllegalStateException(
                "Journal entry is not balanced. Difference: " + delta);
        }

        return jeRepo.save(je);
    }

    // ─────────────────────────────────────────────
    // POST Journal Entry
    // BR-FIN-002: Cannot post to closed period
    // ─────────────────────────────────────────────

    @Transactional
    public JournalEntry post(UUID jeId, UUID postedBy) {
        JournalEntry je = jeRepo.findById(jeId)
                .orElseThrow(() -> new IllegalArgumentException("JE not found: " + jeId));

        if (!je.isDraft()) {
            throw new IllegalStateException(
                "Only draft entries can be posted. Current status: " + je.getStatus());
        }

        // BR-FIN-002: Check period still open
        FiscalPeriod period = periodRepo.findById(je.getPeriodId())
                .orElseThrow(() -> new IllegalStateException("Period not found"));
        if ("closed".equals(period.getStatus())) {
            throw new IllegalStateException(
                "Cannot post to closed period " + period.getPeriodNo());
        }

        // BR-FIN-001: Re-verify balanced before posting
        if (!je.isBalanced()) {
            throw new IllegalStateException("Journal entry is not balanced");
        }

        je.setStatus("posted");
        je.setPostedBy(postedBy);
        je.setPostedAt(Instant.now());

        log.info("Posted JE {} | debit={} credit={}", je.getEntryNo(), je.getTotalDebit(), je.getTotalCredit());
        return jeRepo.save(je);
    }

    // ─────────────────────────────────────────────
    // REVERSE Journal Entry
    // Creates a new JE with reversed debit/credit
    // ─────────────────────────────────────────────

    @Transactional
    public JournalEntry reverse(UUID jeId, LocalDate reversalDate, UUID createdBy, String reason) {
        JournalEntry original = jeRepo.findById(jeId)
                .orElseThrow(() -> new IllegalArgumentException("JE not found: " + jeId));

        if (!original.isPosted()) {
            throw new IllegalStateException("Only posted entries can be reversed");
        }

        // Mark original as reversed
        original.setStatus("cancelled");
        jeRepo.save(original);

        // Build reversal lines
        CreateJEInput.Line[] reversedLines = original.getLines().stream()
                .map(line -> new CreateJEInput.Line(
                        line.getAccountId(),
                        line.getCostCenterId(),
                        line.getProjectId(),
                        line.getCredit(),    // swap debit↔credit
                        line.getDebit(),
                        "Reversal: " + (line.getDescription() != null ? line.getDescription() : ""),
                        line.getCurrency(),
                        line.getFxAmount()
                ))
                .toArray(CreateJEInput.Line[]::new);

        // Create reversal JE
        CreateJEInput reversalInput = new CreateJEInput(
                original.getOrgId(),
                reversalDate,
                reversalDate,
                "Reversal of " + original.getEntryNo() + ": " + reason,
                original.getCurrency(),
                original.getExchangeRate(),
                original.getSourceModule(),
                original.getSourceDocId(),
                createdBy,
                List.of(reversedLines)
        );

        JournalEntry reversal = create(reversalInput);
        // Auto-post reversal
        return post(reversal.getId(), createdBy);
    }

    // ─────────────────────────────────────────────
    // GET
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public JournalEntry getById(UUID id) {
        return jeRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("JE not found: " + id));
    }

    // ─────────────────────────────────────────────
    // TRIAL BALANCE
    // ─────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Object[]> getTrialBalance(UUID orgId, UUID periodId) {
        return jeRepo.getTrialBalance(orgId, periodId);
    }

    // ─────────────────────────────────────────────
    // Entry number generation (Redis atomic counter)
    // ─────────────────────────────────────────────

    private String generateEntryNo(UUID orgId) {
        String key = "seq:" + orgId + ":JE";
        Long seq = redis.opsForValue().increment(key);
        int year = LocalDate.now().getYear();
        return String.format("JE-%d-%05d", year, seq);
    }

    // ─────────────────────────────────────────────
    // DTO
    // ─────────────────────────────────────────────

    public record CreateJEInput(
            UUID orgId,
            LocalDate entryDate,
            LocalDate postingDate,
            String description,
            String currency,
            BigDecimal exchangeRate,
            String sourceModule,
            UUID sourceDocId,
            UUID createdBy,
            List<Line> lines
    ) {
        public record Line(
                UUID accountId,
                UUID costCenterId,
                UUID projectId,
                BigDecimal debit,
                BigDecimal credit,
                String description,
                String currency,
                BigDecimal fxAmount
        ) {}
    }
}
