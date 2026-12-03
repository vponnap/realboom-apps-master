package com.railcab.ims.transfer;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.LocationLevel;
import com.railcab.ims.enums.ImsEnums.LocationStatus;
import com.railcab.ims.enums.ImsEnums.LocationType;
import com.railcab.ims.enums.ImsEnums.MixingRule;
import com.railcab.ims.enums.ImsEnums.TransferPriceMethod;
import com.railcab.ims.enums.ImsEnums.TransferState;
import com.railcab.ims.item.ItemRepository;
import com.railcab.ims.ledger.LedgerServiceUseCase;
import com.railcab.ims.location.Location;
import com.railcab.ims.location.LocationRepository;
import com.railcab.ims.location.LocationServiceUseCase;

/**
 * §5.6 Inter-site transfers (TRF) — see {@link TransferOrder}'s class comment for scope.
 *
 * <p>In-transit stock is a real {@code Location} of type TRANSIT, one per site, lazily created the
 * first time a transfer despatches from that site (see {@link #resolveOrCreateTransitLocation}).
 * This was chosen over inventing a separate siteless "virtual location" concept: it reuses the
 * existing {@code Location} aggregate and its repository untouched, keeps in-transit stock visible
 * to the same stock-enquiry API as everything else, and the ledger's own TRANSIT-type exemption
 * (added to {@code LedgerService.validateDestinationLocation}) lets any item pass through it
 * regardless of temperature/hazmat/mixing constraints, since it's a logical holding pen, not
 * physical storage.
 */
@Service
public class TransferService implements TransferServiceUseCase {

    private final TransferOrderRepository transferRepository;
    private final LocationRepository locationRepository;
    private final LocationServiceUseCase locationService;
    private final ItemRepository itemRepository;
    private final LedgerServiceUseCase ledgerService;
    private final AuditRecorder auditRecorder;

