package com.railcab.ims.replenishment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.ProposalStatus;
import com.railcab.ims.enums.ImsEnums.ProposalType;
import com.railcab.ims.ledger.LedgerServiceUseCase;
import com.railcab.ims.ledger.StockBucketBalance;
import com.railcab.ims.transfer.TransferServiceUseCase;

/**
 * §5.8 Replenishment & reorder planning (RPL) — see {@link ReplenishmentPolicy}'s class comment
 * for the EOQ/forecast scope trims. Safety stock uses the standard formula
 * {@code SS = Z * sqrt(leadTimeDays * demandStdDev^2 + avgDemand^2 * leadTimeStdDevDays^2)}, with
 * Z drawn from a small lookup table of common service levels rather than an inverse-normal-CDF
 * computation (no statistics library dependency for one lookup).
 */
@Service
public class ReplenishmentService implements ReplenishmentServiceUseCase {

    private static final Map<BigDecimal, Double> Z_SCORES = new TreeMap<>(Map.of(
            new BigDecimal("0.90"), 1.28,
            new BigDecimal("0.95"), 1.65,
            new BigDecimal("0.975"), 1.96,
            new BigDecimal("0.99"), 2.33,
            new BigDecimal("0.999"), 3.09));

    private final ReplenishmentPolicyRepository policyRepository;
    private final ReplenishmentProposalRepository proposalRepository;
    private final LedgerServiceUseCase ledgerService;
    private final TransferServiceUseCase transferService;
    private final AuditRecorder auditRecorder;

