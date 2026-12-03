package com.railcab.ims.receiving;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.enums.ImsEnums.ReceiptSourceType;
import com.railcab.ims.security.ActorContext;

/** §5.3 Goods receipt & putaway (RCV). */
@RestController
public class ReceiptController {

    private final ReceiptServiceUseCase service;
    private final ActorContext actorContext;

    public ReceiptController(ReceiptServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record OpenReceiptRequest(ReceiptSourceType sourceType, String sourceRef, String legalEntityId,
            String siteId, String supplierRef, String blindReason, String blindApprover) {}

    public record AddLineRequest(String itemId, BigDecimal expectedQuantity, BigDecimal receivedQuantity, String lot,
            String serial, LocalDate expiryDate, BigDecimal unitCost, boolean requiresInspection, boolean damaged,
            String notes, boolean overToleranceApproved, String overToleranceApprover, boolean shelfLifeOverride) {}

    public record PostReceiptRequest(LocalDate effectiveDate) {}
    public record ReasonRequest(String reason) {}

    @PostMapping("/v1/receipts")
    @ResponseStatus(HttpStatus.CREATED)
    public ReceiptDocument open(@RequestBody OpenReceiptRequest r) {
        return service.openReceipt(new ReceiptServiceUseCase.OpenReceiptInput(r.sourceType(), r.sourceRef(),
                r.legalEntityId(), r.siteId(), r.supplierRef(), r.blindReason(), r.blindApprover(),
                actorContext.currentActorId())).receipt();
    }

    @GetMapping("/v1/receipts/{id}")
    public ReceiptDocument get(@PathVariable String id) {
        return service.getReceipt(new ReceiptServiceUseCase.GetReceiptInput(id)).receipt();
    }

    @PostMapping("/v1/receipts/{id}/lines")
    public ReceiptDocument addLine(@PathVariable String id, @RequestBody AddLineRequest r) {
        return service.addLine(new ReceiptServiceUseCase.AddLineInput(id, r.itemId(), r.expectedQuantity(),
                r.receivedQuantity(), r.lot(), r.serial(), r.expiryDate(), r.unitCost(), r.requiresInspection(),
                r.damaged(), r.notes(), r.overToleranceApproved(), r.overToleranceApprover(), r.shelfLifeOverride(),
                actorContext.currentActorId())).receipt();
    }

    @PostMapping("/v1/receipts/{id}/post")
    public ReceiptDocument post(@PathVariable String id, @RequestBody PostReceiptRequest r) {
        return service.postReceipt(new ReceiptServiceUseCase.PostReceiptInput(id, r.effectiveDate(),
                actorContext.currentActorId())).receipt();
    }

    @PostMapping("/v1/receipts/{id}/lines/{lineIndex}/release-quarantine")
    public ReceiptDocument releaseQuarantine(@PathVariable String id, @PathVariable int lineIndex) {
        return service.releaseFromQuarantine(new ReceiptServiceUseCase.ReleaseFromQuarantineInput(id, lineIndex,
                actorContext.currentActorId())).receipt();
    }

    @PostMapping("/v1/receipts/{id}/close")
    public ReceiptServiceUseCase.CloseReceiptOutput close(@PathVariable String id) {
        return service.closeReceipt(new ReceiptServiceUseCase.CloseReceiptInput(id, actorContext.currentActorId()));
    }

    @PostMapping("/v1/receipts/{id}/reverse")
    public ReceiptDocument reverse(@PathVariable String id, @RequestBody ReasonRequest r) {
        return service.reverseReceipt(new ReceiptServiceUseCase.ReverseReceiptInput(id, r.reason(),
                actorContext.currentActorId())).receipt();
    }
}
