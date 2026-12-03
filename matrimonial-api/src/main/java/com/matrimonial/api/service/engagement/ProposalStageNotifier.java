package com.matrimonial.api.service.engagement;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.i18n.LocalizationService;
import com.matrimonial.api.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Tells the agents of both customers about a proposal: when it moves to another stage, before a meeting, and when a customer's
 * request has waited too long. Each agent hears it in their own language, as a push. The agent who made the change is not told about
 * their own action. A customer who has no agent has nobody to tell. Best effort: a failed message never fails the step.
 */
@Component
@RequiredArgsConstructor
public class ProposalStageNotifier {

    private static final Logger log = LoggerFactory.getLogger(ProposalStageNotifier.class);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm").withZone(ZoneId.of("Asia/Kolkata"));

    private final CustomerAgentDirectory directory;
    private final ProfileRepository profiles;
    private final NotificationService notifications;
    private final LocalizationService localization;

    /** The proposal moved from one stage to another. A fresh request is announced by the request flow, so REQUESTED is skipped here. */
    public void stageChanged(FranchiseProposal proposal, ProposalStage to, String actorUserId) {
        if (to == ProposalStage.REQUESTED) {
            return;
        }
        Names names = namesOf(proposal);
        if (names == null) {
            return;
        }
        for (String agentId : agentsOf(names, actorUserId)) {
            if (to == ProposalStage.MEETING_SET && proposal.getMeetingAt() != null) {
                push(agentId, proposal, "push.proposal.meeting.body", names.a().getFullName(), names.b().getFullName(),
                        WHEN.format(proposal.getMeetingAt()), proposal.getMeetingVenue());
            } else {
                push(agentId, proposal, "push.proposal.stage.body", names.a().getFullName(), names.b().getFullName(),
                        localization.message(agentId, "push.proposal.stage." + to.name()));
            }
        }
        tellCustomers(proposal, to, names);
    }

    /**
     * Tells the customers about the moments that matter to them, never about each other: a meeting is set, a marriage is fixed or
     * confirmed (both customers), or the introduction will not go ahead (only the customer who asked for it, and without saying who
     * declined). The customers never learn the other side's name or contact from this.
     */
    private void tellCustomers(FranchiseProposal proposal, ProposalStage to, Names names) {
        String first = names.a().getUserId();
        String second = names.b().getUserId();
        switch (to) {
            case MEETING_SET -> {
                if (proposal.getMeetingAt() != null) {
                    pushCustomer(first, proposal, "push.introduction.meeting.body", WHEN.format(proposal.getMeetingAt()), proposal.getMeetingVenue());
                    pushCustomer(second, proposal, "push.introduction.meeting.body", WHEN.format(proposal.getMeetingAt()), proposal.getMeetingVenue());
                }
            }
            case MARRIAGE_FIXED -> {
                pushCustomer(first, proposal, "push.introduction.fixed.body");
                pushCustomer(second, proposal, "push.introduction.fixed.body");
            }
            case CONFIRMED -> {
                pushCustomer(first, proposal, "push.introduction.confirmed.body");
                pushCustomer(second, proposal, "push.introduction.confirmed.body");
            }
            case A_DECLINED, B_DECLINED, FAMILIES_DECLINED -> pushCustomer(first, proposal, "push.introduction.declined.body");
            default -> {
                // No message to the customers for the steps in between.
            }
        }
    }

    private void pushCustomer(String customerUserId, FranchiseProposal proposal, String bodyKey, Object... args) {
        if (customerUserId == null) {
            return;
        }
        try {
            notifications.sendPush(customerUserId, DomainEnums.NotificationType.INTRODUCTION_UPDATE,
                    localization.message(customerUserId, "push.introduction.title"), localization.message(customerUserId, bodyKey, args),
                    Map.of("proposalId", proposal.getId()));
        } catch (RuntimeException e) {
            log.warn("proposal.notify.customer.failed proposalId={} userId={}", proposal.getId(), customerUserId);
        }
    }

    /** A meeting is coming up. */
    public void meetingSoon(FranchiseProposal proposal) {
        Names names = namesOf(proposal);
        if (names == null || proposal.getMeetingAt() == null) {
            return;
        }
        for (String agentId : agentsOf(names, null)) {
            push(agentId, proposal, "push.proposal.reminder.body", names.a().getFullName(), names.b().getFullName(),
                    WHEN.format(proposal.getMeetingAt()), proposal.getMeetingVenue());
        }
    }

    /** A customer's request has not been acted on within the agreed time. */
    public void firstResponseOverdue(FranchiseProposal proposal) {
        Names names = namesOf(proposal);
        if (names == null) {
            return;
        }
        for (String agentId : agentsOf(names, null)) {
            push(agentId, proposal, "push.proposal.overdue.body", names.a().getFullName(), names.b().getFullName());
        }
    }

    private record Names(Profile a, Profile b) {
    }

    private Names namesOf(FranchiseProposal proposal) {
        Profile a = profiles.findById(proposal.getProfileAId()).orElse(null);
        Profile b = profiles.findById(proposal.getProfileBId()).orElse(null);
        return a == null || b == null ? null : new Names(a, b);
    }

    /** The agents of both customers, each once, without the person who made the change. */
    private Set<String> agentsOf(Names names, String exceptUserId) {
        Set<String> agents = new LinkedHashSet<>();
        directory.agentUserIdOf(names.a().getUserId()).ifPresent(agents::add);
        directory.agentUserIdOf(names.b().getUserId()).ifPresent(agents::add);
        if (exceptUserId != null) {
            agents.remove(exceptUserId);
        }
        return agents;
    }

    private void push(String agentUserId, FranchiseProposal proposal, String bodyKey, Object... args) {
        try {
            notifications.sendPush(agentUserId, DomainEnums.NotificationType.AGENT_REQUEST,
                    localization.message(agentUserId, "push.proposal.title"), localization.message(agentUserId, bodyKey, args),
                    Map.of("proposalId", proposal.getId()));
        } catch (RuntimeException e) {
            log.warn("proposal.notify.failed proposalId={} agentUserId={}", proposal.getId(), agentUserId);
        }
    }
}