    public ReplenishmentService(ReplenishmentPolicyRepository policyRepository,
            ReplenishmentProposalRepository proposalRepository, LedgerServiceUseCase ledgerService,
            TransferServiceUseCase transferService, AuditRecorder auditRecorder) {
        this.policyRepository = policyRepository;
        this.proposalRepository = proposalRepository;
        this.ledgerService = ledgerService;
        this.transferService = transferService;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public PolicyOutput setPolicy(SetPolicyInput input) {
        String id = ReplenishmentPolicy.idOf(input.itemId(), input.siteId());
        ReplenishmentPolicy existing = policyRepository.findById(id)
                .orElse(ReplenishmentPolicy.builder().id(id).itemId(input.itemId()).siteId(input.siteId())
                        .audit(AuditInfo.createdBy(input.actorId(), Instant.now())).build());
        ReplenishmentPolicy updated = existing.toBuilder()
                .policyType(input.policyType())
                .minLevel(input.minLevel()).maxLevel(input.maxLevel())
                .reorderPoint(input.reorderPoint()).reorderQuantity(input.reorderQuantity())
                .orderPeriodDays(input.orderPeriodDays())
                .averageDailyDemand(input.averageDailyDemand()).demandStdDevDaily(input.demandStdDevDaily())
                .leadTimeDays(input.leadTimeDays()).leadTimeStdDevDays(input.leadTimeStdDevDays())
                .targetServiceLevel(input.targetServiceLevel())
                .moq(input.moq()).orderMultiple(input.orderMultiple())
                .version(existing.getVersion() + 1)
                .audit(existing.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReplenishmentPolicy saved = policyRepository.save(updated);
        auditRecorder.record("ReplenishmentPolicy", saved.getId(), "SET", input.actorId(), null,
                saved.getPolicyType().name(), null);
        return new PolicyOutput(saved);
    }

    @Override
    public PolicyOutput getPolicy(GetPolicyInput input) {
        return new PolicyOutput(findPolicy(input.itemId(), input.siteId()));
    }

    @Override
    public Optional<ProposalOutput> generateProposal(GenerateProposalInput input) {
        ReplenishmentPolicy policy = findPolicy(input.itemId(), input.siteId());

        var balances = ledgerService.enquire(new LedgerServiceUseCase.StockEnquiryInput(input.legalEntityId(),
                input.siteId(), null, input.itemId(), null, null, 0, 1000)).balances().content();
        BigDecimal onHand = balances.stream().map(StockBucketBalance::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal reserved = balances.stream()
                .filter(b -> b.getStatus() == BucketStatus.ALLOCATED)
                .map(StockBucketBalance::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal available = onHand.subtract(reserved);

        BigDecimal safetyStock = calculateSafetyStock(policy);
        BigDecimal threshold = reorderThreshold(policy, safetyStock);
        BigDecimal netRequirement = calculateNetRequirement(policy, available, threshold, safetyStock);

        if (netRequirement.signum() <= 0) {
            return Optional.empty();
        }

        BigDecimal proposedQuantity = applyMoqAndMultiple(netRequirement, policy.getMoq(), policy.getOrderMultiple());

        ReplenishmentProposal proposal = ReplenishmentProposal.builder()
                .id(UUID.randomUUID().toString())
                .itemId(input.itemId()).siteId(input.siteId()).policyId(policy.getId())
                .proposalType(input.proposalType() == null ? ProposalType.PURCHASE : input.proposalType())
                .sourceSiteId(input.sourceSiteId())
                .onHand(onHand).reserved(reserved).available(available)
                .safetyStock(safetyStock).reorderThreshold(threshold).netRequirement(netRequirement)
                .proposedQuantity(proposedQuantity)
                .status(ProposalStatus.PROPOSED)
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        ReplenishmentProposal saved = proposalRepository.save(proposal);
        auditRecorder.record("ReplenishmentProposal", saved.getId(), "GENERATE", input.actorId(), null,
                "qty=" + proposedQuantity, null);
        return Optional.of(new ProposalOutput(saved));
    }

    /** FR-RPL-002. */
    private BigDecimal calculateSafetyStock(ReplenishmentPolicy policy) {
        if (policy.getAverageDailyDemand() == null || policy.getLeadTimeDays() == null) {
            return BigDecimal.ZERO;
        }
        double z = zScoreFor(policy.getTargetServiceLevel());
        double demandStdDev = policy.getDemandStdDevDaily() == null ? 0 : policy.getDemandStdDevDaily().doubleValue();
        double leadTimeDays = policy.getLeadTimeDays();
        double avgDemand = policy.getAverageDailyDemand().doubleValue();
        double leadTimeStdDev = policy.getLeadTimeStdDevDays() == null ? 0 : policy.getLeadTimeStdDevDays();

        double variance = leadTimeDays * demandStdDev * demandStdDev + avgDemand * avgDemand * leadTimeStdDev * leadTimeStdDev;
        double safetyStock = z * Math.sqrt(variance);
        return BigDecimal.valueOf(safetyStock).setScale(6, RoundingMode.HALF_UP);
    }

    private double zScoreFor(BigDecimal targetServiceLevel) {
        if (targetServiceLevel == null) {
            return Z_SCORES.get(new BigDecimal("0.95"));
        }
        return Z_SCORES.entrySet().stream()
                .min((a, b) -> a.getKey().subtract(targetServiceLevel).abs()
                        .compareTo(b.getKey().subtract(targetServiceLevel).abs()))
                .map(Map.Entry::getValue)
                .orElse(1.65);
    }

    private BigDecimal reorderThreshold(ReplenishmentPolicy policy, BigDecimal safetyStock) {
        return switch (policy.getPolicyType()) {
            case MIN_MAX -> policy.getMinLevel() == null ? BigDecimal.ZERO : policy.getMinLevel();
            case REORDER_POINT, EOQ -> policy.getReorderPoint() != null ? policy.getReorderPoint()
                    : (policy.getAverageDailyDemand() == null || policy.getLeadTimeDays() == null ? BigDecimal.ZERO
                        : policy.getAverageDailyDemand().multiply(BigDecimal.valueOf(policy.getLeadTimeDays())).add(safetyStock));
            case PERIOD_ORDER_QUANTITY -> BigDecimal.ZERO;
        };
    }

    private BigDecimal calculateNetRequirement(ReplenishmentPolicy policy, BigDecimal available, BigDecimal threshold,
            BigDecimal safetyStock) {
        return switch (policy.getPolicyType()) {
            case MIN_MAX -> available.compareTo(threshold) < 0 && policy.getMaxLevel() != null
                    ? policy.getMaxLevel().subtract(available) : BigDecimal.ZERO;
            case REORDER_POINT, EOQ -> available.compareTo(threshold) < 0 && policy.getReorderQuantity() != null
                    ? policy.getReorderQuantity() : BigDecimal.ZERO;
            case PERIOD_ORDER_QUANTITY -> {
                if (policy.getOrderPeriodDays() == null || policy.getAverageDailyDemand() == null) {
                    yield BigDecimal.ZERO;
                }
                BigDecimal targetLevel = policy.getAverageDailyDemand()
                        .multiply(BigDecimal.valueOf(policy.getOrderPeriodDays())).add(safetyStock);
                yield available.compareTo(targetLevel) < 0 ? targetLevel.subtract(available) : BigDecimal.ZERO;
            }
        };
    }

    /** FR-RPL-004: never below MOQ, always a multiple of the order multiple. */
    private BigDecimal applyMoqAndMultiple(BigDecimal netRequirement, BigDecimal moq, BigDecimal orderMultiple) {
        BigDecimal quantity = moq != null && netRequirement.compareTo(moq) < 0 ? moq : netRequirement;
        if (orderMultiple != null && orderMultiple.signum() > 0) {
            BigDecimal multiples = quantity.divide(orderMultiple, 0, RoundingMode.UP);
            quantity = multiples.multiply(orderMultiple);
        }
        return quantity;
    }

    @Override
    public ProposalOutput acceptProposal(AcceptProposalInput input) {
        ReplenishmentProposal proposal = findProposal(input.proposalId());
        requireStatus(proposal, ProposalStatus.PROPOSED, "Accept");
        return new ProposalOutput(transition(proposal, ProposalStatus.ACCEPTED, input.actorId(), null));
    }

    @Override
    public ProposalOutput amendProposal(AmendProposalInput input) {
        ReplenishmentProposal proposal = findProposal(input.proposalId());
        requireStatus(proposal, ProposalStatus.PROPOSED, "Amend");
        if (!StringUtils.hasText(input.reason())) {
            throw new BusinessRuleViolationException("FR-RPL-007", "An amendment reason is required");
        }
        ReplenishmentProposal amended = proposal.toBuilder()
                .proposedQuantity(input.newQuantity())
                .plannerNotes(input.reason())
                .status(ProposalStatus.AMENDED)
                .version(proposal.getVersion() + 1)
                .audit(proposal.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        return new ProposalOutput(proposalRepository.save(amended));
    }

    @Override
    public ProposalOutput deferProposal(DeferProposalInput input) {
        ReplenishmentProposal proposal = findProposal(input.proposalId());
        requireStatus(proposal, ProposalStatus.PROPOSED, "Defer");
        return new ProposalOutput(transition(proposal, ProposalStatus.DEFERRED, input.actorId(), input.reason()));
    }

    @Override
    public ProposalOutput rejectProposal(RejectProposalInput input) {
        ReplenishmentProposal proposal = findProposal(input.proposalId());
        requireStatus(proposal, ProposalStatus.PROPOSED, "Reject");
        if (!StringUtils.hasText(input.reason())) {
            throw new BusinessRuleViolationException("FR-RPL-007", "A rejection reason is required");
        }
        return new ProposalOutput(transition(proposal, ProposalStatus.REJECTED, input.actorId(), input.reason()));
    }

    @Override
    public ProposalOutput releaseProposal(ReleaseProposalInput input) {
        ReplenishmentProposal proposal = findProposal(input.proposalId());
        if (proposal.getStatus() != ProposalStatus.ACCEPTED && proposal.getStatus() != ProposalStatus.AMENDED) {
            throw new BusinessRuleViolationException("RPL-STATE", "Only an ACCEPTED or AMENDED proposal can be released");
        }
        String releasedTransferId = null;
        if (proposal.getProposalType() == ProposalType.TRANSFER) {
            if (proposal.getSourceSiteId() == null) {
                throw new BusinessRuleViolationException("FR-RPL-004", "A transfer proposal requires a source site");
            }
            var transfer = transferService.createTransfer(new TransferServiceUseCase.CreateTransferInput(
                    proposal.getSourceSiteId(), null, proposal.getSiteId(), proposal.getItemId(),
                    proposal.getProposedQuantity(), null, null, input.actorId())).transfer();
            releasedTransferId = transfer.getId();
        }
        // FR-RPL-007: "accepted proposals become PO requests in the ERP" — no ERP/procurement
        // integration exists (INT module, not built), so a PURCHASE-type release has no further
        // downstream action; it just reaches a terminal RELEASED state.
        ReplenishmentProposal updated = proposal.toBuilder()
                .status(ProposalStatus.RELEASED)
                .releasedTransferId(releasedTransferId)
                .version(proposal.getVersion() + 1)
                .audit(proposal.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        ReplenishmentProposal saved = proposalRepository.save(updated);
        auditRecorder.record("ReplenishmentProposal", saved.getId(), "RELEASE", input.actorId(),
                proposal.getStatus().name(), "RELEASED", releasedTransferId);
        return new ProposalOutput(saved);
    }

    @Override
    public ProposalOutput getProposal(GetProposalInput input) {
        return new ProposalOutput(findProposal(input.proposalId()));
    }

    private ReplenishmentProposal transition(ReplenishmentProposal proposal, ProposalStatus to, String actorId, String reason) {
        ReplenishmentProposal updated = proposal.toBuilder()
                .status(to)
                .plannerNotes(reason)
                .version(proposal.getVersion() + 1)
                .audit(proposal.getAudit().touchedBy(actorId, Instant.now()))
                .build();
        ReplenishmentProposal saved = proposalRepository.save(updated);
        auditRecorder.record("ReplenishmentProposal", saved.getId(), to.name(), actorId, proposal.getStatus().name(),
                to.name(), reason);
        return saved;
    }

    private void requireStatus(ReplenishmentProposal proposal, ProposalStatus required, String action) {
        if (proposal.getStatus() != required) {
            throw new BusinessRuleViolationException("RPL-STATE-MACHINE",
                    "Cannot apply " + action + " to a proposal in status " + proposal.getStatus());
        }
    }

    private ReplenishmentPolicy findPolicy(String itemId, String siteId) {
        return policyRepository.findById(ReplenishmentPolicy.idOf(itemId, siteId))
                .orElseThrow(() -> new NotFoundException("No replenishment policy for item " + itemId + " at site " + siteId));
    }

    private ReplenishmentProposal findProposal(String id) {
        return proposalRepository.findById(id).orElseThrow(() -> new NotFoundException("Proposal " + id + " not found"));
    }
}
