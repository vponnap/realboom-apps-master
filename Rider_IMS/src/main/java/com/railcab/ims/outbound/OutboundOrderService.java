package com.railcab.ims.outbound;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OutboundOrderState;
import com.railcab.ims.enums.ImsEnums.SystemBucket;
import com.railcab.ims.item.Item;
import com.railcab.ims.item.ItemRepository;
import com.railcab.ims.ledger.LedgerServiceUseCase;
import com.railcab.ims.ledger.StockBucketBalance;
import com.railcab.ims.traceability.Lot;
import com.railcab.ims.traceability.TraceabilityServiceUseCase;

/** §5.5 Picking, packing & shipping (OUT) — see {@link OutboundOrder}'s class comment for scope. */
@Service
public class OutboundOrderService implements OutboundOrderServiceUseCase {

    private final OutboundOrderRepository orderRepository;
    private final ItemRepository itemRepository;
    private final LedgerServiceUseCase ledgerService;
    private final TraceabilityServiceUseCase traceabilityService;
    private final AuditRecorder auditRecorder;

    public OutboundOrderService(OutboundOrderRepository orderRepository, ItemRepository itemRepository,
            LedgerServiceUseCase ledgerService, TraceabilityServiceUseCase traceabilityService,
            AuditRecorder auditRecorder) {
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.ledgerService = ledgerService;
        this.traceabilityService = traceabilityService;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public OrderOutput createOrder(CreateOrderInput input) {
        List<OutboundOrderLine> lines = input.lines().stream()
                .map(l -> OutboundOrderLine.builder().itemId(l.itemId()).quantity(l.quantity()).build())
                .toList();
        OutboundOrder order = OutboundOrder.builder()
                .id(UUID.randomUUID().toString())
                .channel(input.channel())
                .sourceRef(input.sourceRef())
                .legalEntityId(input.legalEntityId())
                .siteId(input.siteId())
                .customerRef(input.customerRef())
                .priority(input.priority())
                .promisedDate(input.promisedDate())
                .lines(lines)
                // FR-OUT-002: soft reservation happens automatically at order capture.
                .state(OutboundOrderState.RESERVED)
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        OutboundOrder saved = orderRepository.save(order);
        auditRecorder.record("OutboundOrder", saved.getId(), "CREATE", input.actorId(), null, saved.getSourceRef(), null);
        return new OrderOutput(saved);
    }

    @Override
    public OrderOutput allocate(AllocateInput input) {
        OutboundOrder order = find(input.orderId());
        requireState(order, OutboundOrderState.RESERVED, "Allocate");

        List<OutboundOrderLine> allocated = new ArrayList<>();
        boolean anyBackordered = false;
        for (OutboundOrderLine line : order.getLines()) {
            Optional<AllocationCandidate> candidate = findAllocationCandidate(order, line);
            if (candidate.isEmpty()) {
                allocated.add(line.toBuilder().backordered(true).build());
                anyBackordered = true;
                continue;
            }
            AllocationCandidate c = candidate.get();
            var unrestricted = new LedgerServiceUseCase.EndpointInput(null, order.getLegalEntityId(), order.getSiteId(),
                    c.locationId(), line.getItemId(), c.lot(), c.serial(), null, BucketStatus.UNRESTRICTED);
            var reserved = new LedgerServiceUseCase.EndpointInput(null, order.getLegalEntityId(), order.getSiteId(),
                    c.locationId(), line.getItemId(), c.lot(), c.serial(), null, BucketStatus.ALLOCATED);
            ledgerService.post(new LedgerServiceUseCase.PostInput("out-allocate:" + order.getId() + ":" + line.getItemId(),
                    LocalDate.now(), "ADJ-MANUAL", order.getSourceRef(),
                    List.of(new LedgerServiceUseCase.LineInput(unrestricted, reserved, line.getQuantity(), null, null)),
                    input.actorId(), null));
            allocated.add(line.toBuilder()
                    .allocatedLocationId(c.locationId()).allocatedLot(c.lot()).allocatedSerial(c.serial())
                    .backordered(false)
                    .build());
        }

        OutboundOrder updated = order.toBuilder()
                .lines(allocated)
                .state(anyBackordered ? OutboundOrderState.BACKORDER : OutboundOrderState.ALLOCATED)
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        OutboundOrder saved = orderRepository.save(updated);
        auditRecorder.record("OutboundOrder", saved.getId(), "ALLOCATE", input.actorId(), "RESERVED",
                saved.getState().name(), null);
        return new OrderOutput(saved);
    }

    private record AllocationCandidate(String locationId, String lot, String serial) {}

    /** FR-OUT-003 (simplified — see {@link OutboundOrder}'s class comment): FEFO when lot-tracked, else first available. */
    private Optional<AllocationCandidate> findAllocationCandidate(OutboundOrder order, OutboundOrderLine line) {
        Item item = itemRepository.findById(line.getItemId())
                .orElseThrow(() -> new NotFoundException("Item " + line.getItemId() + " not found"));
        var balances = ledgerService.enquire(new LedgerServiceUseCase.StockEnquiryInput(order.getLegalEntityId(),
                order.getSiteId(), null, line.getItemId(), null, null, 0, 1000)).balances().content();

        if (item.requiresLot()) {
            List<Lot> fefo = traceabilityService.fefoCandidates(new TraceabilityServiceUseCase.FefoCandidatesInput(
                    line.getItemId())).lots();
            for (Lot lot : fefo) {
                Optional<StockBucketBalance> match = balances.stream()
                        .filter(b -> b.getStatus() == BucketStatus.UNRESTRICTED)
                        .filter(b -> Objects.equals(b.getLot(), lot.getLotNumber()))
                        .filter(b -> b.getQuantity() != null && b.getQuantity().compareTo(line.getQuantity()) >= 0)
                        .findFirst();
                if (match.isPresent()) {
                    StockBucketBalance b = match.get();
                    return Optional.of(new AllocationCandidate(b.getLocationId(), b.getLot(), b.getSerial()));
                }
            }
            return Optional.empty();
        }

        return balances.stream()
                .filter(b -> b.getStatus() == BucketStatus.UNRESTRICTED)
                .filter(b -> b.getQuantity() != null && b.getQuantity().compareTo(line.getQuantity()) >= 0)
                .findFirst()
                .map(b -> new AllocationCandidate(b.getLocationId(), b.getLot(), b.getSerial()));
    }

    @Override
    public OrderOutput release(ReleaseInput input) {
        OutboundOrder order = find(input.orderId());
        requireState(order, OutboundOrderState.ALLOCATED, "Release");
        OutboundOrder updated = order.toBuilder()
                .state(OutboundOrderState.RELEASED)
                .waveId(input.waveId())
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new OrderOutput(orderRepository.save(updated));
    }

    @Override
    public OrderOutput startPicking(StartPickingInput input) {
        OutboundOrder order = find(input.orderId());
        requireState(order, OutboundOrderState.RELEASED, "StartPicking");
        OutboundOrder updated = order.toBuilder()
                .state(OutboundOrderState.PICKING)
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new OrderOutput(orderRepository.save(updated));
    }

    @Override
    public OrderOutput recordPick(RecordPickInput input) {
        OutboundOrder order = find(input.orderId());
        requireState(order, OutboundOrderState.PICKING, "RecordPick");
        OutboundOrderLine line = lineAt(order, input.lineIndex());

        // FR-OUT-007: scan verification of location/item/lot/serial.
        if (!Objects.equals(input.scannedLocationId(), line.getAllocatedLocationId())
                || !Objects.equals(input.scannedItemId(), line.getItemId())
                || !Objects.equals(input.scannedLot(), line.getAllocatedLot())
                || !Objects.equals(input.scannedSerial(), line.getAllocatedSerial())) {
            throw new BusinessRuleViolationException("FR-OUT-007", "Scan does not match the allocated location/item/lot/serial");
        }

        boolean short_ = input.pickedQuantity().compareTo(line.getQuantity()) < 0;
        List<OutboundOrderLine> lines = new ArrayList<>(order.getLines());
        lines.set(input.lineIndex(), line.toBuilder().pickedQuantity(input.pickedQuantity()).shortPicked(short_).build());
        OutboundOrder updated = order.toBuilder()
                .lines(lines)
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new OrderOutput(orderRepository.save(updated));
    }

    @Override
    public OrderOutput completePicking(CompletePickingInput input) {
        OutboundOrder order = find(input.orderId());
        requireState(order, OutboundOrderState.PICKING, "CompletePicking");
        boolean anyShort = order.getLines().stream().anyMatch(OutboundOrderLine::isShortPicked);
        boolean anyUnpicked = order.getLines().stream().anyMatch(l -> l.getPickedQuantity() == null);
        if (anyUnpicked) {
            throw new BusinessRuleViolationException("OUT-STATE", "Every line must be picked (or recorded short) before completing");
        }
        OutboundOrder updated = order.toBuilder()
                .state(anyShort ? OutboundOrderState.SHORT : OutboundOrderState.PICKED)
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        OutboundOrder saved = orderRepository.save(updated);
        auditRecorder.record("OutboundOrder", saved.getId(), "COMPLETE_PICKING", input.actorId(), "PICKING",
                saved.getState().name(), null);
        return new OrderOutput(saved);
    }

    @Override
    public OrderOutput packLine(PackLineInput input) {
        OutboundOrder order = find(input.orderId());
        if (order.getState() != OutboundOrderState.PICKED && order.getState() != OutboundOrderState.SHORT) {
            throw new BusinessRuleViolationException("OUT-STATE", "Only a PICKED or SHORT order can be packed");
        }
        OutboundOrderLine line = lineAt(order, input.lineIndex());
        BigDecimal expected = line.getPickedQuantity() == null ? BigDecimal.ZERO : line.getPickedQuantity();
        if (input.packedQuantity().compareTo(expected) != 0) {
            throw new BusinessRuleViolationException("FR-OUT-010",
                    "Packed quantity (" + input.packedQuantity() + ") does not match picked quantity (" + expected + ")");
        }
        List<OutboundOrderLine> lines = new ArrayList<>(order.getLines());
        lines.set(input.lineIndex(), line.toBuilder().packedQuantity(input.packedQuantity()).build());
        OutboundOrder updated = order.toBuilder()
                .lines(lines)
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new OrderOutput(orderRepository.save(updated));
    }

    @Override
    public OrderOutput completePacking(CompletePackingInput input) {
        OutboundOrder order = find(input.orderId());
        if (order.getState() != OutboundOrderState.PICKED && order.getState() != OutboundOrderState.SHORT) {
            throw new BusinessRuleViolationException("OUT-STATE", "Only a PICKED or SHORT order can be packed");
        }
        boolean anyUnpacked = order.getLines().stream().anyMatch(l -> l.getPackedQuantity() == null);
        if (anyUnpacked) {
            throw new BusinessRuleViolationException("OUT-STATE", "Every line must be packed before completing");
        }
        OutboundOrder updated = order.toBuilder()
                .state(OutboundOrderState.PACKED)
                .sscc("SSCC-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new OrderOutput(orderRepository.save(updated));
    }

    @Override
    public OrderOutput manifest(ManifestInput input) {
        OutboundOrder order = find(input.orderId());
        requireState(order, OutboundOrderState.PACKED, "Manifest");
        OutboundOrder updated = order.toBuilder()
                .state(OutboundOrderState.MANIFESTED)
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new OrderOutput(orderRepository.save(updated));
    }

    @Override
    public OrderOutput despatch(DespatchInput input) {
        OutboundOrder order = find(input.orderId());
        requireState(order, OutboundOrderState.MANIFESTED, "Despatch");

        List<LedgerServiceUseCase.LineInput> ledgerLines = order.getLines().stream()
                .map(line -> {
                    var allocatedBucket = new LedgerServiceUseCase.EndpointInput(null, order.getLegalEntityId(),
                            order.getSiteId(), line.getAllocatedLocationId(), line.getItemId(), line.getAllocatedLot(),
                            line.getAllocatedSerial(), null, BucketStatus.ALLOCATED);
                    var customerBucket = new LedgerServiceUseCase.EndpointInput(SystemBucket.CUSTOMER, null, null, null,
                            line.getItemId(), null, null, null, null);
                    BigDecimal qty = line.getPackedQuantity() != null ? line.getPackedQuantity() : line.getQuantity();
                    return new LedgerServiceUseCase.LineInput(allocatedBucket, customerBucket, qty, null, null);
                })
                .toList();

        // FR-OUT-013: post the despatch (issue) movement at trailer close, not at pick.
        LedgerServiceUseCase.PostOutput posted = ledgerService.post(new LedgerServiceUseCase.PostInput(
                "out-despatch:" + order.getId(), LocalDate.now(), "OUT-DESPATCH", order.getSourceRef(), ledgerLines,
                input.actorId(), null));

        OutboundOrder updated = order.toBuilder()
                .state(OutboundOrderState.SHIPPED)
                .despatchMovementSetId(posted.movementSet().getId())
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        OutboundOrder saved = orderRepository.save(updated);
        auditRecorder.record("OutboundOrder", saved.getId(), "DESPATCH", input.actorId(), "MANIFESTED", "SHIPPED", null);
        return new OrderOutput(saved);
    }

    @Override
    public OrderOutput cancel(CancelInput input) {
        OutboundOrder order = find(input.orderId());
        // FR-OUT-015: cancellation up to the point of pick start; the exception path after is not built.
        if (order.getState().ordinal() >= OutboundOrderState.PICKING.ordinal()) {
            throw new BusinessRuleViolationException("FR-OUT-015", "Cannot cancel an order that has started picking or beyond");
        }
        OutboundOrder updated = order.toBuilder()
                .state(OutboundOrderState.CANCELLED)
                .version(order.getVersion() + 1)
                .audit(order.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        OutboundOrder saved = orderRepository.save(updated);
        auditRecorder.record("OutboundOrder", saved.getId(), "CANCEL", input.actorId(), order.getState().name(),
                "CANCELLED", input.reason());
        return new OrderOutput(saved);
    }

    @Override
    public OrderOutput get(GetInput input) {
        return new OrderOutput(find(input.orderId()));
    }

    private OutboundOrderLine lineAt(OutboundOrder order, int index) {
        if (index < 0 || index >= order.getLines().size()) {
            throw new NotFoundException("Order line " + index + " not found");
        }
        return order.getLines().get(index);
    }

    private void requireState(OutboundOrder order, OutboundOrderState required, String action) {
        if (order.getState() != required) {
            throw new BusinessRuleViolationException("OUT-STATE-MACHINE",
                    "Cannot apply " + action + " to an order in status " + order.getState());
        }
    }

    private OutboundOrder find(String id) {
        return orderRepository.findById(id).orElseThrow(() -> new NotFoundException("Outbound order " + id + " not found"));
    }
}
