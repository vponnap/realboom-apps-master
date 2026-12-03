package com.railcab.ims.valuation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.railcab.ims.common.Ulid;
import com.railcab.ims.enums.ImsEnums.CostMethod;
import com.railcab.ims.ledger.CostingPort;

@Component
public class CostingPortAdapter implements CostingPort {

    private final AccountingPeriodRepository periodRepository;
    private final CostMethodPolicyRepository policyRepository;
    private final StandardCostRepository standardCostRepository;
    private final CostLayerRepository costLayerRepository;
    private final PurchasePriceVarianceRepository ppvRepository;

    public CostingPortAdapter(AccountingPeriodRepository periodRepository, CostMethodPolicyRepository policyRepository,
            StandardCostRepository standardCostRepository, CostLayerRepository costLayerRepository,
            PurchasePriceVarianceRepository ppvRepository) {
        this.periodRepository = periodRepository;
        this.policyRepository = policyRepository;
        this.standardCostRepository = standardCostRepository;
        this.costLayerRepository = costLayerRepository;
        this.ppvRepository = ppvRepository;
    }

    @Override
    public PeriodCheckResult checkPeriodOpen(String legalEntityId, LocalDate effectiveDate) {
        return periodRepository.findByLegalEntityIdAndDate(legalEntityId, effectiveDate)
                .filter(AccountingPeriod::blocksPosting)
                .map(p -> PeriodCheckResult.closed("Period covering " + effectiveDate + " for entity " + legalEntityId
                        + " is " + p.getStatus() + " (BR-005/BR-050)"))
                .orElseGet(PeriodCheckResult::permit);
    }

    @Override
    public void onReceipt(String legalEntityId, String itemId, String siteId, BigDecimal quantity, BigDecimal unitCost,
            String serial, String movementId, String actorId) {
        if (unitCost == null) {
            return;
        }
        CostMethod method = resolveMethod(legalEntityId, itemId);
        switch (method) {
            case WEIGHTED_AVERAGE -> receiveWeightedAverage(itemId, legalEntityId, siteId, quantity, unitCost, movementId);
            case STANDARD -> receiveStandard(itemId, legalEntityId, siteId, quantity, unitCost, movementId);
            default -> costLayerRepository.save(CostLayer.builder()
                    .id(Ulid.next())
                    .itemId(itemId).legalEntityId(legalEntityId).siteId(siteId)
                    .serialNumber(serial)
                    .receivedAt(Instant.now())
                    .originalQuantity(quantity).remainingQuantity(quantity)
                    .unitCost(unitCost).currency("USD")
                    .sourceMovementId(movementId)
                    .build());
        }
    }

    @Override
    public void onIssue(String legalEntityId, String itemId, BigDecimal quantity, String serial, String movementId,
            String actorId) {
        CostMethod method = resolveMethod(legalEntityId, itemId);
        BigDecimal remainingToConsume = quantity;
        switch (method) {
            case WEIGHTED_AVERAGE -> {
                Optional<CostLayer> layer = costLayerRepository.findWeightedAverageLayer(itemId, legalEntityId, null);
                layer.ifPresent(l -> costLayerRepository.save(l.toBuilder()
                        .remainingQuantity(clampToZero(l.getRemainingQuantity().subtract(quantity)))
                        .build()));
            }
            case STANDARD -> {
                String stdId = "STD:" + itemId + ":" + legalEntityId;
                costLayerRepository.findById(stdId).ifPresent(l -> costLayerRepository.save(l.toBuilder()
                        .remainingQuantity(clampToZero(l.getRemainingQuantity().subtract(quantity)))
                        .build()));
            }
            case SPECIFIC_IDENTIFICATION -> {
                if (serial != null) {
                    costLayerRepository.findBySerialNumber(serial)
                            .ifPresent(l -> costLayerRepository.save(l.toBuilder().remainingQuantity(BigDecimal.ZERO).build()));
                }
            }
            case FIFO -> consumeSequential(
                    costLayerRepository.findByItemAndEntityWithRemainingOrderByReceivedAtAsc(itemId, legalEntityId),
                    remainingToConsume);
            case LIFO -> consumeSequential(
                    costLayerRepository.findByItemAndEntityWithRemainingOrderByReceivedAtDesc(itemId, legalEntityId),
                    remainingToConsume);
        }
    }

