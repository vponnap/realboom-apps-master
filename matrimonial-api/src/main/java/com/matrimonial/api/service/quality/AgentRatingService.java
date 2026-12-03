package com.matrimonial.api.service.quality;

import com.matrimonial.api.domain.AgentRating;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.dto.AgentRatingSummaryResponse;
import com.matrimonial.api.dto.RateAgentRequest;
import com.matrimonial.api.exception.AgentNotFoundException;
import com.matrimonial.api.exception.ContactInfoNotAllowedException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.exception.RatingAlreadyGivenException;
import com.matrimonial.api.exception.RatingNotAllowedException;
import com.matrimonial.api.repository.AgentRatingRepository;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.agent.CustomerAssignmentService;
import com.matrimonial.api.service.engagement.CustomerAgentDirectory;
import com.matrimonial.api.service.franchise.FranchiseCustomerAccess;
import com.matrimonial.api.util.ContactInfoDetector;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Customers rate the agent who manages them; the franchise and HQ read how an agent is rated. A rating is about the customer's own agent
 * (the server finds the agent, the request never names one), once in general and once per ended proposal. The comment is shown to staff
 * without the customer's identity, and may not carry contact details.
 */
@Service
@RequiredArgsConstructor
public class AgentRatingService {

    /** How many of an agent's newest ratings the summary is computed from. */
    static final int SUMMARY_SAMPLE = 200;
    static final int RECENT_SHOWN = 10;

    private final AgentRatingRepository ratings;
    private final CustomerAgentDirectory directory;
    private final ProfileRepository profiles;
    private final FranchiseProposalRepository proposals;
    private final CustomerAssignmentService assignments;
    private final UserRepository users;
    private final FranchiseCustomerAccess access;
    private final Clock clock;

    public AgentRating rate(String tenantId, String customerUserId, RateAgentRequest request) {
        String agentUserId = directory.agentUserIdOf(customerUserId).orElseThrow(RatingNotAllowedException::new);
        if (ContactInfoDetector.containsContactInfo(request.comment())) {
            throw new ContactInfoNotAllowedException();
        }
        String proposalId = request.proposalId() == null || request.proposalId().isBlank() ? null : request.proposalId().trim();
        if (proposalId != null) {
            Profile mine = profiles.findByUserId(customerUserId).orElseThrow(ProfileNotFoundException::new);
            FranchiseProposal proposal = proposals.findByIdAndTenantId(proposalId, tenantId).orElseThrow(RatingNotAllowedException::new);
            if (!proposal.involves(mine.getId()) || !proposal.getStage().isTerminal()) {
                throw new RatingNotAllowedException();
            }
        }
        if (ratings.findExisting(customerUserId, agentUserId, proposalId).isPresent()) {
            throw new RatingAlreadyGivenException();
        }
        return ratings.save(AgentRating.builder()
                .tenantId(tenantId)
                .customerUserId(customerUserId)
                .agentUserId(agentUserId)
                .proposalId(proposalId)
                .score(request.score())
                .comment(request.comment() == null || request.comment().isBlank() ? null : request.comment().trim())
                .createdAt(clock.instant())
                .build());
    }

    /** How customers rate the agent, for a franchise person who reaches one of the agent's customers, or for HQ. */
    public AgentRatingSummaryResponse summary(String tenantId, String agentUserId) {
        requireReachable(tenantId, agentUserId);
        List<AgentRating> sample = ratings.findByAgentUserId(agentUserId, SUMMARY_SAMPLE);
        Map<Integer, Integer> distribution = new TreeMap<>();
        for (int score = 1; score <= 5; score++) {
            distribution.put(score, 0);
        }
        double total = 0;
        for (AgentRating rating : sample) {
            distribution.merge(rating.getScore(), 1, Integer::sum);
            total += rating.getScore();
        }
        double average = sample.isEmpty() ? 0 : Math.round(total / sample.size() * 100.0) / 100.0;
        List<AgentRatingSummaryResponse.Recent> recent = sample.stream().limit(RECENT_SHOWN)
                .map(r -> new AgentRatingSummaryResponse.Recent(r.getScore(), r.getComment(), r.getCreatedAt())).toList();
        return new AgentRatingSummaryResponse(agentUserId, sample.size(), average, distribution, recent);
    }

    private void requireReachable(String tenantId, String agentUserId) {
        List<String> mine = access.callerFranchises();
        if (mine.isEmpty()) {
            return;
        }
        boolean reachable = assignments.customerIdsOf(tenantId, agentUserId).stream()
                .map(id -> users.findById(id).map(User::getFranchiseId).orElse(null))
                .anyMatch(franchise -> franchise != null && mine.contains(franchise));
        if (!reachable) {
            throw new AgentNotFoundException();
        }
    }
}
