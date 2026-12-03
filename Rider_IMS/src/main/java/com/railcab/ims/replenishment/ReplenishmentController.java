package com.railcab.ims.replenishment;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.ProposalType;
import com.railcab.ims.enums.ImsEnums.ReplenishmentPolicyType;
import com.railcab.ims.security.ActorContext;

/** §5.8 Replenishment & reorder planning (RPL). */
@RestController
public class ReplenishmentController {

    private final ReplenishmentServiceUseCase service;
    private final ActorContext actorContext;

    public ReplenishmentController(ReplenishmentServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record SetPolicyRequest(String itemId, String siteId, ReplenishmentPolicyType policyType,
            BigDecimal minLevel, BigDecimal maxLevel, BigDecimal reorderPoint, BigDecimal reorderQuantity,
            Integer orderPeriodDays, BigDecimal averageDailyDemand, BigDecimal demandStdDevDaily,
            Integer leadTimeDays, Integer leadTimeStdDevDays, BigDecimal targetServiceLevel, BigDecimal moq,
            BigDecimal orderMultiple) {}
    public record GenerateProposalRequest(String itemId, String siteId, String legalEntityId,
            ProposalType proposalType, String sourceSiteId) {}
    public record AmendProposalRequest(BigDecimal newQuantity, String reason) {}
    public record ReasonRequest(String reason) {}
    public record ReleaseProposalRequest(String destLocationId) {}

    @PostMapping("/v1/replenishment/policies")
    public ReplenishmentPolicy setPolicy(@RequestBody SetPolicyRequest r) {
        return service.setPolicy(new ReplenishmentServiceUseCase.SetPolicyInput(r.itemId(), r.siteId(), r.policyType(),
                r.minLevel(), r.maxLevel(), r.reorderPoint(), r.reorderQuantity(), r.orderPeriodDays(),
                r.averageDailyDemand(), r.demandStdDevDaily(), r.leadTimeDays(), r.leadTimeStdDevDays(),
                r.targetServiceLevel(), r.moq(), r.orderMultiple(), actorContext.currentActorId())).policy();
    }

    @GetMapping("/v1/replenishment/policies")
    public ReplenishmentPolicy getPolicy(@RequestParam String itemId, @RequestParam String siteId) {
        return service.getPolicy(new ReplenishmentServiceUseCase.GetPolicyInput(itemId, siteId)).policy();
    }

    @PostMapping("/v1/replenishment/proposals")
    public ReplenishmentProposal generate(@RequestBody GenerateProposalRequest r) {
        return service.generateProposal(new ReplenishmentServiceUseCase.GenerateProposalInput(r.itemId(), r.siteId(),
                        r.legalEntityId(), r.proposalType(), r.sourceSiteId(), actorContext.currentActorId()))
                .map(ReplenishmentServiceUseCase.ProposalOutput::proposal)
                .orElseThrow(() -> new NotFoundException("On-hand is already above the reorder threshold; no proposal generated"));
    }

    @GetMapping("/v1/replenishment/proposals/{id}")
    public ReplenishmentProposal get(@PathVariable String id) {
        return service.getProposal(new ReplenishmentServiceUseCase.GetProposalInput(id)).proposal();
    }

    @PostMapping("/v1/replenishment/proposals/{id}/accept")
    public ReplenishmentProposal accept(@PathVariable String id) {
        return service.acceptProposal(new ReplenishmentServiceUseCase.AcceptProposalInput(id, actorContext.currentActorId())).proposal();
    }

    @PostMapping("/v1/replenishment/proposals/{id}/amend")
    public ReplenishmentProposal amend(@PathVariable String id, @RequestBody AmendProposalRequest r) {
        return service.amendProposal(new ReplenishmentServiceUseCase.AmendProposalInput(id, r.newQuantity(), r.reason(),
                actorContext.currentActorId())).proposal();
    }

    @PostMapping("/v1/replenishment/proposals/{id}/defer")
    public ReplenishmentProposal defer(@PathVariable String id, @RequestBody ReasonRequest r) {
        return service.deferProposal(new ReplenishmentServiceUseCase.DeferProposalInput(id, r.reason(),
                actorContext.currentActorId())).proposal();
    }

    @PostMapping("/v1/replenishment/proposals/{id}/reject")
    public ReplenishmentProposal reject(@PathVariable String id, @RequestBody ReasonRequest r) {
        return service.rejectProposal(new ReplenishmentServiceUseCase.RejectProposalInput(id, r.reason(),
                actorContext.currentActorId())).proposal();
    }

    @PostMapping("/v1/replenishment/proposals/{id}/release")
    public ReplenishmentProposal release(@PathVariable String id, @RequestBody ReleaseProposalRequest r) {
        return service.releaseProposal(new ReplenishmentServiceUseCase.ReleaseProposalInput(id, r.destLocationId(),
                actorContext.currentActorId())).proposal();
    }
}
