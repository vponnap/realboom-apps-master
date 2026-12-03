package com.railcab.ims.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.InsufficientStockException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.common.PageResult;
import com.railcab.ims.common.Ulid;
import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;
import com.railcab.ims.item.Item;
import com.railcab.ims.item.ItemRepository;
import com.railcab.ims.legalentity.LegalEntity;
import com.railcab.ims.legalentity.LegalEntityRepository;
import com.railcab.ims.location.Location;
import com.railcab.ims.location.LocationRepository;

/**
 * §2.3 the stock ledger: post-and-project. Every call either posts every line and materialises
 * every balance delta atomically, or changes nothing (BR-002 "post rejected atomically").
 *
 * <p>Scope note: capacity enforcement (BR-031) needs each line's weight/volume contribution, which
 * requires Item's per-UOM dimensions (FR-ITM-004, deferred) — {@link Location#checkCapacity} is
 * implemented and unit-tested, ready to be wired in once RCV's directed putaway (FR-RCV-008) has
 * real per-unit weight/volume to check. Temperature, hazmat, and mixing checks use only item/lot
 * identity, so those three are fully enforced here today.
 */
@Service
public class LedgerService implements LedgerServiceUseCase {

    private static final String REVERSAL_REASON_CODE = "ADJ-REVERSAL";

    private final MovementRepository movementRepository;
    private final MovementSetRepository movementSetRepository;
    private final StockBucketBalanceRepository balanceRepository;
    private final ReasonCodeRepository reasonCodeRepository;
    private final ItemRepository itemRepository;
    private final LocationRepository locationRepository;
    private final LegalEntityRepository legalEntityRepository;
    private final DomainEventPublisher eventPublisher;
    private final AuditRecorder auditRecorder;
    private final TrackingPort trackingPort;
    private final CostingPort costingPort;

    public LedgerService(MovementRepository movementRepository, MovementSetRepository movementSetRepository,
            StockBucketBalanceRepository balanceRepository, ReasonCodeRepository reasonCodeRepository,
            ItemRepository itemRepository, LocationRepository locationRepository,
            LegalEntityRepository legalEntityRepository, DomainEventPublisher eventPublisher,
            AuditRecorder auditRecorder, TrackingPort trackingPort, CostingPort costingPort) {
        this.movementRepository = movementRepository;
        this.movementSetRepository = movementSetRepository;
        this.balanceRepository = balanceRepository;
        this.reasonCodeRepository = reasonCodeRepository;
        this.itemRepository = itemRepository;
        this.locationRepository = locationRepository;
        this.legalEntityRepository = legalEntityRepository;
        this.eventPublisher = eventPublisher;
        this.auditRecorder = auditRecorder;
        this.trackingPort = trackingPort;
        this.costingPort = costingPort;
    }

    @Override
    @Transactional
    public PostOutput post(PostInput input) {
        var existing = movementSetRepository.findByIdempotencyKey(input.idempotencyKey());
        if (existing.isPresent()) {
            // FR-INT-003: a repeated Idempotency-Key returns the original result, no duplicate side effect.
            return new PostOutput(existing.get(), movementRepository.findByMovementSetId(existing.get().getId()));
        }
        if (input.lines() == null || input.lines().isEmpty()) {
            throw new BusinessRuleViolationException("BR-002", "A posting must contain at least one movement line");
        }
        reasonCodeRepository.findByCode(input.reasonCode())
                .filter(ReasonCode::isActive)
                .orElseThrow(() -> new BusinessRuleViolationException("BR-002",
                        "Unknown or inactive reason code '" + input.reasonCode() + "'"));

        MovementSet set = movementSetRepository.save(MovementSet.builder()
                .id(UUID.randomUUID().toString())
                .idempotencyKey(input.idempotencyKey())
                .postedAt(Instant.now())
                .actorId(input.actorId())
                .build());

        List<Movement> movements = new ArrayList<>();
        for (LineInput line : input.lines()) {
            movements.add(postLine(set.getId(), line, input));
        }

        auditRecorder.record("MovementSet", set.getId(), "POST", input.actorId(), null,
                movements.size() + " line(s)", input.documentRef());
        movements.forEach(m -> eventPublisher.publish("stock.changed", m.getId(), m));

        return new PostOutput(set, movements);
    }

