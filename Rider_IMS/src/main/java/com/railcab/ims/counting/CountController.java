package com.railcab.ims.counting;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.enums.ImsEnums.CountState;
import com.railcab.ims.security.ActorContext;

/** §5.7 Cycle counting & physical inventory (CNT). */
@RestController
public class CountController {

    private final CountServiceUseCase service;
    private final ActorContext actorContext;

    public CountController(CountServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record PlanCountRequest(String legalEntityId, String siteId, String locationId, String itemId) {}
    public record AssignCountRequest(String assignedTo) {}
    public record SubmitCountRequest(BigDecimal countedQuantity) {}
    public record ApproveVarianceRequest(String rootCauseCode) {}
    public record ReasonRequest(String reason) {}

    /** FR-CNT-003 blind: the counter-facing confirmation never carries expected quantity or variance. */
    public record BlindCountConfirmation(String countId, CountState state) {}

    @PostMapping("/v1/counts")
    @ResponseStatus(HttpStatus.CREATED)
    public CountDocument plan(@RequestBody PlanCountRequest r) {
        return service.planCount(new CountServiceUseCase.PlanCountInput(r.legalEntityId(), r.siteId(), r.locationId(),
                r.itemId(), actorContext.currentActorId())).count();
    }

    @PostMapping("/v1/counts/{id}/assign")
    public CountDocument assign(@PathVariable String id, @RequestBody AssignCountRequest r) {
        return service.assignCount(new CountServiceUseCase.AssignCountInput(id, r.assignedTo(),
                actorContext.currentActorId())).count();
    }

    @PostMapping("/v1/counts/{id}/start")
    public CountDocument start(@PathVariable String id) {
        return service.startCounting(new CountServiceUseCase.StartCountingInput(id, actorContext.currentActorId())).count();
    }

    @PostMapping("/v1/counts/{id}/submit")
    public BlindCountConfirmation submit(@PathVariable String id, @RequestBody SubmitCountRequest r) {
        CountDocument count = service.submitCount(new CountServiceUseCase.SubmitCountInput(id, r.countedQuantity(),
                actorContext.currentActorId())).count();
        return new BlindCountConfirmation(count.getId(), count.getState());
    }

    @PostMapping("/v1/counts/{id}/recount")
    public BlindCountConfirmation recount(@PathVariable String id, @RequestBody SubmitCountRequest r) {
        CountDocument count = service.submitRecount(new CountServiceUseCase.SubmitRecountInput(id, r.countedQuantity(),
                actorContext.currentActorId())).count();
        return new BlindCountConfirmation(count.getId(), count.getState());
    }

    @PostMapping("/v1/counts/{id}/approve")
    public CountDocument approve(@PathVariable String id, @RequestBody ApproveVarianceRequest r) {
        return service.approveVariance(new CountServiceUseCase.ApproveVarianceInput(id, r.rootCauseCode(),
                actorContext.currentActorId())).count();
    }

    @PostMapping("/v1/counts/{id}/reject")
    public CountDocument reject(@PathVariable String id, @RequestBody ReasonRequest r) {
        return service.rejectVariance(new CountServiceUseCase.RejectVarianceInput(id, r.reason(),
                actorContext.currentActorId())).count();
    }

    @GetMapping("/v1/counts/{id}")
    public CountDocument get(@PathVariable String id) {
        return service.getCount(new CountServiceUseCase.GetCountInput(id)).count();
    }
}
