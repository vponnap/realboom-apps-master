package com.railcab.ims.returns;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.enums.ImsEnums.ReturnDisposition;
import com.railcab.ims.enums.ImsEnums.ReturnGrade;
import com.railcab.ims.security.ActorContext;

/** §5.9 Returns & RMA (RTN). */
@RestController
public class ReturnController {

    private final ReturnServiceUseCase service;
    private final ActorContext actorContext;

    public ReturnController(ReturnServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record RequestReturnRequest(String originalMovementSetId, String legalEntityId, String siteId,
            String itemId, BigDecimal quantity, String lot, String serial, String customerRef, String reasonCode) {}
    public record ReceiveUnauthorisedReturnRequest(String legalEntityId, String siteId, String itemId,
            BigDecimal quantity, String lot, String serial, String holdingLocationId) {}
    public record AuthoriseReturnRequest(boolean eligibilityOverride) {}
    public record ReceiveReturnRequest(BigDecimal receivedQuantity, String holdingLocationId) {}
    public record GradeReturnRequest(ReturnGrade grade) {}
    public record DispositionReturnRequest(ReturnDisposition disposition, String destLocationId,
            String dispositionReason, boolean shelfLifeOverride) {}
    public record ReasonRequest(String reason) {}

    @PostMapping("/v1/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnOrder request(@RequestBody RequestReturnRequest r) {
        return service.requestReturn(new ReturnServiceUseCase.RequestReturnInput(r.originalMovementSetId(),
                r.legalEntityId(), r.siteId(), r.itemId(), r.quantity(), r.lot(), r.serial(), r.customerRef(),
                r.reasonCode(), actorContext.currentActorId())).returnOrder();
    }

    @PostMapping("/v1/returns/unauthorised")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnOrder receiveUnauthorised(@RequestBody ReceiveUnauthorisedReturnRequest r) {
        return service.receiveUnauthorisedReturn(new ReturnServiceUseCase.ReceiveUnauthorisedReturnInput(
                r.legalEntityId(), r.siteId(), r.itemId(), r.quantity(), r.lot(), r.serial(), r.holdingLocationId(),
                actorContext.currentActorId())).returnOrder();
    }

    @GetMapping("/v1/returns/{id}")
    public ReturnOrder get(@PathVariable String id) {
        return service.getReturn(new ReturnServiceUseCase.GetReturnInput(id)).returnOrder();
    }

    @PostMapping("/v1/returns/{id}/authorise")
    public ReturnOrder authorise(@PathVariable String id, @RequestBody AuthoriseReturnRequest r) {
        return service.authoriseReturn(new ReturnServiceUseCase.AuthoriseReturnInput(id, r.eligibilityOverride(),
                actorContext.currentActorId())).returnOrder();
    }

    @PostMapping("/v1/returns/{id}/receive")
    public ReturnOrder receive(@PathVariable String id, @RequestBody ReceiveReturnRequest r) {
        return service.receiveReturn(new ReturnServiceUseCase.ReceiveReturnInput(id, r.receivedQuantity(),
                r.holdingLocationId(), actorContext.currentActorId())).returnOrder();
    }

    @PostMapping("/v1/returns/{id}/grade")
    public ReturnOrder grade(@PathVariable String id, @RequestBody GradeReturnRequest r) {
        return service.gradeReturn(new ReturnServiceUseCase.GradeReturnInput(id, r.grade(),
                actorContext.currentActorId())).returnOrder();
    }

    @PostMapping("/v1/returns/{id}/disposition")
    public ReturnOrder disposition(@PathVariable String id, @RequestBody DispositionReturnRequest r) {
        return service.dispositionReturn(new ReturnServiceUseCase.DispositionReturnInput(id, r.disposition(),
                r.destLocationId(), r.dispositionReason(), r.shelfLifeOverride(), actorContext.currentActorId())).returnOrder();
    }

    @PostMapping("/v1/returns/{id}/close")
    public ReturnOrder close(@PathVariable String id) {
        return service.closeReturn(new ReturnServiceUseCase.CloseReturnInput(id, actorContext.currentActorId())).returnOrder();
    }

    @PostMapping("/v1/returns/{id}/reject")
    public ReturnOrder reject(@PathVariable String id, @RequestBody ReasonRequest r) {
        return service.rejectReturn(new ReturnServiceUseCase.RejectReturnInput(id, r.reason(),
                actorContext.currentActorId())).returnOrder();
    }
}
