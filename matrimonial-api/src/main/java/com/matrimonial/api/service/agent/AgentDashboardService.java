package com.matrimonial.api.service.agent;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.dto.engagement.AgentDashboardResponse;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The numbers on an agent's home screen, for the customers the agent manages. Bounded: it looks at no more than
 * {@link #MAX_CUSTOMERS} customers and {@link #MAX_PROPOSALS} proposals, newest first.
 */
@Service
@RequiredArgsConstructor
public class AgentDashboardService {

    static final int MAX_CUSTOMERS = 500;
    static final int MAX_PROPOSALS = 1000;
    static final int MAX_MEETINGS_LISTED = 10;
    private static final Duration MEETING_WINDOW = Duration.ofDays(7);

    private final CustomerAssignmentService assignments;
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final FranchiseProposalRepository proposals;
    private final Clock clock;

    public AgentDashboardResponse dashboard(String tenantId, String agentUserId) {
        Set<String> customerIds = assignments.customerIdsOf(tenantId, agentUserId);
        Map<DomainEnums.AccountStatus, Integer> byStatus = new EnumMap<>(DomainEnums.AccountStatus.class);
        List<String> profileIds = new ArrayList<>();
        int counted = 0;
        for (String customerId : customerIds) {
            if (counted++ >= MAX_CUSTOMERS) {
                break;
            }
            users.findById(customerId).ifPresent(user -> {
                if (user.getAccountStatus() != null) {
                    byStatus.merge(user.getAccountStatus(), 1, Integer::sum);
                }
            });
            profiles.findByUserId(customerId).ifPresent(profile -> profileIds.add(profile.getId()));
        }

        Instant now = clock.instant();
        Instant weekEnd = now.plus(MEETING_WINDOW);
        List<FranchiseProposal> mine = tenantId == null ? List.of() : proposals.findInvolving(tenantId, profileIds, MAX_PROPOSALS);
        Map<ProposalStage, Integer> byStage = new EnumMap<>(ProposalStage.class);
        int open = 0;
        int overdue = 0;
        int successes = 0;
        List<FranchiseProposal> meetings = new ArrayList<>();
        for (FranchiseProposal proposal : mine) {
            ProposalStage stage = proposal.getStage();
            byStage.merge(stage, 1, Integer::sum);
            if (!stage.isTerminal()) {
                open++;
            }
            if (stage == ProposalStage.CONFIRMED) {
                successes++;
            }
            if (stage == ProposalStage.REQUESTED && proposal.getFirstResponseDueAt() != null && proposal.getFirstResponseDueAt().isBefore(now)) {
                overdue++;
            }
            if (stage == ProposalStage.MEETING_SET && proposal.getMeetingAt() != null
                    && !proposal.getMeetingAt().isBefore(now) && proposal.getMeetingAt().isBefore(weekEnd)) {
                meetings.add(proposal);
            }
        }
        List<AgentDashboardResponse.UpcomingMeeting> upcoming = meetings.stream()
                .sorted(Comparator.comparing(FranchiseProposal::getMeetingAt))
                .limit(MAX_MEETINGS_LISTED)
                .map(p -> new AgentDashboardResponse.UpcomingMeeting(p.getId(), nameOf(p.getProfileAId()), nameOf(p.getProfileBId()),
                        p.getMeetingAt(), p.getMeetingVenue()))
                .toList();
        return new AgentDashboardResponse(customerIds.size(), byStatus, open, byStage, overdue, successes, upcoming);
    }

    private String nameOf(String profileId) {
        return profiles.findById(profileId).map(Profile::getFullName).orElse(null);
    }
}
