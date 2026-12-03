package com.matrimonial.api.service.franchise;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.ConsentMode;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.Side;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.dto.franchise.FranchiseProposalConfirmRequest;
import com.matrimonial.api.dto.franchise.FranchiseProposalCreateRequest;
import com.matrimonial.api.dto.franchise.FranchiseProposalDetailResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalResponse;
import com.matrimonial.api.dto.franchise.FranchiseProposalStepRequest;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.DuplicateProposalException;
import com.matrimonial.api.exception.InvalidProposalException;
import com.matrimonial.api.exception.ProposalConsentRequiredException;
import com.matrimonial.api.exception.ProposalNotFoundException;
import com.matrimonial.api.repository.FranchiseBiodataRepository;
import com.matrimonial.api.repository.FranchiseProposalEventRepository;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.engagement.CustomerAgentDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Broker-led proposals: the agent pairs two customers of one franchise, shows each the other's biodata in turn, and records
 * every answer, meeting and family decision. Each step is checked against {@link ProposalStage} and logged; the proposal never
 * goes backwards. Both customers must have given consent to be shown, and a customer of another organization or franchise looks
 * like one that does not exist.
 */
@Service
@RequiredArgsConstructor
public class FranchiseProposalService {

    /** The stages where the agent records an answer given by the customer or family, so who answered must be said. */
    private static final Set<ProposalStage> ANSWER_STAGES = EnumSet.of(ProposalStage.A_LIKED, ProposalStage.A_DECLINED,
            ProposalStage.B_LIKED, ProposalStage.B_DECLINED, ProposalStage.FAMILIES_AGREED, ProposalStage.FAMILIES_DECLINED);

    private final FranchiseProposalRepository proposals;
    private final FranchiseProposalEventRepository events;
    private final FranchiseBiodataRepository biodata;
    private final ProfileRepository profiles;
    private final FranchiseCustomerAccess access;
    private final FranchiseMatrimonyMapper mapper;
    private final FranchiseCommissionService commission;
    private final com.matrimonial.api.service.engagement.ProposalStageNotifier stageNotifier;
    private final com.matrimonial.api.config.FranchiseMatrimonyProperties settings;
    private final Clock clock;
    private final FranchiseModelGuard modelGuard;
    private final CustomerAgentDirectory agentDirectory;

    /** Starts a proposal between two customers of the same franchise, both of whom have consented to be shown. */
    public FranchiseProposalDetailResponse create(String actorUserId, String tenantId, FranchiseProposalCreateRequest request) {
        String aId = request.profileAId();
        String bId = request.profileBId();
        if (aId.equals(bId)) {
            throw new InvalidProposalException("A proposal needs two different customers");
        }
        modelGuard.requireFranchiseModel(tenantId);
        // The two customers may be in different franchises (or served by the organization): each side's own agent mediates. The
        // caller must be able to reach at least one of them; both must be in the organization.
        FranchiseCustomerAccess.Customer a = access.lookupInTenant(tenantId, aId);
        FranchiseCustomerAccess.Customer b = access.lookupInTenant(tenantId, bId);
        String franchiseId = blankToNull(a.user().getFranchiseId());
        String franchiseBId = otherFranchise(franchiseId, blankToNull(b.user().getFranchiseId()));
        if (!access.allowsAnyFranchise(franchiseId, blankToNull(b.user().getFranchiseId()))) {
            throw new CustomerNotFoundException();
        }
        requireConsent(aId);
        requireConsent(bId);
        boolean open = proposals.findBetween(tenantId, aId, bId).stream().anyMatch(p -> !p.getStage().isTerminal());
        if (open) {
            throw new DuplicateProposalException();
        }
        Instant now = clock.instant();
        FranchiseProposal saved = proposals.save(FranchiseProposal.builder()
                .tenantId(tenantId)
                .franchiseId(franchiseId)
                .franchiseBId(franchiseBId)
                .profileAId(aId)
                .profileBId(bId)
                .stage(ProposalStage.SHARED)
                .createdBy(actorUserId)
                .createdAt(now)
                .updatedAt(now)
                .build());
        events.save(FranchiseProposalEvent.builder()
                .proposalId(saved.getId())
                .tenantId(tenantId)
                .toStage(ProposalStage.SHARED)
                .actorUserId(actorUserId)
                .at(now)
                .build());
        return detail(saved);
    }

