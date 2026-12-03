package com.railcab.wallet.domain.model;

/** Where the credits of a lot came from. */
public enum LotSourceType {
    AGENT_LOAD,
    PURCHASE,
    ADMIN_GRANT,
    ADJUSTMENT,
    PROMO,
    /** Credits a team member received from their manager (a MEMBER_TRANSFER). */
    TRANSFER,
    /** A driver's share of a ride paid from the rider's wallet (a RIDE_SETTLEMENT). */
    RIDE_EARNING,
    /** A balance carried over from another system (an OPENING_BALANCE). */
    OPENING_BALANCE,
    /** A refund of a payment taken outside the wallet, credited to it (a REFUND_CREDIT). */
    REFUND_CREDIT,
    /** A franchise share credited to a person's wallet (a FRANCHISE_COMMISSION). */
    FRANCHISE_COMMISSION,
    /** An agent's share of their franchise's wallet allocation (a FRANCHISE_AGENT_ALLOCATION). */
    FRANCHISE_AGENT_ALLOCATION,
    /** A share of a sale credited to a person's wallet: owner, agent, referrer or customer cashback (a SALE). */
    SALE_SHARE
}