    private Movement postLine(String setId, LineInput line, PostInput input) {
        if (line.quantity() == null || line.quantity().signum() <= 0) {
            throw new BusinessRuleViolationException("BR-003", "Movement quantity must be positive");
        }
        MovementEndpoint source = toEndpoint(line.source());
        MovementEndpoint dest = toEndpoint(line.dest());
        if (source.isSystem() && dest.isSystem()) {
            throw new BusinessRuleViolationException("BR-002", "A movement cannot have a system bucket on both sides");
        }
        if (!source.isSystem() && !dest.isSystem() && !Objects.equals(source.getItemId(), dest.getItemId())) {
            throw new BusinessRuleViolationException("BR-002", "Source and destination must reference the same item");
        }
        String itemId = source.isSystem() ? dest.getItemId() : source.getItemId();
        String legalEntityId = source.isSystem() ? dest.getLegalEntityId() : source.getLegalEntityId();

        if (legalEntityId != null) {
            CostingPort.PeriodCheckResult periodCheck = costingPort.checkPeriodOpen(legalEntityId, input.effectiveDate());
            if (!periodCheck.open()) {
                throw new com.railcab.ims.common.LockedException(periodCheck.reasonIfClosed());
            }
        }

        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new NotFoundException("Item " + itemId + " not found"));
        validateTracking(item, source, dest);

        String lot = source.isSystem() ? dest.getLot() : source.getLot();
        String serial = source.isSystem() ? dest.getSerial() : source.getSerial();
        if (StringUtils.hasText(lot) || StringUtils.hasText(serial)) {
            TrackingPort.CheckResult trackingCheck = trackingPort.checkAllowed(itemId, lot, serial);
            if (!trackingCheck.allowed()) {
                throw new BusinessRuleViolationException("BR-043", trackingCheck.reasonIfBlocked());
            }
        }

        if (!dest.isSystem()) {
            validateDestinationLocation(item, dest);
        }
        if (!source.isSystem()) {
            validateAvailability(source, line.quantity());
        }

        Movement movement = Movement.builder()
                .id(Ulid.next())
                .movementSetId(setId)
                .postedAt(Instant.now())
                .effectiveDate(input.effectiveDate())
                .source(source)
                .dest(dest)
                .quantity(line.quantity())
                .reasonCode(input.reasonCode())
                .documentRef(input.documentRef())
                .unitCost(line.unitCost())
                .currency(line.currency())
                .actorId(input.actorId())
                .deviceId(input.deviceId())
                .build();