    private void receiveWeightedAverage(String itemId, String legalEntityId, String siteId, BigDecimal quantity,
            BigDecimal unitCost, String movementId) {
        Optional<CostLayer> existing = costLayerRepository.findWeightedAverageLayer(itemId, legalEntityId, siteId);
        if (existing.isEmpty()) {
            costLayerRepository.save(CostLayer.builder()
                    .id(weightedAverageLayerId(itemId, legalEntityId, siteId))
                    .itemId(itemId).legalEntityId(legalEntityId).siteId(siteId)
                    .receivedAt(Instant.now()).originalQuantity(quantity).remainingQuantity(quantity)
                    .unitCost(unitCost).currency("USD").sourceMovementId(movementId)
                    .build());
            return;
        }
        CostLayer layer = existing.get();
        BigDecimal newQty = layer.getRemainingQuantity().add(quantity);
        BigDecimal blended = newQty.signum() == 0 ? unitCost
                : layer.getRemainingQuantity().multiply(layer.getUnitCost()).add(quantity.multiply(unitCost))
                        .divide(newQty, 6, RoundingMode.HALF_UP);
        costLayerRepository.save(layer.toBuilder()
                .remainingQuantity(newQty)
                .originalQuantity(layer.getOriginalQuantity().add(quantity))
                .unitCost(blended)
                .receivedAt(Instant.now())
                .build());
    }

    private void receiveStandard(String itemId, String legalEntityId, String siteId, BigDecimal quantity,
            BigDecimal actualUnitCost, String movementId) {
        Optional<StandardCost> standard = standardCostRepository.findByItemIdAndLegalEntityId(itemId, legalEntityId);
        if (standard.isEmpty()) {
            // No standard configured yet — fall back to a plain discrete layer at actual cost; no PPV to compute.
            costLayerRepository.save(CostLayer.builder()
                    .id(Ulid.next()).itemId(itemId).legalEntityId(legalEntityId).siteId(siteId)
                    .receivedAt(Instant.now()).originalQuantity(quantity).remainingQuantity(quantity)
                    .unitCost(actualUnitCost).currency("USD").sourceMovementId(movementId)
                    .build());
            return;
        }
        BigDecimal standardCost = standard.get().getCost();
        String stdId = "STD:" + itemId + ":" + legalEntityId;
        CostLayer layer = costLayerRepository.findById(stdId)
                .map(l -> l.toBuilder().remainingQuantity(l.getRemainingQuantity().add(quantity))
                        .originalQuantity(l.getOriginalQuantity().add(quantity)).build())
                .orElseGet(() -> CostLayer.builder()
                        .id(stdId).itemId(itemId).legalEntityId(legalEntityId).siteId(siteId)
                        .receivedAt(Instant.now()).originalQuantity(quantity).remainingQuantity(quantity)
                        .unitCost(standardCost).currency(standard.get().getCurrency())
                        .build());
        costLayerRepository.save(layer);

        // FR-VAL-005: PPV = (actual - standard) * quantity received.
        BigDecimal variance = actualUnitCost.subtract(standardCost).multiply(quantity);
        ppvRepository.save(PurchasePriceVariance.builder()
                .id(UUID.randomUUID().toString())
                .itemId(itemId).legalEntityId(legalEntityId)
                .quantity(quantity).standardCost(standardCost).actualCost(actualUnitCost).variance(variance)
                .sourceMovementId(movementId).occurredAt(Instant.now())
                .build());
    }

    private void consumeSequential(List<CostLayer> layers, BigDecimal quantityToConsume) {
        BigDecimal remaining = quantityToConsume;
        for (CostLayer layer : layers) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal consumeFromThis = layer.getRemainingQuantity().min(remaining);
            costLayerRepository.save(layer.toBuilder()
                    .remainingQuantity(layer.getRemainingQuantity().subtract(consumeFromThis))
                    .build());
            remaining = remaining.subtract(consumeFromThis);
        }
        // Any quantity left unconsumed (more issued than layered) is a known limitation of this
        // phase's costing engine — the ledger's own on-hand/negative-stock policy (BR-036) is the
        // authority on whether the movement itself was allowed; this only affects cost accuracy.
    }

    private CostMethod resolveMethod(String legalEntityId, String itemId) {
        return policyRepository.findByLegalEntityId(legalEntityId).map(p -> p.resolve(itemId)).orElse(CostMethod.FIFO);
    }

    private static BigDecimal clampToZero(BigDecimal value) {
        return value.signum() < 0 ? BigDecimal.ZERO : value;
    }

    private static String weightedAverageLayerId(String itemId, String legalEntityId, String siteId) {
        return "WAVG:" + itemId + ":" + legalEntityId + (siteId == null ? "" : ":" + siteId);
    }
}
