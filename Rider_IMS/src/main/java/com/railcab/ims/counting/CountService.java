package com.railcab.ims.counting;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.CountState;
import com.railcab.ims.enums.ImsEnums.SystemBucket;
import com.railcab.ims.ledger.LedgerServiceUseCase;
import com.railcab.ims.ledger.StockBucketBalance;

@Service
public class CountService implements CountServiceUseCase {

    /** FR-CNT-004: variance magnitude that forces an independent recount before approval routing. */
    private static final BigDecimal RECOUNT_ABSOLUTE_THRESHOLD = new BigDecimal("5");
    private static final BigDecimal RECOUNT_FRACTIONAL_THRESHOLD = new BigDecimal("0.10");

    private final CountRepository countRepository;
    private final LedgerServiceUseCase ledgerService;
    private final AuditRecorder auditRecorder;

    public CountService(CountRepository countRepository, LedgerServiceUseCase ledgerService, AuditRecorder auditRecorder) {
        this.countRepository = countRepository;
        this.ledgerService = ledgerService;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public CountOutput planCount(PlanCountInput input) {
        CountDocument count = CountDocument.builder()
                .id(UUID.randomUUID().toString())
                .legalEntityId(input.legalEntityId())
                .siteId(input.siteId())
                .locationId(input.locationId())
                .itemId(input.itemId())
                .state(CountState.PLANNED)
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        return new CountOutput(countRepository.save(count));
    }

    @Override
    public CountOutput assignCount(AssignCountInput input) {
        CountDocument count = find(input.countId());
        requireState(count, CountState.PLANNED, "Assign");
        CountDocument updated = count.toBuilder()
                .state(CountState.ASSIGNED)
                .assignedTo(input.assignedTo())
                .version(count.getVersion() + 1)
                .audit(count.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new CountOutput(countRepository.save(updated));
    }

    @Override
    public CountOutput startCounting(StartCountingInput input) {
        CountDocument count = find(input.countId());
        requireState(count, CountState.ASSIGNED, "StartCounting");
        if (!input.actorId().equals(count.getAssignedTo())) {
            throw new BusinessRuleViolationException("CNT-STATE", "Only the assigned operator can start this count");
        }
        CountDocument updated = count.toBuilder()
                .state(CountState.COUNTING)
                .version(count.getVersion() + 1)
                .audit(count.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new CountOutput(countRepository.save(updated));
    }

    @Override
    public CountOutput submitCount(SubmitCountInput input) {
        CountDocument count = find(input.countId());
        requireState(count, CountState.COUNTING, "SubmitCount");
        BigDecimal expected = currentExpectedQuantity(count);
        BigDecimal variance = input.countedQuantity().subtract(expected);
        CountState next = variance.signum() == 0 ? CountState.MATCHED
                : requiresRecount(variance, expected) ? CountState.RECOUNT : CountState.PENDING_APPROVAL;
        CountDocument updated = count.toBuilder()
                .countedBy(input.actorId())
                .countedQuantity(input.countedQuantity())
                .expectedQuantityAtSubmit(expected)
                .variance(variance)
                .state(next)
                .version(count.getVersion() + 1)
                .audit(count.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        CountDocument saved = countRepository.save(updated);
        auditRecorder.record("Count", saved.getId(), "SUBMIT", input.actorId(), null, next.name(), null);
        return new CountOutput(saved);
    }

    @Override
    public CountOutput submitRecount(SubmitRecountInput input) {
        CountDocument count = find(input.countId());
        requireState(count, CountState.RECOUNT, "SubmitRecount");
        if (input.actorId().equals(count.getCountedBy())) {
            throw new BusinessRuleViolationException("FR-CNT-004", "The recount must be performed by a different operator");
        }
        BigDecimal expected = currentExpectedQuantity(count);
        BigDecimal variance = input.countedQuantity().subtract(expected);
        CountState next = variance.signum() == 0 ? CountState.MATCHED : CountState.PENDING_APPROVAL;
        CountDocument updated = count.toBuilder()
                .countedBy(input.actorId())
                .countedQuantity(input.countedQuantity())
                .expectedQuantityAtSubmit(expected)
                .variance(variance)
                .state(next)
                .version(count.getVersion() + 1)
                .audit(count.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new CountOutput(countRepository.save(updated));
    }

    @Override
    public CountOutput approveVariance(ApproveVarianceInput input) {
        CountDocument count = find(input.countId());
        requireState(count, CountState.PENDING_APPROVAL, "ApproveVariance");
        if (input.actorId().equals(count.getCountedBy())) {
            throw new BusinessRuleViolationException("BR-060", "The counter cannot approve their own variance (four-eyes)");
        }
        if (input.rootCauseCode() == null || input.rootCauseCode().isBlank()) {
            throw new BusinessRuleViolationException("FR-CNT-011", "A root-cause code is required to approve a variance");
        }

        BigDecimal variance = count.getVariance();
        var realBucket = new LedgerServiceUseCase.EndpointInput(null, count.getLegalEntityId(), count.getSiteId(),
                count.getLocationId(), count.getItemId(), null, null, null, null);
        var adjustmentBucket = new LedgerServiceUseCase.EndpointInput(SystemBucket.ADJUSTMENT, null, null, null,
                count.getItemId(), null, null, null, null);
        LedgerServiceUseCase.LineInput line = variance.signum() > 0
                ? new LedgerServiceUseCase.LineInput(adjustmentBucket, realBucket, variance, null, null)
                : new LedgerServiceUseCase.LineInput(realBucket, adjustmentBucket, variance.abs(), null, null);

        LedgerServiceUseCase.PostOutput posted = ledgerService.post(new LedgerServiceUseCase.PostInput(
                "count:" + count.getId(), LocalDate.now(), "ADJ-CYCLE-COUNT", count.getId(), List.of(line),
                input.actorId(), null));

        CountDocument updated = count.toBuilder()
                .state(CountState.POSTED)
                .rootCauseCode(input.rootCauseCode())
                .approvedBy(input.actorId())
                .movementSetId(posted.movementSet().getId())
                .version(count.getVersion() + 1)
                .audit(count.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        CountDocument saved = countRepository.save(updated);
        auditRecorder.record("Count", saved.getId(), "APPROVE", input.actorId(), "PENDING_APPROVAL", "POSTED",
                input.rootCauseCode());
        return new CountOutput(saved);
    }

    @Override
    public CountOutput rejectVariance(RejectVarianceInput input) {
        CountDocument count = find(input.countId());
        requireState(count, CountState.PENDING_APPROVAL, "RejectVariance");
        CountDocument updated = count.toBuilder()
                .state(CountState.REJECTED)
                .version(count.getVersion() + 1)
                .audit(count.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        CountDocument saved = countRepository.save(updated);
        auditRecorder.record("Count", saved.getId(), "REJECT", input.actorId(), "PENDING_APPROVAL", "REJECTED", input.reason());
        return new CountOutput(saved);
    }

    @Override
    public CountOutput getCount(GetCountInput input) {
        return new CountOutput(find(input.countId()));
    }

    private BigDecimal currentExpectedQuantity(CountDocument count) {
        var page = ledgerService.enquire(new LedgerServiceUseCase.StockEnquiryInput(count.getLegalEntityId(),
                count.getSiteId(), count.getLocationId(), count.getItemId(), null, null, 0, 1000)).balances();
        return page.content().stream().map(StockBucketBalance::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private boolean requiresRecount(BigDecimal variance, BigDecimal expected) {
        BigDecimal fractionalThreshold = expected.abs().multiply(RECOUNT_FRACTIONAL_THRESHOLD);
        BigDecimal threshold = fractionalThreshold.max(RECOUNT_ABSOLUTE_THRESHOLD);
        return variance.abs().compareTo(threshold) > 0;
    }

    private void requireState(CountDocument count, CountState required, String action) {
        if (count.getState() != required) {
            throw new BusinessRuleViolationException("CNT-STATE-MACHINE",
                    "Cannot apply " + action + " to a count in status " + count.getState());
        }
    }

    private CountDocument find(String id) {
        return countRepository.findById(id).orElseThrow(() -> new NotFoundException("Count " + id + " not found"));
    }
}
