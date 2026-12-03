package com.matrimonial.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** How customers rate an agent, from their newest ratings. Who gave a rating is not shown. */
public record AgentRatingSummaryResponse(String agentUserId, int count, double average, Map<Integer, Integer> distribution,
                                         List<Recent> recent) {

    /** One recent rating, without the customer. */
    public record Recent(int score, String comment, Instant createdAt) {
    }
}
