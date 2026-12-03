package com.railcab.wallet.domain.model;

/**
 * The plain-language group a statement line belongs to. This is the ONE place that maps a {@link JournalType} to a
 * category; the switch has no default branch, so a new journal type does not compile until it is classified here.
 */
public enum StatementCategory {
    /** Credits that arrive in a wallet or float: agent loads, purchases, float top-ups. */
    TOP_UP,
    /** Credits an administrator grants. */
    ADMIN_GRANT,
    /** Credits used (consumption, hold capture). */
    SPEND,
    /** Credits reserved for a pending action, or given back when it is released. */
    HOLD,
    /** Money or credits given back (refunds, refund credits). */
    REFUND,
    /** Agent commission. */
    COMMISSION,
    /** Franchise commission credited to an owner, agent, referrer or member. */
    FRANCHISE_COMMISSION,
    /** An agent's share of their franchise's wallet allocation, credited when they joined. */
    FRANCHISE_ALLOCATION,
    /** A sale or fee charged to a partner or franchise agent float. */
    PARTNER_FLOAT_DEBIT,
    /** A fee or sale given back to a partner or franchise agent float. */
    PARTNER_FLOAT_CREDIT,
    /** A settlement between the platform and a partner or franchise agent float. */
    PARTNER_FLOAT_SETTLEMENT,
    /** Credits shared between members of a team. */
    TRANSFER,
    /** A ride paid or earned. */
    RIDE,
    /** A sale with its shares: what the payer paid, and each share credited to someone. */
    SALE,
    /** Driver earnings sent to the bank, or returned by it. */
    DRIVER_PAYOUT,
    /** Cash collected or handed over offline, and write-offs of it. */
    OFFLINE_CASH,
    /** A manual correction. */
    ADJUSTMENT,
    /** The undoing of an earlier journal. */
    REVERSAL,
    /** A balance carried over from another system. */
    OPENING_BALANCE,
    /** An agent's or franchise's earnings paid out to the bank, or returned by it. */
    EARNINGS_PAYOUT,
    /** A credit the platform paid for a promotion (a driver subscription cashback). */
    PROMOTION,
    /** Anything not classified above. */
    OTHER;

    /**
     * @param type journal type
     * @return the category of its lines
     */
    public static StatementCategory of(JournalType type) {
        return switch (type) {
            case AGENT_LOAD, PURCHASE, AGENT_FLOAT_TOPUP -> TOP_UP;
            case ADMIN_GRANT -> ADMIN_GRANT;
            case CONSUME, HOLD_CAPTURE -> SPEND;
            case HOLD, HOLD_RELEASE -> HOLD;
            case REFUND, REFUND_CREDIT -> REFUND;
            case AGENT_COMMISSION -> COMMISSION;
            case FRANCHISE_COMMISSION -> FRANCHISE_COMMISSION;
            case FRANCHISE_AGENT_ALLOCATION -> FRANCHISE_ALLOCATION;
            case PARTNER_FLOAT_DEBIT -> PARTNER_FLOAT_DEBIT;
            case PARTNER_FLOAT_CREDIT -> PARTNER_FLOAT_CREDIT;
            case PARTNER_FLOAT_SETTLEMENT -> PARTNER_FLOAT_SETTLEMENT;
            case MEMBER_TRANSFER -> TRANSFER;
            case RIDE_SETTLEMENT, RIDE_CASH_SALE, RIDE_GATEWAY_SALE -> RIDE;
            case SALE, SALE_REFUND, SALE_SETTLEMENT -> SALE;
            case EARNINGS_PAYOUT, EARNINGS_PAYOUT_RETURN -> EARNINGS_PAYOUT;
            case DRIVER_PAYOUT, DRIVER_PAYOUT_RETURN, DRIVER_EARNINGS_TRANSFER -> DRIVER_PAYOUT;
            case OFFLINE_COLLECTION, OFFLINE_SETTLEMENT, WRITE_OFF, OFFLINE_SALE_HANDOVER -> OFFLINE_CASH;
            case ADJUSTMENT -> ADJUSTMENT;
            case REVERSAL -> REVERSAL;
            case OPENING_BALANCE -> OPENING_BALANCE;
            case PROMOTION_CREDIT -> PROMOTION;
        };
    }

    /**
     * @param journalType stored journal type text
     * @return the category, or {@link #OTHER} for a type this build does not know (old data, newer writer)
     */
    public static StatementCategory ofName(String journalType) {
        try {
            return of(JournalType.valueOf(journalType));
        } catch (IllegalArgumentException | NullPointerException e) {
            return OTHER;
        }
    }
}
