package com.railcab.ims.replenishment;

import java.math.BigDecimal;

import com.railcab.ims.enums.ImsEnums.ProposalType;
import com.railcab.ims.enums.ImsEnums.ReplenishmentPolicyType;

public interface ReplenishmentServiceUseCase {

    record SetPolicyInput(String itemId, String siteId, ReplenishmentPolicyType policyType, BigDecimal minLevel,
                           BigDecimal maxLevel, BigDecimal reorderPoint, BigDecimal reorderQuantity,
                           Integer orderPeriodDays, BigDecimal averageDailyDemand, BigDecimal demandStdDevDaily,
                           Integer leadTimeDays, Integer leadTimeStdDevDays, BigDecimal targetServiceLevel,
                           BigDecimal moq, BigDecimal orderMultiple, String actorId) {}
    record PolicyOutput(ReplenishmentPolicy policy) {}
    PolicyOutput setPolicy(SetPolicyInput input);

    record GetPolicyInput(String itemId, String siteId) {}
    PolicyOutput getPolicy(GetPolicyInput input);

    record GenerateProposalInput(String itemId, String siteId, String legalEntityId, ProposalType proposalType,
                                  String sourceSiteId, String actorId) {}
    record ProposalOutput(ReplenishmentProposal proposal) {}
    /** Empty when on-hand is already above the reorder threshold — no proposal is created. */
    java.util.Optional<ProposalOutput> generateProposal(GenerateProposalInput input);

    record AcceptProposalInput(String proposalId, String actorId) {}
    ProposalOutput acceptProposal(AcceptProposalInput input);

    record AmendProposalInput(String proposalId, BigDecimal newQuantity, String reason, String actorId) {}
    ProposalOutput amendProposal(AmendProposalInput input);

    record DeferProposalInput(String proposalId, String reason, String actorId) {}
    ProposalOutput deferProposal(DeferProposalInput input);

    record RejectProposalInput(String proposalId, String reason, String actorId) {}
    ProposalOutput rejectProposal(RejectProposalInput input);

    record ReleaseProposalInput(String proposalId, String destLocationId, String actorId) {}
    ProposalOutput releaseProposal(ReleaseProposalInput input);

    record GetProposalInput(String proposalId) {}
    ProposalOutput getProposal(GetProposalInput input);
}
