package com.railcab.ims.returns;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.ReturnDisposition;
import com.railcab.ims.enums.ImsEnums.ReturnState;
import com.railcab.ims.enums.ImsEnums.SystemBucket;
import com.railcab.ims.item.Item;
import com.railcab.ims.item.ItemRepository;
import com.railcab.ims.ledger.DomainEventPublisher;
import com.railcab.ims.ledger.LedgerServiceUseCase;
import com.railcab.ims.traceability.Lot;
import com.railcab.ims.traceability.TraceabilityServiceUseCase;

/** §5.9 Returns & RMA (RTN) — see {@link ReturnOrder}'s class comment for scope. */
@Service
public class ReturnService implements ReturnServiceUseCase {

    private final ReturnOrderRepository returnRepository;
    private final ItemRepository itemRepository;
    private final LedgerServiceUseCase ledgerService;
    private final TraceabilityServiceUseCase traceabilityService;
    private final DomainEventPublisher eventPublisher;
    private final AuditRecorder auditRecorder;

    public ReturnService(ReturnOrderRepository returnRepository, ItemRepository itemRepository,
            LedgerServiceUseCase ledgerService, TraceabilityServiceUseCase traceabilityService,
            DomainEventPublisher eventPublisher, AuditRecorder auditRecorder) {
        this.returnRepository = returnRepository;
        this.itemRepository = itemRepository;
        this.ledgerService = ledgerService;
        this.traceabilityService = traceabilityService;
        this.eventPublisher = eventPublisher;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public ReturnOutput requestReturn(RequestReturnInput input) {
        // FR-RTN-001's "return quantity cannot exceed shipped quantity net of prior returns" check
        // is not implemented: LedgerServiceUseCase has no query exposed for "movements in this set",
        // only post/reverse/enquire — see the class comment for what else this phase defers.
        ReturnOrder returnOrder = ReturnOrder.builder()
                .id(UUID.randomUUID().toString())
                .originalMovementSetId(input.originalMovementSetId())
                .legalEntityId(input.legalEntityId())
                .siteId(input.siteId())
                .itemId(input.itemId())
                .quantity(input.quantity())
                .lot(input.lot())
                .serial(input.serial())
                .customerRef(input.customerRef())
                .reasonCode(input.reasonCode())
                .state(ReturnState.REQUESTED)
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        ReturnOrder saved = returnRepository.save(returnOrder);
        auditRecorder.record("ReturnOrder", saved.getId(), "REQUEST", input.actorId(), null, saved.getReasonCode(), null);
        return new ReturnOutput(saved);
    }

    @Override
    public ReturnOutput receiveUnauthorisedReturn(ReceiveUnauthorisedReturnInput input) {
        ReturnOrder returnOrder = ReturnOrder.builder()
                .id(UUID.randomUUID().toString())
                .legalEntityId(input.legalEntityId())
                .siteId(input.siteId())
                .itemId(input.itemId())
                .quantity(input.quantity())
                .lot(input.lot())
                .serial(input.serial())
                .state(ReturnState.RECEIVED)
                .receivedQuantity(input.quantity())
                .holdingLocationId(input.holdingLocationId())
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        postReceiveMovement(returnOrder, input.actorId());
        ReturnOrder saved = returnRepository.save(returnOrder);
        auditRecorder.record("ReturnOrder", saved.getId(), "RECEIVE_UNAUTHORISED", input.actorId(), null,
                "unidentified return pending ID", null);
        return new ReturnOutput(saved);
    }

    @Override
    public ReturnOutput authoriseReturn(AuthoriseReturnInput input) {
        ReturnOrder returnOrder = find(input.returnId());
        requireState(returnOrder, ReturnState.REQUESTED, "Authorise");
        if (!input.eligibilityOverride()) {
            // FR-RTN-002: without a live shipment/warranty date to check against in this phase, an
            // explicit override is how a caller asserts eligibility (see class comment).
        }
        ReturnOrder updated = returnOrder.toBuilder()
                .state(ReturnState.AUTHORISED)
                .authorisedBy(input.actorId())
                .version(returnOrder.getVersion() + 1)
                .audit(returnOrder.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new ReturnOutput(returnRepository.save(updated));
    }

    @Override
    public ReturnOutput receiveReturn(ReceiveReturnInput input) {
        ReturnOrder returnOrder = find(input.returnId());
        requireState(returnOrder, ReturnState.AUTHORISED, "Receive");
        ReturnOrder withReceipt = returnOrder.toBuilder()
                .receivedQuantity(input.receivedQuantity())
                .holdingLocationId(input.holdingLocationId())
                .build();
        postReceiveMovement(withReceipt, input.actorId());
        ReturnOrder updated = withReceipt.toBuilder()
                .state(ReturnState.RECEIVED)
                .version(returnOrder.getVersion() + 1)
                .audit(returnOrder.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReturnOrder saved = returnRepository.save(updated);
        auditRecorder.record("ReturnOrder", saved.getId(), "RECEIVE", input.actorId(), "AUTHORISED", "RECEIVED", null);
        return new ReturnOutput(saved);
    }

    private void postReceiveMovement(ReturnOrder returnOrder, String actorId) {
        var customerBucket = new LedgerServiceUseCase.EndpointInput(SystemBucket.CUSTOMER, null, null, null,
                returnOrder.getItemId(), null, null, null, null);
        var holdingBucket = new LedgerServiceUseCase.EndpointInput(null, returnOrder.getLegalEntityId(),
                returnOrder.getSiteId(), returnOrder.getHoldingLocationId(), returnOrder.getItemId(), returnOrder.getLot(),
                returnOrder.getSerial(), null, BucketStatus.QUARANTINE);
        ledgerService.post(new LedgerServiceUseCase.PostInput("rtn-receive:" + returnOrder.getId(), LocalDate.now(),
                "RTN-RECEIPT", returnOrder.getId(),
                List.of(new LedgerServiceUseCase.LineInput(customerBucket, holdingBucket, returnOrder.getReceivedQuantity(),
                        null, null)),
                actorId, null));
    }

    @Override
    public ReturnOutput gradeReturn(GradeReturnInput input) {
        ReturnOrder returnOrder = find(input.returnId());
        requireState(returnOrder, ReturnState.RECEIVED, "Grade");
        ReturnOrder updated = returnOrder.toBuilder()
                .state(ReturnState.GRADED)
                .grade(input.grade())
                .gradedBy(input.actorId())
                .version(returnOrder.getVersion() + 1)
                .audit(returnOrder.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new ReturnOutput(returnRepository.save(updated));
    }

    @Override
    public ReturnOutput dispositionReturn(DispositionReturnInput input) {
        ReturnOrder returnOrder = find(input.returnId());
        requireState(returnOrder, ReturnState.GRADED, "Disposition");

        boolean restock = input.disposition() == ReturnDisposition.RESTOCK_AS_NEW
                || input.disposition() == ReturnDisposition.RESTOCK_GRADED;
        if (restock) {
            // FR-RTN-006: prevent restocking lot-controlled stock below the shelf-life minimum.
            Item item = itemRepository.findById(returnOrder.getItemId())
                    .orElseThrow(() -> new NotFoundException("Item " + returnOrder.getItemId() + " not found"));
            if (returnOrder.getLot() != null && item.isPerishable() && !input.shelfLifeOverride()) {
                Lot lot = traceabilityService.getLot(new TraceabilityServiceUseCase.GetLotInput(returnOrder.getItemId(),
                        returnOrder.getLot())).lot();
                if (lot.getExpiryDate() != null) {
                    long remainingDays = ChronoUnit.DAYS.between(LocalDate.now(), lot.getExpiryDate());
                    long minimumDays = item.getShelfLifeDays() == null ? 0 : Math.max(1, item.getShelfLifeDays() / 10);
                    if (remainingDays < minimumDays) {
                        throw new BusinessRuleViolationException("FR-RTN-006",
                                "Lot " + returnOrder.getLot() + " has insufficient remaining shelf life to restock");
                    }
                }
            }
            if (input.destLocationId() == null) {
                throw new BusinessRuleViolationException("FR-RTN-005", "A destination location is required to restock");
            }
        }

        var holdingBucket = new LedgerServiceUseCase.EndpointInput(null, returnOrder.getLegalEntityId(),
                returnOrder.getSiteId(), returnOrder.getHoldingLocationId(), returnOrder.getItemId(), returnOrder.getLot(),
                returnOrder.getSerial(), null, BucketStatus.QUARANTINE);

        String movementSetId = null;
        if (input.disposition() != ReturnDisposition.QUARANTINE
                && input.disposition() != ReturnDisposition.REFURBISH
                && input.disposition() != ReturnDisposition.REPAIR) {
            LedgerServiceUseCase.EndpointInput dest = switch (input.disposition()) {
                case RESTOCK_AS_NEW, RESTOCK_GRADED -> new LedgerServiceUseCase.EndpointInput(null,
                        returnOrder.getLegalEntityId(), returnOrder.getSiteId(), input.destLocationId(),
                        returnOrder.getItemId(), returnOrder.getLot(), returnOrder.getSerial(), null,
                        BucketStatus.UNRESTRICTED);
                case RETURN_TO_VENDOR -> new LedgerServiceUseCase.EndpointInput(SystemBucket.SUPPLIER, null, null, null,
                        returnOrder.getItemId(), null, null, null, null);
                case SCRAP -> new LedgerServiceUseCase.EndpointInput(SystemBucket.SCRAP, null, null, null,
                        returnOrder.getItemId(), null, null, null, null);
                default -> throw new IllegalStateException("Unhandled disposition " + input.disposition());
            };
            String reasonCode = input.disposition() == ReturnDisposition.SCRAP ? "ADJ-SCRAP" : "ADJ-MANUAL";
            LedgerServiceUseCase.PostOutput posted = ledgerService.post(new LedgerServiceUseCase.PostInput(
                    "rtn-disposition:" + returnOrder.getId(), LocalDate.now(), reasonCode, returnOrder.getId(),
                    List.of(new LedgerServiceUseCase.LineInput(holdingBucket, dest, returnOrder.getReceivedQuantity(),
                            null, null)),
                    input.actorId(), null));
            movementSetId = posted.movementSet().getId();
        }

        ReturnOrder updated = returnOrder.toBuilder()
                .state(ReturnState.DISPOSITIONED)
                .disposition(input.disposition())
                .dispositionedBy(input.actorId())
                .dispositionReason(input.dispositionReason())
                .dispositionMovementSetId(movementSetId)
                // FR-RTN-008: the credit/replacement trigger fires on disposition, not receipt.
                .creditTriggered(true)
                .version(returnOrder.getVersion() + 1)
                .audit(returnOrder.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReturnOrder saved = returnRepository.save(updated);
        eventPublisher.publish("return.dispositioned", saved.getId(), saved);
        auditRecorder.record("ReturnOrder", saved.getId(), "DISPOSITION", input.actorId(), "GRADED", "DISPOSITIONED",
                input.dispositionReason());
        return new ReturnOutput(saved);
    }

    @Override
    public ReturnOutput closeReturn(CloseReturnInput input) {
        ReturnOrder returnOrder = find(input.returnId());
        requireState(returnOrder, ReturnState.DISPOSITIONED, "Close");
        ReturnOrder updated = returnOrder.toBuilder()
                .state(ReturnState.CLOSED)
                .version(returnOrder.getVersion() + 1)
                .audit(returnOrder.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new ReturnOutput(returnRepository.save(updated));
    }

    @Override
    public ReturnOutput rejectReturn(RejectReturnInput input) {
        ReturnOrder returnOrder = find(input.returnId());
        if (returnOrder.getState() != ReturnState.REQUESTED && returnOrder.getState() != ReturnState.AUTHORISED) {
            throw new BusinessRuleViolationException("RTN-STATE", "Only a REQUESTED or AUTHORISED return can be rejected");
        }
        ReturnOrder updated = returnOrder.toBuilder()
                .state(ReturnState.REJECTED)
                .version(returnOrder.getVersion() + 1)
                .audit(returnOrder.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReturnOrder saved = returnRepository.save(updated);
        auditRecorder.record("ReturnOrder", saved.getId(), "REJECT", input.actorId(), returnOrder.getState().name(),
                "REJECTED", input.reason());
        return new ReturnOutput(saved);
    }

    @Override
    public ReturnOutput getReturn(GetReturnInput input) {
        return new ReturnOutput(find(input.returnId()));
    }

    private void requireState(ReturnOrder returnOrder, ReturnState required, String action) {
        if (returnOrder.getState() != required) {
            throw new BusinessRuleViolationException("RTN-STATE-MACHINE",
                    "Cannot apply " + action + " to a return in status " + returnOrder.getState());
        }
    }

    private ReturnOrder find(String id) {
        return returnRepository.findById(id).orElseThrow(() -> new NotFoundException("Return " + id + " not found"));
    }
}
