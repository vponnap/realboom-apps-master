package com.matrimonial.api.domain.franchise;

import java.util.EnumSet;
import java.util.Set;

/**
 * Where a broker-led proposal stands. A proposal pairs customer A with customer B; the agent shows each side the other's
 * biodata, in turn, and records what each side and then both families decide. Only the moves in {@link #next()} are allowed.
 * The ends ({@link #isTerminal()}) are final.
 */
public enum ProposalStage {
    /**
     * A customer asked their agent to pursue the other customer. Nothing is shown to either side yet: A's agent talks to A, then to
     * B's agent, and moves it to SHARED once both customers have consented to be shown.
     */
    REQUESTED,
    /** Created by an agent: A is about to be shown B's biodata. */
    SHARED,
    A_LIKED,
    SHOWN_TO_B,
    B_LIKED,
    MEETING_SET,
    MET,
    FAMILY_TALKS,
    FAMILIES_AGREED,
    MARRIAGE_FIXED,
    /** Both families have confirmed the marriage; the success fee is booked. */
    CONFIRMED,
    A_DECLINED,
    B_DECLINED,
    FAMILIES_DECLINED,
    WITHDRAWN;

    /** The stages this one may move to. A proposal can always be withdrawn until it ends. */
    public Set<ProposalStage> next() {
        Set<ProposalStage> moves = switch (this) {
            case REQUESTED -> EnumSet.of(SHARED);
            case SHARED -> EnumSet.of(A_LIKED, A_DECLINED);
            case A_LIKED -> EnumSet.of(SHOWN_TO_B);
            case SHOWN_TO_B -> EnumSet.of(B_LIKED, B_DECLINED);
            case B_LIKED -> EnumSet.of(MEETING_SET);
            case MEETING_SET -> EnumSet.of(MEETING_SET, MET);
            case MET -> EnumSet.of(FAMILY_TALKS, FAMILIES_DECLINED);
            case FAMILY_TALKS -> EnumSet.of(FAMILIES_AGREED, FAMILIES_DECLINED);
            case FAMILIES_AGREED -> EnumSet.of(MARRIAGE_FIXED);
            case MARRIAGE_FIXED -> EnumSet.of(CONFIRMED);
            default -> EnumSet.noneOf(ProposalStage.class);
        };
        if (!isTerminal()) {
            moves.add(WITHDRAWN);
        }
        return moves;
    }

    public boolean canMoveTo(ProposalStage target) {
        return next().contains(target);
    }

    /** True for a stage nothing follows: a decline, a withdrawal, or the marriage being confirmed. */
    public boolean isTerminal() {
        return this == A_DECLINED || this == B_DECLINED || this == FAMILIES_DECLINED || this == WITHDRAWN || this == CONFIRMED;
    }

    /** True for a stage that ends the proposal without a marriage. */
    public boolean isDecline() {
        return this == A_DECLINED || this == B_DECLINED || this == FAMILIES_DECLINED || this == WITHDRAWN;
    }
}
