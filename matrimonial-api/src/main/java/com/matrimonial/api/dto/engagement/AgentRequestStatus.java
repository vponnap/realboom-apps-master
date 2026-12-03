package com.matrimonial.api.dto.engagement;

import com.matrimonial.api.domain.franchise.ProposalStage;

/**
 * Where a customer's request to their agent stands, as the customer is told. Deliberately coarser than {@link ProposalStage}: the
 * customer never learns which side declined or why, only that it ended.
 */
public enum AgentRequestStatus {
    /** The agent has the request and will get in touch. */
    REQUESTED,
    /** The agents are working on it (the two customers are being asked and shown to each other). */
    IN_PROGRESS,
    /** A meeting is set; the date and place are on the request. */
    MEETING,
    /** The families are talking, or the marriage is fixed. */
    FAMILY_TALKS,
    /** Both families confirmed the marriage. */
    MARRIED,
    /** Ended without a marriage. */
    CLOSED;

    public static AgentRequestStatus from(ProposalStage stage) {
        return switch (stage) {
            case REQUESTED -> REQUESTED;
            case SHARED, A_LIKED, SHOWN_TO_B, B_LIKED -> IN_PROGRESS;
            case MEETING_SET, MET -> MEETING;
            case FAMILY_TALKS, FAMILIES_AGREED, MARRIAGE_FIXED -> FAMILY_TALKS;
            case CONFIRMED -> MARRIED;
            case A_DECLINED, B_DECLINED, FAMILIES_DECLINED, WITHDRAWN -> CLOSED;
        };
    }
}
