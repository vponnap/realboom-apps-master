package com.railcab.ims.receiving;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.LocationType;
import com.railcab.ims.enums.ImsEnums.ReceiptSourceType;
import com.railcab.ims.enums.ImsEnums.ReceiptState;
import com.railcab.ims.enums.ImsEnums.SystemBucket;
import com.railcab.ims.item.Item;
import com.railcab.ims.item.ItemRepository;
import com.railcab.ims.ledger.LedgerServiceUseCase;
import com.railcab.ims.location.Location;
import com.railcab.ims.location.LocationRepository;

/**
 * §5.3 Goods receipt & putaway (RCV) — see {@link ReceiptDocument}'s class comment for scope.
 */
@Service
public class ReceiptService implements ReceiptServiceUseCase {

    /** FR-RCV-003: over-receipt tolerance — simplified to one global default, not per-supplier/item configurable. */
    private static final BigDecimal DEFAULT_TOLERANCE_FRACTION = new BigDecimal("0.05");

    private final ReceiptRepository receiptRepository;
    private final ItemRepository itemRepository;
    private final LocationRepository locationRepository;
    private final LedgerServiceUseCase ledgerService;
    private final AuditRecorder auditRecorder;

    public ReceiptService(ReceiptRepository receiptRepository, ItemRepository itemRepository,
            LocationRepository locationRepository, LedgerServiceUseCase ledgerService, AuditRecorder auditRecorder) {
        this.receiptRepository = receiptRepository;
        this.itemRepository = itemRepository;
        this.locationRepository = locationRepository;
        this.ledgerService = ledgerService;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public ReceiptOutput openReceipt(OpenReceiptInput input) {
        if (input.sourceType() == ReceiptSourceType.BLIND && !StringUtils.hasText(input.blindReason())) {
            throw new BusinessRuleViolationException("FR-RCV-001", "A blind receipt requires a reason");
        }
        Instant now = Instant.now();
        ReceiptDocument receipt = ReceiptDocument.builder()
                .id(UUID.randomUUID().toString())
                .reference("GRN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .sourceType(input.sourceType())
                .sourceRef(input.sourceRef())
                .legalEntityId(input.legalEntityId())
                .siteId(input.siteId())
                .supplierRef(input.supplierRef())
                .blindReason(input.blindReason())
                .blindApprover(input.blindApprover())
                .state(ReceiptState.IN_PROGRESS)
                .audit(AuditInfo.createdBy(input.actorId(), now))
                .build();
        ReceiptDocument saved = receiptRepository.save(receipt);
        auditRecorder.record("Receipt", saved.getId(), "OPEN", input.actorId(), null, saved.getReference(), null);
        return new ReceiptOutput(saved);
    }

    @Override
    public ReceiptOutput addLine(AddLineInput input) {
        ReceiptDocument receipt = find(input.receiptId());
        if (receipt.getState() != ReceiptState.IN_PROGRESS) {
            throw new BusinessRuleViolationException("RCV-STATE", "Lines can only be added while a receipt is IN_PROGRESS");
        }
        Item item = itemRepository.findById(input.itemId())
                .orElseThrow(() -> new NotFoundException("Item " + input.itemId() + " not found"));

        // FR-RCV-005: reject stock below shelf-life minimum unless overridden.
        if (input.expiryDate() != null && item.isPerishable() && !input.shelfLifeOverride()) {
            long remainingDays = ChronoUnit.DAYS.between(LocalDate.now(), input.expiryDate());
            long minimumDays = item.getShelfLifeDays() == null ? 0 : Math.max(1, item.getShelfLifeDays() / 10);
            if (remainingDays < minimumDays) {
                throw new BusinessRuleViolationException("FR-RCV-005",
                        "Remaining shelf life (" + remainingDays + " days) is below the minimum (" + minimumDays
                                + " days) for item " + item.getSku());
            }
        }

        // FR-RCV-003: over-receipt tolerance.
        if (input.expectedQuantity() != null) {
            BigDecimal toleranceCap = input.expectedQuantity().multiply(BigDecimal.ONE.add(DEFAULT_TOLERANCE_FRACTION));
            if (input.receivedQuantity().compareTo(toleranceCap) > 0 && !input.overToleranceApproved()) {
                throw new BusinessRuleViolationException("FR-RCV-003",
                        "Received quantity exceeds the " + DEFAULT_TOLERANCE_FRACTION.multiply(new BigDecimal(100))
                                + "% over-receipt tolerance; supervisor approval is required");
            }
        }

        String destLocationId = suggestPutawayLocation(receipt.getSiteId(), item);

        ReceiptLine line = ReceiptLine.builder()
                .itemId(input.itemId())
                .expectedQuantity(input.expectedQuantity())
                .receivedQuantity(input.receivedQuantity())
                .lot(input.lot())
                .serial(input.serial())
                .expiryDate(input.expiryDate())
                .unitCost(input.unitCost())
                .destLocationId(destLocationId)
                .requiresInspection(input.requiresInspection())
                .overToleranceApproved(input.overToleranceApproved())
                .overToleranceApprover(input.overToleranceApprover())
                .damaged(input.damaged())
                .notes(input.notes())
                .build();

        List<ReceiptLine> lines = new ArrayList<>(receipt.getLines());
        lines.add(line);
        ReceiptDocument updated = receipt.toBuilder()
                .lines(lines)
                .version(receipt.getVersion() + 1)
                .audit(receipt.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new ReceiptOutput(receiptRepository.save(updated));
    }

    /** FR-RCV-008: directed putaway — simplified to "first compatible ACTIVE storage/pick-face location, else the receiving dock." */
    private String suggestPutawayLocation(String siteId, Item item) {
        List<Location> candidates = locationRepository.findBySiteId(siteId);
        Optional<Location> compatible = candidates.stream()
                .filter(l -> l.getLocationType() == LocationType.STORAGE || l.getLocationType() == LocationType.PICK_FACE)
                .filter(Location::acceptsInbound)
                .filter(l -> l.acceptsTemperature(item.getTemperatureBand()))
                .filter(l -> l.acceptsHazmat(item.getHazmatClass()))
                .findFirst();
        if (compatible.isPresent()) {
            return compatible.get().getId();
        }
        // Overflow: route to the site's receiving dock rather than failing (FR-RCV-008).
        return candidates.stream()
                .filter(l -> l.getLocationType() == LocationType.RECEIVING)
                .findFirst()
                .map(Location::getId)
                .orElseThrow(() -> new BusinessRuleViolationException("FR-RCV-008",
                        "No compatible storage location or receiving dock exists at site " + siteId));
    }

    @Override
    public ReceiptOutput postReceipt(PostReceiptInput input) {
        ReceiptDocument receipt = find(input.receiptId());
        if (receipt.getState() != ReceiptState.IN_PROGRESS) {
            throw new BusinessRuleViolationException("RCV-STATE", "Only an IN_PROGRESS receipt can be posted");
        }
        if (receipt.getLines().isEmpty()) {
            throw new BusinessRuleViolationException("RCV-STATE", "Cannot post a receipt with no lines");
        }
        String reasonCode = receipt.getSourceType() == ReceiptSourceType.BLIND ? "BLIND-RCPT" : "PO-RCPT";

        List<LedgerServiceUseCase.LineInput> ledgerLines = receipt.getLines().stream()
                .map(line -> new LedgerServiceUseCase.LineInput(
                        new LedgerServiceUseCase.EndpointInput(SystemBucket.SUPPLIER, null, null, null, line.getItemId(),
                                null, null, null, null),
                        new LedgerServiceUseCase.EndpointInput(null, receipt.getLegalEntityId(), receipt.getSiteId(),
                                line.getDestLocationId(), line.getItemId(), line.getLot(), line.getSerial(), null,
                                line.isRequiresInspection() ? BucketStatus.QUARANTINE : BucketStatus.UNRESTRICTED),
                        line.getReceivedQuantity(), line.getUnitCost(), null))
                .toList();

        LedgerServiceUseCase.PostOutput posted = ledgerService.post(new LedgerServiceUseCase.PostInput(
                "receipt:" + receipt.getId(), input.effectiveDate(), reasonCode, receipt.getReference(), ledgerLines,
                input.actorId(), null));

        ReceiptDocument updated = receipt.toBuilder()
                .state(ReceiptState.PUTAWAY_PENDING)
                .movementSetId(posted.movementSet().getId())
                .version(receipt.getVersion() + 1)
                .audit(receipt.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReceiptDocument saved = receiptRepository.save(updated);
        auditRecorder.record("Receipt", saved.getId(), "POST", input.actorId(), "IN_PROGRESS", "PUTAWAY_PENDING", null);
        return new ReceiptOutput(saved);
    }

    @Override
    public ReceiptOutput releaseFromQuarantine(ReleaseFromQuarantineInput input) {
        ReceiptDocument receipt = find(input.receiptId());
        if (input.lineIndex() < 0 || input.lineIndex() >= receipt.getLines().size()) {
            throw new NotFoundException("Receipt line " + input.lineIndex() + " not found");
        }
        ReceiptLine line = receipt.getLines().get(input.lineIndex());
        if (!line.isRequiresInspection()) {
            throw new BusinessRuleViolationException("RCV-STATE", "This line was never quarantined");
        }
        // BR-042: releases from quarantine by posting a status-change movement (quarantine bucket -> unrestricted bucket).
        var quarantined = new LedgerServiceUseCase.EndpointInput(null, receipt.getLegalEntityId(), receipt.getSiteId(),
                line.getDestLocationId(), line.getItemId(), line.getLot(), line.getSerial(), null, BucketStatus.QUARANTINE);
        var released = new LedgerServiceUseCase.EndpointInput(null, receipt.getLegalEntityId(), receipt.getSiteId(),
                line.getDestLocationId(), line.getItemId(), line.getLot(), line.getSerial(), null, BucketStatus.UNRESTRICTED);
        ledgerService.post(new LedgerServiceUseCase.PostInput("receipt-release:" + receipt.getId() + ":" + input.lineIndex(),
                LocalDate.now(), "ADJ-MANUAL", receipt.getReference(),
                List.of(new LedgerServiceUseCase.LineInput(quarantined, released, line.getReceivedQuantity(), null, null)),
                input.actorId(), null));

        List<ReceiptLine> lines = new ArrayList<>(receipt.getLines());
        lines.set(input.lineIndex(), line.toBuilder().requiresInspection(false).build());
        ReceiptDocument updated = receipt.toBuilder().lines(lines).version(receipt.getVersion() + 1)
                .audit(receipt.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReceiptDocument saved = receiptRepository.save(updated);
        auditRecorder.record("Receipt", saved.getId(), "RELEASE_QUARANTINE", input.actorId(), "QUARANTINE",
                "UNRESTRICTED", "line " + input.lineIndex());
        return new ReceiptOutput(saved);
    }

    @Override
    public CloseReceiptOutput closeReceipt(CloseReceiptInput input) {
        ReceiptDocument receipt = find(input.receiptId());
        if (receipt.getState() != ReceiptState.PUTAWAY_PENDING) {
            throw new BusinessRuleViolationException("RCV-STATE", "Only a PUTAWAY_PENDING receipt can be closed");
        }
        List<LineVariance> variances = receipt.getLines().stream()
                .filter(l -> l.getExpectedQuantity() != null)
                .map(l -> new LineVariance(l.getItemId(), l.getExpectedQuantity(), l.getReceivedQuantity(),
                        l.getReceivedQuantity().subtract(l.getExpectedQuantity())))
                .toList();
        ReceiptDocument updated = receipt.toBuilder()
                .state(ReceiptState.CLOSED)
                .version(receipt.getVersion() + 1)
                .audit(receipt.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReceiptDocument saved = receiptRepository.save(updated);
        auditRecorder.record("Receipt", saved.getId(), "CLOSE", input.actorId(), "PUTAWAY_PENDING", "CLOSED", null);
        return new CloseReceiptOutput(saved, variances);
    }

    @Override
    public ReceiptOutput reverseReceipt(ReverseReceiptInput input) {
        ReceiptDocument receipt = find(input.receiptId());
        if (receipt.getState() != ReceiptState.PUTAWAY_PENDING && receipt.getState() != ReceiptState.CLOSED) {
            throw new BusinessRuleViolationException("FR-RCV-015", "Only a posted (putaway-pending or closed) receipt can be reversed");
        }
        if (receipt.getMovementSetId() == null) {
            throw new BusinessRuleViolationException("FR-RCV-015", "Receipt has no posted movement set to reverse");
        }
        ledgerService.reverse(new LedgerServiceUseCase.ReverseInput(receipt.getMovementSetId(), input.reason(), input.actorId()));
        ReceiptDocument updated = receipt.toBuilder()
                .state(ReceiptState.REVERSED)
                .version(receipt.getVersion() + 1)
                .audit(receipt.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReceiptDocument saved = receiptRepository.save(updated);
        auditRecorder.record("Receipt", saved.getId(), "REVERSE", input.actorId(), receipt.getState().name(),
                "REVERSED", input.reason());
        return new ReceiptOutput(saved);
    }

    @Override
    public ReceiptOutput getReceipt(GetReceiptInput input) {
        return new ReceiptOutput(find(input.receiptId()));
    }

    private ReceiptDocument find(String id) {
        return receiptRepository.findById(id).orElseThrow(() -> new NotFoundException("Receipt " + id + " not found"));
    }
}
