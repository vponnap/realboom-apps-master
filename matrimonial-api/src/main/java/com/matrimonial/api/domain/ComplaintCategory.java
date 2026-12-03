package com.matrimonial.api.domain;

/** What a complaint is about. Codes are stored and queried, so they are never renamed. */
public enum ComplaintCategory {
    /** The agent does not answer or follow up. */
    NO_RESPONSE,
    /** The agent's behaviour. */
    CONDUCT,
    /** Fees or payments. */
    FEES,
    OTHER
}
