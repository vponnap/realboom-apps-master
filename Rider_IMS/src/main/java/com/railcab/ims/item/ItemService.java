package com.railcab.ims.item;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.common.PageResult;
import com.railcab.ims.enums.ImsEnums.ItemStatus;

@Service
public class ItemService implements ItemServiceUseCase {

    private final ItemRepository repository;
    private final ItemStockStatusPort stockStatusPort;
    private final AuditRecorder auditRecorder;

    public ItemService(ItemRepository repository, ItemStockStatusPort stockStatusPort, AuditRecorder auditRecorder) {
        this.repository = repository;
        this.stockStatusPort = stockStatusPort;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public CreateOutput create(CreateInput input) {
        if (repository.existsBySkuIgnoreCase(input.sku())) {
            throw new BusinessRuleViolationException("FR-ITM-001",
                    "An item with SKU '" + input.sku() + "' already exists");
        }
        Instant now = Instant.now();
        Item item = Item.builder()
                .id(UUID.randomUUID().toString())
                .sku(input.sku())
                .description(input.description())
                .itemType(input.itemType())
                .status(ItemStatus.DRAFT)
                .baseUom(input.baseUom())
                .trackingMode(input.trackingMode())
                .perishable(input.perishable())
                .shelfLifeDays(input.shelfLifeDays())
                .categoryId(input.categoryId())
                .hazmatClass(input.hazmatClass())
                .temperatureBand(input.temperatureBand())
                .version(0)
                .audit(AuditInfo.createdBy(input.actorId(), now))
                .build();
        Item saved = repository.save(item);
        auditRecorder.record("Item", saved.getId(), "CREATE", input.actorId(), null, saved.getSku(), null);
        return new CreateOutput(saved);
    }

    @Override
    public UpdateOutput update(UpdateInput input) {
        Item item = find(input.id());
        if (item.getStatus() == ItemStatus.OBSOLETE) {
            throw new BusinessRuleViolationException("ITEM-STATE-MACHINE", "Obsolete items are terminal and cannot be edited");
        }
        boolean changingImmutableFields = !java.util.Objects.equals(item.getBaseUom(), input.baseUom())
                || item.getTrackingMode() != input.trackingMode();
        if (changingImmutableFields && stockStatusPort.hasAnyMovement(item.getId())) {
            throw new BusinessRuleViolationException("FR-ITM-005",
                    "baseUom/trackingMode are immutable once a movement exists for item " + item.getId());
        }
        Item updated = item.toBuilder()
                .description(input.description())
                .baseUom(input.baseUom())
                .trackingMode(input.trackingMode())
                .perishable(input.perishable())
                .shelfLifeDays(input.shelfLifeDays())
                .categoryId(input.categoryId())
                .hazmatClass(input.hazmatClass())
                .temperatureBand(input.temperatureBand())
                .version(item.getVersion() + 1)
                .audit(item.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        Item saved = repository.save(updated);
        auditRecorder.record("Item", saved.getId(), "UPDATE", input.actorId(), null, null, null);
        return new UpdateOutput(saved);
    }

    @Override
    public GetOutput get(GetInput input) {
        return new GetOutput(find(input.id()));
    }

    @Override
    public SearchOutput search(SearchInput input) {
        var page = repository.search(input.query(), PageRequest.of(input.page(), input.size()));
        return new SearchOutput(PageResult.from(page));
    }

    @Override
    public TransitionOutput submit(SubmitInput input) {
        Item item = find(input.id());
        requireStatus(item, ItemStatus.DRAFT, "Submit");
        List<String> gateErrors = item.gateFieldErrors();
        if (!gateErrors.isEmpty()) {
            throw new BusinessRuleViolationException("FR-ITM-006",
                    "Item fails the field-completeness gate: " + String.join("; ", gateErrors));
        }
        return transition(item, ItemStatus.PENDING_APPROVAL, "SUBMIT", input.actorId(), null);
    }

    @Override
    public TransitionOutput approve(ApproveInput input) {
        Item item = find(input.id());
        requireStatus(item, ItemStatus.PENDING_APPROVAL, "Approve");
        String author = item.getAudit().getUpdatedBy();
        if (author != null && author.equals(input.actorId())) {
            throw new BusinessRuleViolationException("FR-ITM-007",
                    "The user who created or last edited this draft cannot approve it (four-eyes)");
        }
        return transition(item, ItemStatus.ACTIVE, "APPROVE", input.actorId(), null);
    }

    @Override
    public TransitionOutput reject(RejectInput input) {
        Item item = find(input.id());
        requireStatus(item, ItemStatus.PENDING_APPROVAL, "Reject");
        if (!StringUtils.hasText(input.reason())) {
            throw new BusinessRuleViolationException("FR-ITM-006", "A rejection reason is mandatory");
        }
        return transition(item, ItemStatus.DRAFT, "REJECT", input.actorId(), input.reason());
    }

    @Override
    public TransitionOutput restrict(RestrictInput input) {
        Item item = find(input.id());
        requireStatus(item, ItemStatus.ACTIVE, "Restrict");
        return transition(item, ItemStatus.RESTRICTED, "RESTRICT", input.actorId(), null);
    }

    @Override
    public TransitionOutput discontinue(DiscontinueInput input) {
        Item item = find(input.id());
        if (item.getStatus() != ItemStatus.ACTIVE && item.getStatus() != ItemStatus.RESTRICTED) {
            throw invalidTransition(item.getStatus(), "Discontinue");
        }
        if (!stockStatusPort.isOnHandZero(item.getId()) && !input.override()) {
            throw new BusinessRuleViolationException("FR-ITM-013",
                    "Item " + item.getId() + " has on-hand stock; discontinue requires an override reason");
        }
        if (input.override() && !StringUtils.hasText(input.reason())) {
            throw new BusinessRuleViolationException("FR-ITM-013", "An override reason is mandatory");
        }
        return transition(item, ItemStatus.DISCONTINUED, "DISCONTINUE", input.actorId(), input.reason());
    }

    @Override
    public TransitionOutput reinstate(ReinstateInput input) {
        Item item = find(input.id());
        requireStatus(item, ItemStatus.DISCONTINUED, "Reinstate");
        if (!StringUtils.hasText(input.reason())) {
            throw new BusinessRuleViolationException("ITEM-STATE-MACHINE", "A reinstatement reason is mandatory");
        }
        return transition(item, ItemStatus.ACTIVE, "REINSTATE", input.actorId(), input.reason());
    }

    @Override
    public TransitionOutput obsolete(ObsoleteInput input) {
        Item item = find(input.id());
        requireStatus(item, ItemStatus.DISCONTINUED, "Obsolete");
        if (!stockStatusPort.isOnHandZero(item.getId())) {
            throw new BusinessRuleViolationException("ITEM-STATE-MACHINE",
                    "Item " + item.getId() + " still has on-hand stock across some site/entity");
        }
        return transition(item, ItemStatus.OBSOLETE, "OBSOLETE", input.actorId(), null);
    }

    private TransitionOutput transition(Item item, ItemStatus to, String action, String actorId, String reason) {
        ItemStatus from = item.getStatus();
        Item updated = item.toBuilder()
                .status(to)
                .version(item.getVersion() + 1)
                .audit(item.getAudit().touchedBy(actorId, Instant.now()))
                .build();
        Item saved = repository.save(updated);
        auditRecorder.record("Item", saved.getId(), action, actorId, from.name(), to.name(), reason);
        return new TransitionOutput(saved);
    }

    private void requireStatus(Item item, ItemStatus required, String action) {
        if (item.getStatus() != required) {
            throw invalidTransition(item.getStatus(), action);
        }
    }

    private BusinessRuleViolationException invalidTransition(ItemStatus from, String action) {
        return new BusinessRuleViolationException("ITEM-STATE-MACHINE",
                "Cannot apply " + action + " to an item in status " + from);
    }

    private Item find(String id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Item " + id + " not found"));
    }
}
