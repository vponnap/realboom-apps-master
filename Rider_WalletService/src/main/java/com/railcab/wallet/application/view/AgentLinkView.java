package com.railcab.wallet.application.view;

import com.railcab.wallet.domain.model.AgentLink;

/**
 * An agent to customer link.
 *
 * @param linkId         id
 * @param customerUserId customer
 * @param agentUserId    agent
 * @param appCode        app where the link was made
 * @param source         source
 * @param status         ACTIVE or ENDED
 * @param linkedAt       link time
 * @param endedAt        end time
 * @param endedBy        who ended it
 */
public record AgentLinkView(String linkId, String customerUserId, String agentUserId, String appCode, String source,
                            String status, String linkedAt, String endedAt, String endedBy) {

    /** @return the view of a link */
    public static AgentLinkView of(AgentLink l) {
        return new AgentLinkView(ViewFormat.id(l.id()), l.customerUserId(), l.agentUserId(), l.appCode(),
                l.source().name(), l.status().name(), ViewFormat.time(l.linkedAt()), ViewFormat.time(l.endedAt()),
                l.endedBy());
    }
}
