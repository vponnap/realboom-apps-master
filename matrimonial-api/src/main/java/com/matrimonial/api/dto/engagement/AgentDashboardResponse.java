package com.matrimonial.api.dto.engagement;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.franchise.ProposalStage;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * What an agent sees on their home screen: their customers, where their leads stand, the meetings coming up this week, requests that
 * waited too long, and marriages confirmed. Counts cover the agent's customers who are a side of a proposal.
 */
public record AgentDashboardResponse(int customers, Map<DomainEnums.AccountStatus, Integer> customersByStatus, int openLeads,
                                     Map<ProposalStage, Integer> leadsByStage, int overdueRequests, int successes,
                                     List<UpcomingMeeting> meetingsThisWeek) {

    /** A meeting of one of the agent's customers in the coming week. */
    public record UpcomingMeeting(String proposalId, String customerAName, String customerBName, Instant meetingAt, String venue) {
    }
}