    public TransferService(TransferOrderRepository transferRepository, LocationRepository locationRepository,
            LocationServiceUseCase locationService, ItemRepository itemRepository, LedgerServiceUseCase ledgerService,
            AuditRecorder auditRecorder) {
        this.transferRepository = transferRepository;
        this.locationRepository = locationRepository;
        this.locationService = locationService;
        this.itemRepository = itemRepository;
        this.ledgerService = ledgerService;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public TransferOutput createTransfer(CreateTransferInput input) {
        Location sourceSite = requireActiveSite(input.sourceSiteId());
        Location destSite = requireActiveSite(input.destSiteId());
        itemRepository.findById(input.itemId())
                .orElseThrow(() -> new NotFoundException("Item " + input.itemId() + " not found"));
        if (input.quantity() == null || input.quantity().signum() <= 0) {
            throw new BusinessRuleViolationException("BR-003", "Transfer quantity must be positive");
        }

        TransferOrder transfer = TransferOrder.builder()
                .id(UUID.randomUUID().toString())
                .sourceEntityId(sourceSite.getOwningEntityId())
                .sourceSiteId(input.sourceSiteId())
                .sourceLocationId(input.sourceLocationId())
                .destEntityId(destSite.getOwningEntityId())
                .destSiteId(input.destSiteId())
                .itemId(input.itemId())
                .quantity(input.quantity())
                .lot(input.lot())
                .serial(input.serial())
                .state(TransferState.DRAFT)
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        TransferOrder saved = transferRepository.save(transfer);
        auditRecorder.record("TransferOrder", saved.getId(), "CREATE", input.actorId(), null,
                input.sourceSiteId() + " -> " + input.destSiteId(), null);
        return new TransferOutput(saved);
    }

    private Location requireActiveSite(String siteId) {
        Location site = locationRepository.findById(siteId)
                .orElseThrow(() -> new NotFoundException("Site " + siteId + " not found"));
        if (!site.isSiteRoot()) {
            throw new BusinessRuleViolationException("FR-TRF-001", siteId + " is not a site root");
        }
        if (site.getStatus() != LocationStatus.ACTIVE) {
            throw new BusinessRuleViolationException("FR-TRF-001", "Site " + siteId + " is not ACTIVE");
        }
        return site;
    }

    @Override
    public TransferOutput releaseTransfer(ReleaseTransferInput input) {
        TransferOrder transfer = find(input.transferId());
        requireState(transfer, TransferState.DRAFT, "Release");
        TransferOrder updated = transfer.toBuilder()
                .state(TransferState.RELEASED)
                .version(transfer.getVersion() + 1)
                .audit(transfer.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new TransferOutput(transferRepository.save(updated));
    }

    @Override
    public TransferOutput despatchTransfer(DespatchTransferInput input) {
        TransferOrder transfer = find(input.transferId());
        requireState(transfer, TransferState.RELEASED, "Despatch");

        TransferPriceMethod priceMethod = input.priceMethod() == null ? TransferPriceMethod.NOT_APPLICABLE : input.priceMethod();
        if (transfer.isCrossEntity() && priceMethod == TransferPriceMethod.NOT_APPLICABLE) {
            throw new BusinessRuleViolationException("FR-TRF-003",
                    "A price method is required when source and destination entities differ");
        }
        if (transfer.isCrossEntity() && input.transferPrice() == null) {
            throw new BusinessRuleViolationException("FR-TRF-003", "A transfer price is required for a cross-entity transfer");
        }

        String transitLocationId = resolveOrCreateTransitLocation(transfer.getSourceSiteId(), input.actorId());

        var sourceBucket = new LedgerServiceUseCase.EndpointInput(null, transfer.getSourceEntityId(),
                transfer.getSourceSiteId(), transfer.getSourceLocationId(), transfer.getItemId(), transfer.getLot(),
                transfer.getSerial(), null, null);
        var transitBucket = new LedgerServiceUseCase.EndpointInput(null,
                transfer.isCrossEntity() ? transfer.getDestEntityId() : transfer.getSourceEntityId(),
                transfer.getSourceSiteId(), transitLocationId, transfer.getItemId(), transfer.getLot(),
                transfer.getSerial(), null, com.railcab.ims.enums.ImsEnums.BucketStatus.IN_TRANSIT);

        LedgerServiceUseCase.PostOutput posted = ledgerService.post(new LedgerServiceUseCase.PostInput(
                "transfer-despatch:" + transfer.getId(), LocalDate.now(), "TRF-DESPATCH", transfer.getId(),
                List.of(new LedgerServiceUseCase.LineInput(sourceBucket, transitBucket, transfer.getQuantity(),
                        input.transferPrice(), input.currency())),
                input.actorId(), null));

        TransferOrder updated = transfer.toBuilder()
                .state(TransferState.IN_TRANSIT)
                .priceMethod(priceMethod)
                .transferPrice(input.transferPrice())
                .currency(input.currency())
                .fxRate(input.fxRate())
                .despatchedAt(Instant.now())
                .despatchMovementSetId(posted.movementSet().getId())
                .version(transfer.getVersion() + 1)
                .audit(transfer.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        TransferOrder saved = transferRepository.save(updated);
        auditRecorder.record("TransferOrder", saved.getId(), "DESPATCH", input.actorId(), "RELEASED", "IN_TRANSIT", null);
        return new TransferOutput(saved);
    }

    /** FR-LOC-010/§4.3: one lazily-created TRANSIT-type location per site. */
    private String resolveOrCreateTransitLocation(String siteId, String actorId) {
        Optional<Location> existing = locationRepository.findBySiteId(siteId).stream()
                .filter(l -> l.getLocationType() == LocationType.TRANSIT)
                .findFirst();
        if (existing.isPresent()) {
            return existing.get().getId();
        }
        Location created = locationService.createChild(new LocationServiceUseCase.CreateChildInput(siteId, "TRANSIT",
                "In-Transit", LocationLevel.ZONE, LocationType.TRANSIT, null, null, null, MixingRule.ANY, null,
                java.util.Set.of(), false, false, actorId)).location();
        return created.getId();
    }

    @Override
    public TransferOutput receiveTransfer(ReceiveTransferInput input) {
        TransferOrder transfer = find(input.transferId());
        requireState(transfer, TransferState.IN_TRANSIT, "Receive");

        BigDecimal received = input.actualReceivedQuantity() == null ? transfer.getQuantity() : input.actualReceivedQuantity();
        boolean discrepancy = received.compareTo(transfer.getQuantity()) != 0;

        String transitLocationId = resolveOrCreateTransitLocation(transfer.getSourceSiteId(), input.actorId());
        var transitBucket = new LedgerServiceUseCase.EndpointInput(null,
                transfer.isCrossEntity() ? transfer.getDestEntityId() : transfer.getSourceEntityId(),
                transfer.getSourceSiteId(), transitLocationId, transfer.getItemId(), transfer.getLot(),
                transfer.getSerial(), null, com.railcab.ims.enums.ImsEnums.BucketStatus.IN_TRANSIT);
        var destBucket = new LedgerServiceUseCase.EndpointInput(null, transfer.getDestEntityId(), transfer.getDestSiteId(),
                input.destLocationId(), transfer.getItemId(), transfer.getLot(), transfer.getSerial(), null, null);

        LedgerServiceUseCase.PostOutput posted = ledgerService.post(new LedgerServiceUseCase.PostInput(
                "transfer-receipt:" + transfer.getId(), LocalDate.now(), "TRF-RECEIPT", transfer.getId(),
                List.of(new LedgerServiceUseCase.LineInput(transitBucket, destBucket, received,
                        transfer.getTransferPrice(), transfer.getCurrency())),
                input.actorId(), null));

        TransferOrder updated = transfer.toBuilder()
                .state(TransferState.RECEIVED)
                .destLocationId(input.destLocationId())
                .actualReceivedQuantity(received)
                .discrepancyNoted(discrepancy)
                .receivedAt(Instant.now())
                .receiptMovementSetId(posted.movementSet().getId())
                .version(transfer.getVersion() + 1)
                .audit(transfer.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        TransferOrder saved = transferRepository.save(updated);
        auditRecorder.record("TransferOrder", saved.getId(), "RECEIVE", input.actorId(), "IN_TRANSIT", "RECEIVED",
                discrepancy ? "discrepancy: expected " + transfer.getQuantity() + ", received " + received : null);
        return new TransferOutput(saved);
    }

    @Override
    public TransferOutput closeTransfer(CloseTransferInput input) {
        TransferOrder transfer = find(input.transferId());
        requireState(transfer, TransferState.RECEIVED, "Close");
        TransferOrder updated = transfer.toBuilder()
                .state(TransferState.CLOSED)
                .version(transfer.getVersion() + 1)
                .audit(transfer.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new TransferOutput(transferRepository.save(updated));
    }

    @Override
    public TransferOutput cancelTransfer(CancelTransferInput input) {
        TransferOrder transfer = find(input.transferId());
        if (transfer.getState() != TransferState.DRAFT && transfer.getState() != TransferState.RELEASED) {
            throw new BusinessRuleViolationException("FR-TRF-008", "Only a not-yet-despatched transfer can be cancelled");
        }
        TransferOrder updated = transfer.toBuilder()
                .state(TransferState.CANCELLED)
                .version(transfer.getVersion() + 1)
                .audit(transfer.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        TransferOrder saved = transferRepository.save(updated);
        auditRecorder.record("TransferOrder", saved.getId(), "CANCEL", input.actorId(), transfer.getState().name(),
                "CANCELLED", input.reason());
        return new TransferOutput(saved);
    }

    @Override
    public TransferOutput getTransfer(GetTransferInput input) {
        return new TransferOutput(find(input.transferId()));
    }

    private void requireState(TransferOrder transfer, TransferState required, String action) {
        if (transfer.getState() != required) {
            throw new BusinessRuleViolationException("TRF-STATE-MACHINE",
                    "Cannot apply " + action + " to a transfer in status " + transfer.getState());
        }
    }

    private TransferOrder find(String id) {
        return transferRepository.findById(id).orElseThrow(() -> new NotFoundException("Transfer " + id + " not found"));
    }
}
