package com.railcab.wallet.domain.model;

/** Where the value of an agent load comes from. */
public enum FundingSource {
    /** The agent pays from their prepaid float (needs float, or credit limit, to cover it). */
    AGENT_FLOAT,
    /** The agent took the money from the customer in person; it is held as the agent's cash-in-hand until handed over. */
    CASH_FROM_CUSTOMER
}
