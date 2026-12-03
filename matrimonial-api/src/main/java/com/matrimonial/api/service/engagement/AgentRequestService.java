package com.matrimonial.api.service.engagement;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.dto.InterestResponse;
import com.matrimonial.api.dto.engagement.AgentRequestResponse;
import com.matrimonial.api.dto.engagement.AgentRequestStatus;
import com.matrimonial.api.exception.InvalidInterestException;
import com.matrimonial.api.service.i18n.LocalizationService;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.account.AccountActivationGuard;
import com.matrimonial.api.service.franchise.FranchiseCustomerAccess;
import com.matrimonial.api.service.franchise.FranchiseProposalService;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import com.matrimonial.api.service.notification.NotificationService;
import com.matrimonial.api.service.ops.OpsNotificationService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileVisibilityService;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * The customer's side of the agent-led flow: "ask my agent" about someone they browsed. It records a REQUESTED proposal that the
 * two sides' agents work (call the customer, call the other agent, share biodata, set the meeting); it never sends anything to the
 * other customer. The customer sees only a coarse status and, while a meeting is set, its date and place.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AgentRequestService {

    private static final int MAX_LISTED = 100;

    private final MatrimonyEngagementPolicyResolver policies;
    private final FranchiseProposalService proposals;
    private final FranchiseProposalRepository proposalRepository;
    private final FranchiseCustomerAccess access;
    private final ProfileService profileService;
    private final ProfileRepository profiles;
    private final ProfileVisibilityService visibility;
    private final OrganizationVisibility organizationVisibility;
    private final AccountActivationGuard activationGuard;
    private final CustomerAgentDirectory directory;
    private final NotificationService notifications;
    private final LocalizationService localization;
    private final OpsNotificationService opsNotifications;

    /**
     * Asks the caller's agent to pursue the profile. The same checks as sending an interest apply (activated account, approved
     * profile of the same organization, not blocked). Asking again while a request is open returns the open one.
     *
     * @throws InvalidInterestException when the caller's organization lets customers send interests themselves
     */
    public AgentRequestResponse request(String userId, String receiverProfileId) {
        activationGuard.requireActivated(userId);
        Profile sender = profileService.findOwnProfileOrThrow(userId);
        if (sender.getId().equals(receiverProfileId)) {
            throw new InvalidInterestException("You cannot ask your agent about yourself");
        }
        Profile receiver = profiles.findById(receiverProfileId).orElseThrow(ProfileNotFoundException::new);
        if (receiver.getReviewStatus() != DomainEnums.ReviewStatus.APPROVED || !organizationVisibility.canSee(userId, receiver)
                || visibility.isBlocked(sender.getId(), receiverProfileId)) {
            throw new ProfileNotFoundException();
        }
        if (!policies.forPair(userId, receiver.getUserId()).agentLed()) {
            throw new InvalidInterestException("Interests are sent directly in this organization");
        }
        String tenantId = organizationVisibility.tenantOf(userId);
        FranchiseProposalService.CustomerRequest result = proposals.requestFromCustomer(userId, tenantId,
                access.lookupInTenant(tenantId, sender.getId()), access.lookupInTenant(tenantId, receiver.getId()));
        if (result.created()) {
            notifyAgents(sender, receiver, result.proposal());
        }
        return toResponse(result.proposal(), receiver);
    }

    /**
     * Tells the customer's own agent to get in touch with their customer, and the other customer's agent that someone is interested
     * in theirs. A customer who has no agent (signed up alone) has nobody to tell; the request still waits in the agents' list. A
     * failed message never fails the request.
     */
    private void notifyAgents(Profile sender, Profile receiver, FranchiseProposal proposal) {
        // The ops feed of the organization: reaches the staff even when neither customer has an agent of their own.
        try {
            opsNotifications.notify(DomainEnums.OpsNotificationType.AGENT_REQUEST,
                    sender.getFullName() + " asked for an introduction to " + receiver.getFullName(), proposal.getId());
        } catch (RuntimeException e) {
            log.warn("agent.request.ops-notify.failed proposalId={}", proposal.getId());
        }
        Map<String, String> data = Map.of("proposalId", proposal.getId());
        directory.agentUserIdOf(sender.getUserId()).ifPresent(agentId -> push(agentId, "push.agentRequest.own.body", data,
                sender.getFullName(), receiver.getFullName()));
        directory.agentUserIdOf(receiver.getUserId()).ifPresent(agentId -> push(agentId, "push.agentRequest.other.body", data,
                receiver.getFullName()));
    }

    private void push(String agentUserId, String bodyKey, Map<String, String> data, Object... args) {
        try {
            notifications.sendPush(agentUserId, DomainEnums.NotificationType.AGENT_REQUEST,
                    localization.message(agentUserId, "push.agentRequest.title"), localization.message(agentUserId, bodyKey, args), data);
        } catch (RuntimeException e) {
            log.warn("agent.request.notify.failed agentUserId={}", agentUserId);
        }
    }

    /** Takes back a request that is still REQUESTED. The id is the one the request (or its interest-shaped form) was given. */
    public void withdraw(String userId, String requestId) {
        Profile me = profileService.findOwnProfileOrThrow(userId);
        proposals.withdrawByCustomer(userId, organizationVisibility.tenantOf(userId), requestId, me.getId());
    }

    /** The caller's requests in the shape of sent interests (PENDING while open, ACCEPTED once married, DECLINED if it ended), newest first, without withdrawn ones. */
    public List<InterestResponse> sentAsInterests(String userId) {
        Profile me = profileService.findOwnProfileOrThrow(userId);
        String tenantId = organizationVisibility.tenantOf(userId);
        if (tenantId == null) {
            return List.of();
        }
        return proposalRepository.search(tenantId, List.of(), me.getId(), null, PageRequest.of(0, MAX_LISTED)).stream()
                .filter(p -> me.getId().equals(p.getProfileAId()) && p.getStage() != ProposalStage.WITHDRAWN)
                .map(p -> {
                    InterestResponse base = asInterest(p.getId(), me, profiles.findById(p.getProfileBId()).orElse(null), p.getCreatedAt(), p.getUpdatedAt());
                    base.setStatus(p.getStage() == ProposalStage.CONFIRMED ? DomainEnums.InterestStatus.ACCEPTED
                            : p.getStage().isDecline() ? DomainEnums.InterestStatus.DECLINED : DomainEnums.InterestStatus.PENDING);
                    return base;
                })
                .toList();
    }

    /** The same request as an interest the customer's app already understands: PENDING, never accepted by anyone but the agents. */
    public InterestResponse requestAsInterest(String userId, String receiverProfileId) {
        AgentRequestResponse request = request(userId, receiverProfileId);
        Profile sender = profileService.findOwnProfileOrThrow(userId);
        Profile receiver = profiles.findById(receiverProfileId).orElseThrow(ProfileNotFoundException::new);
        return asInterest(request.id(), sender, receiver, request.createdAt(), request.updatedAt());
    }

    /** The caller's own requests, newest first (those they made, not ones about them). */
    public List<AgentRequestResponse> mine(String userId) {
        Profile me = profileService.findOwnProfileOrThrow(userId);
        String tenantId = organizationVisibility.tenantOf(userId);
        if (tenantId == null) {
            return List.of();
        }
        return proposalRepository.search(tenantId, List.of(), me.getId(), null, PageRequest.of(0, MAX_LISTED)).stream()
                .filter(p -> me.getId().equals(p.getProfileAId()))
                .map(p -> toResponse(p, profiles.findById(p.getProfileBId()).orElse(null)))
                .toList();
    }

    /** The caller's latest request about the profile, if any. */
    public Optional<AgentRequestResponse> with(String userId, String otherProfileId) {
        Profile me = profileService.findOwnProfileOrThrow(userId);
        String tenantId = organizationVisibility.tenantOf(userId);
        if (tenantId == null) {
            return Optional.empty();
        }
        Profile other = profiles.findById(otherProfileId).orElse(null);
        return proposalRepository.findBetween(tenantId, me.getId(), otherProfileId).stream()
                .filter(p -> me.getId().equals(p.getProfileAId()))
                .max(Comparator.comparing(FranchiseProposal::getCreatedAt))
                .map(p -> toResponse(p, other));
    }

    /** The latest request as an interest-shaped response, for the existing "interest with this profile" lookup. */
    public Optional<InterestResponse> withAsInterest(String userId, String otherProfileId) {
        Profile me = profileService.findOwnProfileOrThrow(userId);
        Profile other = profiles.findById(otherProfileId).orElse(null);
        return with(userId, otherProfileId).map(r -> asInterest(r.id(), me, other, r.createdAt(), r.updatedAt()));
    }

    private static InterestResponse asInterest(String id, Profile sender, Profile receiver, Instant createdAt, Instant updatedAt) {
        return InterestResponse.builder()
                .id(id)
                .senderProfileId(sender.getId())
                .senderFullName(sender.getFullName())
                .senderPrimaryPhotoId(firstPhoto(sender))
                .receiverProfileId(receiver != null ? receiver.getId() : null)
                .receiverFullName(receiver != null ? receiver.getFullName() : null)
                .receiverPrimaryPhotoId(firstPhoto(receiver))
                .status(DomainEnums.InterestStatus.PENDING)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .messagingAllowed(false)
                .build();
    }

    private static AgentRequestResponse toResponse(FranchiseProposal proposal, Profile other) {
        boolean meeting = proposal.getStage() == ProposalStage.MEETING_SET;
        return new AgentRequestResponse(proposal.getId(), proposal.getProfileBId(), other != null ? other.getFullName() : null,
                other != null ? other.getCity() : null, firstPhoto(other), AgentRequestStatus.from(proposal.getStage()),
                meeting ? proposal.getMeetingAt() : null, meeting ? proposal.getMeetingVenue() : null, proposal.getCreatedAt(),
                proposal.getUpdatedAt());
    }

    private static String firstPhoto(Profile profile) {
        return profile == null || profile.getPhotoIds() == null || profile.getPhotoIds().isEmpty() ? null : profile.getPhotoIds().get(0);
    }
}