    /** Moves the proposal to the stage the agent records, with the answer, reason and meeting details it needs. */
    public FranchiseProposalDetailResponse recordStep(String actorUserId, String tenantId, String proposalId, FranchiseProposalStepRequest request) {
        FranchiseProposal proposal = load(tenantId, proposalId);
        ProposalStage from = proposal.getStage();
        ProposalStage target = request.stage();
        if (!from.canMoveTo(target)) {
            throw new InvalidProposalException("A proposal at " + from + " cannot move to " + target);
        }
        Instant now = clock.instant();
        validateStep(target, request, now);
        if (from == ProposalStage.REQUESTED) {
            // A customer's request becomes a real proposal only once both customers have agreed to be shown (their agents asked them).
            requireConsent(proposal.getProfileAId());
            requireConsent(proposal.getProfileBId());
        }
        proposal.setStage(target);
        proposal.setUpdatedAt(now);
        if (target == ProposalStage.MEETING_SET) {
            proposal.setMeetingAt(request.meetingAt());
            proposal.setMeetingVenue(request.meetingVenue().trim());
            // A new or changed meeting is reminded again.
            proposal.setMeetingReminderSentAt(null);
        }
        if (target == ProposalStage.MARRIAGE_FIXED) {
            proposal.setWeddingDate(request.weddingDate());
        }
        if (target.isDecline()) {
            proposal.setDeclineReason(request.reason().trim());
        }
        FranchiseProposal saved = proposals.save(proposal);
        events.save(FranchiseProposalEvent.builder()
                .proposalId(saved.getId())
                .tenantId(tenantId)
                .fromStage(from)
                .toStage(target)
                .actorUserId(actorUserId)
                .answeredBy(request.answeredBy())
                .channel(request.channel())
                .reason(blankToNull(request.reason()))
                .note(blankToNull(request.note()))
                .at(now)
                .build());
        stageNotifier.stageChanged(saved, target, actorUserId);
        return detail(saved);
    }

    /**
     * One family confirms that the marriage is fixed. When both have, the proposal is CONFIRMED and the success fee is booked to
     * the franchise ledger; if the ledger cannot be reached the confirmation stands and the booking is retried in the background.
     */
    public FranchiseProposalDetailResponse confirm(String actorUserId, String tenantId, String proposalId, FranchiseProposalConfirmRequest request) {
        FranchiseProposal proposal = load(tenantId, proposalId);
        if (proposal.getStage() != ProposalStage.MARRIAGE_FIXED) {
            throw new InvalidProposalException("Only a proposal whose marriage is fixed can be confirmed");
        }
        Side side = request.side();
        if (proposal.confirmed(side)) {
            throw new InvalidProposalException("Side " + side + " has already confirmed");
        }
        String evidence = blankToNull(request.evidenceDocumentId());
        if (request.mode() == ConsentMode.SIGNED_FORM && evidence == null) {
            throw new InvalidProposalException("A signed form needs the scanned form attached");
        }
        Instant now = clock.instant();
        if (side == Side.A) {
            proposal.setConfirmedAAt(now);
            proposal.setConfirmedAMode(request.mode());
            proposal.setConfirmedAEvidence(evidence);
        } else {
            proposal.setConfirmedBAt(now);
            proposal.setConfirmedBMode(request.mode());
            proposal.setConfirmedBEvidence(evidence);
        }
        boolean both = proposal.confirmed(Side.A) && proposal.confirmed(Side.B);
        if (both) {
            proposal.setStage(ProposalStage.CONFIRMED);
            proposal.setCommissionStatus(CommissionStatus.PENDING);
            commission.book(proposal);
        }
        proposal.setUpdatedAt(now);
        FranchiseProposal saved = proposals.save(proposal);
        events.save(FranchiseProposalEvent.builder()
                .proposalId(saved.getId())
                .tenantId(tenantId)
                .fromStage(ProposalStage.MARRIAGE_FIXED)
                .toStage(both ? ProposalStage.CONFIRMED : ProposalStage.MARRIAGE_FIXED)
                .actorUserId(actorUserId)
                .answeredBy(request.answeredBy())
                .channel(request.channel())
                .note("Side " + side + " confirmed")
                .at(now)
                .build());
        return detail(saved);
    }

