package com.railcab.franchise.domain.deal;

import java.time.LocalDate;
import java.util.List;

/** Port for the agent deals. Every method filters on the organization. Writes must run inside the caller's transaction. */
public interface AgentDealStore {

    /** Serialises changes of one franchise's deals (locks the franchise row); call first inside the transaction. */
    void lock(String tenantId, String franchiseId);

    /** Every version of the agent's deal in the franchise and application, earliest first. */
    List<AgentDeal> history(String tenantId, String franchiseId, String applicationCode, String agentUserId);

    /** Every version of the agent's deals in the organization (all franchises), by franchise, application and start. */
    List<AgentDeal> forAgent(String tenantId, String agentUserId);

    /** Deletes the versions that start after {@code today} (never started, so nothing accrued under them) and returns them. */
    List<AgentDeal> deletePending(String tenantId, String franchiseId, String applicationCode, String agentUserId, LocalDate today);

    /** Adds the version as the next deal version; the version number in the argument is ignored. */
    AgentDeal insert(AgentDeal deal);
}
