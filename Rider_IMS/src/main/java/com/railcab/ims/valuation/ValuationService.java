package com.railcab.ims.valuation;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.PeriodStatus;

/**
 * §5.10 Valuation & costing (VAL). Covers: cost-method policy (FR-VAL-001), cost layers under
 * FIFO/LIFO/weighted-average/standard (FR-VAL-002/003), PPV (FR-VAL-005), and period close
 * (FR-VAL-012, wired back into the ledger via {@code CostingPort}).
 *
 * <p><b>Scope note:</b> {@link #getValuation} reports the current on-hand value only —
 * FR-VAL-010's "at any date, including historical dates" and FR-VAL-015's full roll-forward
 * (opening/receipts/issues/adjustments/revaluation/closing) both need point-in-time snapshots this
 * phase doesn't retain (cost layers only track current remaining quantity, not a dated history).
 * Landed cost (FR-VAL-004), lower-of-cost-or-NRV write-downs (FR-VAL-008), and excess/obsolescence
 * provisioning (FR-VAL-009) are not built. GL reconciliation (FR-VAL-011) has no GL to reconcile
 * against — out of scope for this codebase entirely (§1.3).
 */
@Service
public class ValuationService implements ValuationServiceUseCase {

    private final AccountingPeriodRepository periodRepository;
    private final CostMethodPolicyRepository policyRepository;
    private final StandardCostRepository standardCostRepository;
    private final CostLayerRepository costLayerRepository;
    private final PurchasePriceVarianceRepository ppvRepository;
    private final AuditRecorder auditRecorder;

    public ValuationService(AccountingPeriodRepository periodRepository, CostMethodPolicyRepository policyRepository,
            StandardCostRepository standardCostRepository, CostLayerRepository costLayerRepository,
            PurchasePriceVarianceRepository ppvRepository, AuditRecorder auditRecorder) {
        this.periodRepository = periodRepository;
        this.policyRepository = policyRepository;
        this.standardCostRepository = standardCostRepository;
        this.costLayerRepository = costLayerRepository;
        this.ppvRepository = ppvRepository;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public PeriodOutput openPeriod(OpenPeriodInput input) {
        if (!input.periodEnd().isAfter(input.periodStart())) {
            throw new BusinessRuleViolationException("VAL-PERIOD", "periodEnd must be after periodStart");
        }
        AccountingPeriod period = AccountingPeriod.builder()
                .id(UUID.randomUUID().toString())
                .legalEntityId(input.legalEntityId())
                .periodStart(input.periodStart())
                .periodEnd(input.periodEnd())
                .status(PeriodStatus.OPEN)
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        AccountingPeriod saved = periodRepository.save(period);
        auditRecorder.record("AccountingPeriod", saved.getId(), "OPEN", input.actorId(), null,
                saved.getPeriodStart() + " to " + saved.getPeriodEnd(), null);
        return new PeriodOutput(saved);
    }

    @Override
    public PeriodOutput changePeriodStatus(ChangePeriodStatusInput input) {
        AccountingPeriod period = periodRepository.findById(input.periodId())
                .orElseThrow(() -> new NotFoundException("Accounting period " + input.periodId() + " not found"));
        PeriodStatus from = period.getStatus();
        PeriodStatus to = switch (input.action()) {
            case SOFT_CLOSE -> {
                if (from != PeriodStatus.OPEN) {
                    throw invalidTransition(from, input.action());
                }
                yield PeriodStatus.SOFT_CLOSED;
            }
            case HARD_CLOSE -> {
                if (from == PeriodStatus.HARD_CLOSED) {
                    throw invalidTransition(from, input.action());
                }
                yield PeriodStatus.HARD_CLOSED;
            }
            case REOPEN -> {
                if (from == PeriodStatus.OPEN) {
                    throw invalidTransition(from, input.action());
                }
                yield PeriodStatus.OPEN;
            }
        };
        AccountingPeriod updated = period.toBuilder()
                .status(to)
                .version(period.getVersion() + 1)
                .audit(period.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        AccountingPeriod saved = periodRepository.save(updated);
        auditRecorder.record("AccountingPeriod", saved.getId(), input.action().name(), input.actorId(),
                from.name(), to.name(), null);
        return new PeriodOutput(saved);
    }

    private BusinessRuleViolationException invalidTransition(PeriodStatus from, CloseAction action) {
        return new BusinessRuleViolationException("VAL-PERIOD-STATE-MACHINE",
                "Cannot apply " + action + " to a period in status " + from);
    }

    @Override
    public CostPolicyOutput setCostPolicy(SetCostPolicyInput input) {
        Map<String, com.railcab.ims.enums.ImsEnums.CostMethod> overrides =
                input.itemOverrides() == null ? new HashMap<>() : new HashMap<>(input.itemOverrides());
        CostMethodPolicy existing = policyRepository.findByLegalEntityId(input.legalEntityId())
                .orElse(CostMethodPolicy.builder().legalEntityId(input.legalEntityId()).build());
        CostMethodPolicy updated = existing.toBuilder()
                .defaultMethod(input.defaultMethod())
                .itemOverrides(overrides)
                .version(existing.getVersion() + 1)
                .build();
        CostMethodPolicy saved = policyRepository.save(updated);
        auditRecorder.record("CostMethodPolicy", saved.getLegalEntityId(), "SET", input.actorId(), null,
                saved.getDefaultMethod().name(), null);
        return new CostPolicyOutput(saved);
    }

    @Override
    public StandardCostOutput setStandardCost(SetStandardCostInput input) {
        String id = StandardCost.idOf(input.itemId(), input.legalEntityId());
        StandardCost existing = standardCostRepository.findByItemIdAndLegalEntityId(input.itemId(), input.legalEntityId())
                .orElse(StandardCost.builder().id(id).itemId(input.itemId()).legalEntityId(input.legalEntityId()).build());
        StandardCost updated = existing.toBuilder()
                .cost(input.cost()).currency(input.currency()).effectiveFrom(input.effectiveFrom())
                .version(existing.getVersion() + 1)
                .build();
        StandardCost saved = standardCostRepository.save(updated);
        auditRecorder.record("StandardCost", saved.getId(), "SET", input.actorId(), null, saved.getCost().toString(), null);
        return new StandardCostOutput(saved);
    }

    @Override
    public ValuationOutput getValuation(ValuationInput input) {
        return new ValuationOutput(costLayerRepository.totalValue(input.itemId(), input.legalEntityId()), "USD");
    }

    @Override
    public PpvOutput getPurchasePriceVariance(PpvInput input) {
        List<PurchasePriceVariance> entries = ppvRepository.findByItemIdAndLegalEntityId(input.itemId(), input.legalEntityId());
        return new PpvOutput(entries);
    }
}