    public FranchiseProposalDetailResponse get(String tenantId, String proposalId) {
        return detail(load(tenantId, proposalId));
    }

    /** One page of the caller's proposals, newest first, optionally of one customer or one stage. */
    public Page<FranchiseProposalResponse> list(String tenantId, String profileId, ProposalStage stage, Pageable pageable) {
        Pageable capped = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), FranchiseMatrimonyConstants.MAX_PAGE_SIZE));
        Page<FranchiseProposal> found = proposals.search(tenantId, access.callerFranchises(), profileId, stage, capped);
        // An agent (who owns no franchise) sees only proposals of the customers they manage; the page's total then counts what is on this page.
        List<FranchiseProposal> visible = found.getContent().stream()
                .filter(p -> access.managedByCaller(p.getProfileAId(), p.getProfileBId())).toList();
        if (visible.size() == found.getContent().size()) {
            return found.map(this::summary);
        }
        return new org.springframework.data.domain.PageImpl<>(visible, capped, visible.size()).map(this::summary);
    }

    private FranchiseProposal load(String tenantId, String proposalId) {
        FranchiseProposal proposal = proposals.findByIdAndTenantId(proposalId, tenantId).orElseThrow(ProposalNotFoundException::new);
        if (!access.allowsAnyFranchise(proposal.getFranchiseId(), proposal.getFranchiseBId())
                || !access.managedByCaller(proposal.getProfileAId(), proposal.getProfileBId())) {
            throw new ProposalNotFoundException();
        }
        return proposal;
    }

    /**
     * A customer asked their agent to pursue another customer (agent-led organizations). Records the request for the two sides'
     * agents; nothing is shown to either customer. Asking again while a proposal between the two is open returns that one.
     */
    public CustomerRequest requestFromCustomer(String requesterUserId, String tenantId, FranchiseCustomerAccess.Customer from,
                                               FranchiseCustomerAccess.Customer to) {
        String aId = from.profile().getId();
        String bId = to.profile().getId();
        Optional<FranchiseProposal> open = proposals.findBetween(tenantId, aId, bId).stream().filter(p -> !p.getStage().isTerminal()).findFirst();
        if (open.isPresent()) {
            return new CustomerRequest(open.get(), false);
        }
        String franchiseId = blankToNull(from.user().getFranchiseId());
        Instant now = clock.instant();
        FranchiseProposal saved = proposals.save(FranchiseProposal.builder()
                .tenantId(tenantId)
                .franchiseId(franchiseId)
                .franchiseBId(otherFranchise(franchiseId, blankToNull(to.user().getFranchiseId())))
                .profileAId(aId)
                .profileBId(bId)
                .stage(ProposalStage.REQUESTED)
                .firstResponseDueAt(settings.getFirstResponseHours() > 0 ? now.plus(java.time.Duration.ofHours(settings.getFirstResponseHours())) : null)
                .createdBy(requesterUserId)
                .createdAt(now)
                .updatedAt(now)
                .build());
        events.save(FranchiseProposalEvent.builder()
                .proposalId(saved.getId())
                .tenantId(tenantId)
                .toStage(ProposalStage.REQUESTED)
                .actorUserId(requesterUserId)
                .note("Asked by the customer")
                .at(now)
                .build());
        return new CustomerRequest(saved, true);
    }

    /** A customer's request and whether this call created it (false when an open one between the two already existed). */
    public record CustomerRequest(FranchiseProposal proposal, boolean created) {
    }

    /**
     * The customer takes back their request. Only while it is still REQUESTED: once the agents have started, the customer tells their
     * agent, who records it as a decline so the other side is told properly.
     */
    public FranchiseProposal withdrawByCustomer(String requesterUserId, String tenantId, String proposalId, String requesterProfileId) {
        FranchiseProposal proposal = proposals.findByIdAndTenantId(proposalId, tenantId).orElseThrow(ProposalNotFoundException::new);
        if (!requesterProfileId.equals(proposal.getProfileAId())) {
            throw new ProposalNotFoundException();
        }
        if (proposal.getStage() != ProposalStage.REQUESTED) {
            throw new InvalidProposalException("Your agent has already started on this request. Please tell your agent");
        }
        Instant now = clock.instant();
        proposal.setStage(ProposalStage.WITHDRAWN);
        proposal.setDeclineReason("Withdrawn by the customer");
        proposal.setUpdatedAt(now);
        FranchiseProposal saved = proposals.save(proposal);
        events.save(FranchiseProposalEvent.builder()
                .proposalId(saved.getId())
                .tenantId(tenantId)
                .fromStage(ProposalStage.REQUESTED)
                .toStage(ProposalStage.WITHDRAWN)
                .actorUserId(requesterUserId)
                .note("Withdrawn by the customer")
                .at(now)
                .build());
        return saved;
    }

    /** B's franchise when it differs from A's, else null (the same agent team handles both sides). */
    private static String otherFranchise(String aFranchise, String bFranchise) {
        return Objects.equals(aFranchise, bFranchise) ? null : bFranchise;
    }

    private void requireConsent(String profileId) {
        if (!biodata.findByProfileId(profileId).map(FranchiseBiodata::hasConsent).orElse(false)) {
            throw new ProposalConsentRequiredException();
        }
    }

    private static void validateStep(ProposalStage target, FranchiseProposalStepRequest request, Instant now) {
        if (target == ProposalStage.CONFIRMED) {
            throw new InvalidProposalException("The marriage is confirmed by each family separately");
        }
        if (ANSWER_STAGES.contains(target) && request.answeredBy() == null) {
            throw new InvalidProposalException("Say who gave the answer");
        }
        if (target.isDecline() && isBlank(request.reason())) {
            throw new InvalidProposalException("A reason is required when a proposal ends without a marriage");
        }
        if (target == ProposalStage.MEETING_SET) {
            if (request.meetingAt() == null || isBlank(request.meetingVenue())) {
                throw new InvalidProposalException("A meeting needs a date and time and a place");
            }
            if (request.meetingAt().isBefore(now)) {
                throw new InvalidProposalException("A meeting cannot be set in the past");
            }
        }
        if (target == ProposalStage.MARRIAGE_FIXED && request.weddingDate() != null
                && request.weddingDate().isBefore(LocalDate.ofInstant(now, ZoneOffset.UTC))) {
            throw new InvalidProposalException("The wedding date cannot be in the past");
        }
    }

    private FranchiseProposalDetailResponse detail(FranchiseProposal proposal) {
        // CONFIRMED is reached only by both families confirming, never by recording a step.
        List<ProposalStage> next = proposal.getStage().next().stream().filter(stage -> stage != ProposalStage.CONFIRMED).sorted().toList();
        return new FranchiseProposalDetailResponse(summaryWithAgents(proposal),
                events.findByProposalIdOrderByAtAsc(proposal.getId()).stream().map(mapper::toResponse).toList(), next);
    }

    private FranchiseProposalResponse summary(FranchiseProposal proposal) {
        Profile a = profiles.findById(proposal.getProfileAId()).orElse(null);
        Profile b = profiles.findById(proposal.getProfileBId()).orElse(null);
        return mapper.toResponse(proposal, a, b);
    }

    /** One proposal with each customer's own agent named (the person to call), which the list leaves out. */
    private FranchiseProposalResponse summaryWithAgents(FranchiseProposal proposal) {
        Profile a = profiles.findById(proposal.getProfileAId()).orElse(null);
        Profile b = profiles.findById(proposal.getProfileBId()).orElse(null);
        return mapper.toResponse(proposal, a, b, a == null ? null : agentDirectory.agentOf(a.getUserId()).orElse(null),
                b == null ? null : agentDirectory.agentOf(b.getUserId()).orElse(null));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }
}