        if (!source.isSystem()) {
            balanceRepository.applyDelta(source, line.quantity().negate());
        }
        if (!dest.isSystem()) {
            balanceRepository.applyDelta(dest, line.quantity());
        }
        applyTrackingEffect(itemId, lot, serial, source, dest, input.actorId());
        applyCostingEffect(itemId, legalEntityId, line, source, dest, movement, input.actorId());
        return movementRepository.append(movement);
    }

    /** Mirrors {@link #applyTrackingEffect} but for cost-layer bookkeeping — see {@link CostingPort}'s class comment. */
    private void applyCostingEffect(String itemId, String legalEntityId, LineInput line, MovementEndpoint source,
            MovementEndpoint dest, Movement movement, String actorId) {
        if (legalEntityId == null) {
            return;
        }
        if (source.isSystem() && !dest.isSystem()) {
            costingPort.onReceipt(legalEntityId, itemId, dest.getSiteId(), line.quantity(), line.unitCost(),
                    dest.getSerial(), movement.getId(), actorId);
        } else if (!source.isSystem() && dest.isSystem()) {
            costingPort.onIssue(legalEntityId, itemId, line.quantity(), source.getSerial(), movement.getId(), actorId);
        }
    }

    /**
     * Translates a plain balanced movement into a lot/serial tracking effect where the shape
     * unambiguously implies one — see {@link TrackingPort}'s class comment for what's deliberately
     * NOT inferred here (allocation/despatch/transfer/RMA transitions belong to OUT/TRF/RTN).
     */
    private void applyTrackingEffect(String itemId, String lot, String serial, MovementEndpoint source,
            MovementEndpoint dest, String actorId) {
        if (!StringUtils.hasText(lot) && !StringUtils.hasText(serial)) {
            return;
        }
        if (source.isSystem() && !dest.isSystem()) {
            trackingPort.onReceipt(itemId, lot, serial, dest.bucketKey(), actorId);
        } else if (!source.isSystem() && dest.isSystem() && dest.getSystemBucket() == com.railcab.ims.enums.ImsEnums.SystemBucket.SCRAP) {
            trackingPort.onScrap(itemId, lot, serial, actorId);
        } else if (!source.isSystem() && !dest.isSystem()) {
            trackingPort.onRelocate(itemId, lot, serial, dest.bucketKey());
        }
    }

    private void validateTracking(Item item, MovementEndpoint source, MovementEndpoint dest) {
        for (MovementEndpoint endpoint : List.of(source, dest)) {
            if (endpoint.isSystem()) {
                continue;
            }
            if (item.requiresLot() && !StringUtils.hasText(endpoint.getLot())) {
                throw new BusinessRuleViolationException("FR-TRC-001",
                        "Item " + item.getSku() + " requires a lot on every movement");
            }
            if (item.requiresSerial() && !StringUtils.hasText(endpoint.getSerial())) {
                throw new BusinessRuleViolationException("FR-TRC-001",
                        "Item " + item.getSku() + " requires a serial on every movement");
            }
        }
    }

    private void validateDestinationLocation(Item item, MovementEndpoint dest) {
        Location location = locationRepository.findById(dest.getLocationId())
                .orElseThrow(() -> new NotFoundException("Location " + dest.getLocationId() + " not found"));
        if (!location.acceptsInbound()) {
            throw new BusinessRuleViolationException("LOC-BLOCKED",
                    "Location " + location.getCode() + " is not ACTIVE and rejects inbound movement");
        }
        // A TRANSIT location is a logical holding pen for goods between two real sites (§4.3,
        // §5.6 TRF), not physical storage — it has no temperature/hazmat capability of its own and
        // isn't subject to mixing rules, so any item may pass through it.
        if (location.getLocationType() == com.railcab.ims.enums.ImsEnums.LocationType.TRANSIT) {
            return;
        }
        if (!location.acceptsTemperature(item.getTemperatureBand())) {
            throw new BusinessRuleViolationException("BR-030",
                    "Item's temperature band is not satisfied by location " + location.getCode());
        }
        if (!location.acceptsHazmat(item.getHazmatClass())) {
            throw new BusinessRuleViolationException("BR-033",
                    "Item's hazard class is not permitted at location " + location.getCode());
        }
        List<StockBucketBalance> occupancy = balanceRepository.findByLocationId(location.getId());
        boolean hasStock = occupancy.stream().anyMatch(b -> b.getQuantity() != null && b.getQuantity().signum() > 0);
        var existing = occupancy.stream().filter(b -> b.getQuantity() != null && b.getQuantity().signum() > 0).findFirst();
        String existingItemId = existing.map(StockBucketBalance::getItemId).orElse(null);
        String existingLot = existing.map(StockBucketBalance::getLot).orElse(null);
        if (!location.acceptsMixing(hasStock, existingItemId, existingLot, item.getId(), dest.getLot())) {
            throw new BusinessRuleViolationException("BR-032",
                    "Location " + location.getCode() + "'s mixing rule forbids this item/lot combination");
        }
    }

    private void validateAvailability(MovementEndpoint source, BigDecimal quantity) {
        BigDecimal current = balanceRepository.findByBucketKey(source.bucketKey())
                .map(StockBucketBalance::getQuantity)
                .orElse(BigDecimal.ZERO);
        if (current.subtract(quantity).signum() < 0) {
            LegalEntity entity = legalEntityRepository.findById(source.getLegalEntityId())
                    .orElseThrow(() -> new NotFoundException("Legal entity " + source.getLegalEntityId() + " not found"));
            if (!entity.isAllowNegativeStock()) {
                throw new InsufficientStockException("Insufficient stock at bucket " + source.bucketKey(), current);
            }
        }
    }

    private MovementEndpoint toEndpoint(EndpointInput in) {
        if (in.systemBucket() != null) {
            return MovementEndpoint.system(in.systemBucket(), in.itemId());
        }
        return MovementEndpoint.builder()
                .legalEntityId(in.legalEntityId())
                .siteId(in.siteId())
                .locationId(in.locationId())
                .itemId(in.itemId())
                .lot(in.lot())
                .serial(in.serial())
                .ownership(in.ownership() == null ? OwnershipType.OWNED : in.ownership())
                .status(in.status() == null ? BucketStatus.UNRESTRICTED : in.status())
                .build();
    }

    @Override
    @Transactional
    public ReverseOutput reverse(ReverseInput input) {
        if (movementSetRepository.findByReversalOfSetId(input.movementSetId()).isPresent()) {
            throw new BusinessRuleViolationException("BR-001",
                    "Movement set " + input.movementSetId() + " has already been reversed");
        }
        List<Movement> originals = movementRepository.findByMovementSetId(input.movementSetId());
        if (originals.isEmpty()) {
            throw new NotFoundException("Movement set " + input.movementSetId() + " not found");
        }

        // BR-050: "No posting into a hard-closed period, by any role or interface, including reversals."
        LocalDate reversalDate = LocalDate.now();
        for (Movement original : originals) {
            String entityId = original.getSource().isSystem() ? original.getDest().getLegalEntityId()
                    : original.getSource().getLegalEntityId();
            if (entityId == null) {
                continue;
            }
            CostingPort.PeriodCheckResult check = costingPort.checkPeriodOpen(entityId, reversalDate);
            if (!check.open()) {
                throw new com.railcab.ims.common.LockedException(check.reasonIfClosed());
            }
        }

        MovementSet reversalSet = movementSetRepository.save(MovementSet.builder()
                .id(UUID.randomUUID().toString())
                .idempotencyKey("reversal:" + input.movementSetId())
                .postedAt(Instant.now())
                .actorId(input.actorId())
                .reversalOfSetId(input.movementSetId())
                .build());

        List<Movement> reversals = new ArrayList<>();
        for (Movement original : originals) {
            // Swap source/dest so the ledger balances the same way it did on the way in (BR-001).
            Movement reversal = Movement.builder()
                    .id(Ulid.next())
                    .movementSetId(reversalSet.getId())
                    .postedAt(Instant.now())
                    .effectiveDate(LocalDate.now())
                    .source(original.getDest())
                    .dest(original.getSource())
                    .quantity(original.getQuantity())
                    .reasonCode(REVERSAL_REASON_CODE)
                    .documentRef(original.getDocumentRef())
                    .unitCost(original.getUnitCost())
                    .currency(original.getCurrency())
                    .actorId(input.actorId())
                    .reversalOf(original.getId())
                    .build();
            if (!original.getDest().isSystem()) {
                balanceRepository.applyDelta(original.getDest(), original.getQuantity().negate());
            }
            if (!original.getSource().isSystem()) {
                balanceRepository.applyDelta(original.getSource(), original.getQuantity());
            }
            reversals.add(movementRepository.append(reversal));
        }
        auditRecorder.record("MovementSet", reversalSet.getId(), "REVERSE", input.actorId(),
                input.movementSetId(), reversalSet.getId(), input.reason());
        reversals.forEach(m -> eventPublisher.publish("stock.changed", m.getId(), m));
        return new ReverseOutput(reversalSet, reversals);
    }

    @Override
    public StockEnquiryOutput enquire(StockEnquiryInput input) {
        var page = balanceRepository.search(input.legalEntityId(), input.siteId(), input.locationId(),
                input.itemId(), input.lot(), input.serial(), PageRequest.of(input.page(), input.size()));
        return new StockEnquiryOutput(PageResult.from(page));
    }
}
