package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * "This customer was brought by this agent, in this app" (design section 5.9). At most one ACTIVE link per
 * customer; the first link wins.
 *
 * @param id             link id
 * @param tenantId       tenant
 * @param customerUserId customer
 * @param agentUserId    agent
 * @param appCode        app where the link was made
 * @param source         how it was made
 * @param status         ACTIVE or ENDED
 * @param linkedAt       creation time
 * @param endedAt        end time
 * @param endedBy        user who ended it
 */
public record AgentLink(UUID id, String tenantId, String customerUserId, String agentUserId, String appCode,
                        LinkSource source, LinkStatus status, Instant linkedAt, Instant endedAt, String endedBy) {

    /** @return an ended copy */
    public AgentLink end(Instant when, String by) {
        return new AgentLink(id, tenantId, customerUserId, agentUserId, appCode, source, LinkStatus.ENDED, linkedAt,
                when, by);
    }
}
