package com.railcab.franchise.domain.wallet;

import java.math.BigDecimal;

/** Fixed values of a franchise's agent wallet allocation (see {@link AgentWalletPolicy}). */
public final class AgentWalletConstants {

    /** A franchise is given this many times its fee to share between its agent places, unless configured otherwise. */
    public static final BigDecimal DEFAULT_MULTIPLIER = new BigDecimal("2");

    /** Money is kept to the paisa. */
    public static final int MONEY_SCALE = 2;

    /** Idempotency key prefix of an agent's credit at the wallet: one credit per franchise membership, ever. */
    public static final String IDEMPOTENCY_PREFIX = "FRANCHISE_AGENT:";

    /** Delivery states of a recorded allocation. */
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_CREDITED = "CREDITED";

    /** Longest failure reason kept with a pending allocation. */
    public static final int MAX_ERROR_LENGTH = 500;

    private AgentWalletConstants() {
    }
}
