package com.railcab.wallet.domain.model;

/** Business transaction types (design section 6). */
public enum JournalType {
    AGENT_LOAD(true, true),
    ADMIN_GRANT(true, true),
    PURCHASE(true, true),
    CONSUME(true, true),
    HOLD(true, false),
    HOLD_CAPTURE(false, false),
    HOLD_RELEASE(false, false),
    REFUND(false, false),
    AGENT_FLOAT_TOPUP(true, true),
    AGENT_COMMISSION(false, true),
    ADJUSTMENT(false, true),
    REVERSAL(false, false),
    /** Fee collected offline by a staff member: Dr COLLECTOR_CASH / Cr SYS_APP_REVENUE. */
    OFFLINE_COLLECTION(true, true),
    /** Collected cash confirmed as received by the organization: Dr SYS_CASH_RECEIVED / Cr COLLECTOR_CASH. */
    OFFLINE_SETTLEMENT(false, true),
    /** A manager shares credits from their own wallet with people on their team: Dr sender wallet / Cr each recipient wallet. */
    MEMBER_TRANSFER(true, true),
    /** Cash a staff member held is accepted as lost: Dr SYS_WRITE_OFF / Cr COLLECTOR_CASH. Final: it cannot be reversed. */
    WRITE_OFF(false, false),
    /** A finished ride paid from the wallet: Dr rider wallet / Cr driver wallet (fare minus fee) / Cr SYS_APP_REVENUE (fee). */
    RIDE_SETTLEMENT(true, true),
    /**
     * A balance carried over from another system: Dr SYS_OPENING_BALANCE / Cr CUSTOMER_WALLET, new lot. Posts to a
     * frozen account too (the money is already owed); reversible by an admin like other credits.
     */
    OPENING_BALANCE(false, true),
    /**
     * A refund of a payment taken outside the wallet, credited to the wallet: Dr SYS_REFUND_CLEARING / Cr
     * CUSTOMER_WALLET, new lot. Completes an earlier action, so it posts to a frozen account too.
     */
    REFUND_CREDIT(false, true),
    /**
     * The shares of one franchise business event (owner, agent, referrer ...) credited to the people they belong to:
     * Dr SYS_COMMISSION_EXPENSE / Cr each recipient's CUSTOMER_WALLET, a new lot each. The platform's own share and the tax
     * stay in the app's revenue and are not moved. Posts to a frozen account too (the money is already earned); reversible.
     */
    FRANCHISE_COMMISSION(false, true),
    /**
     * The share of a franchise's wallet allocation (2 x its fee, split equally over its agent places) credited to an agent's
     * central wallet when they join the franchise: Dr SYS_FRANCHISE_ALLOCATION / Cr CUSTOMER_WALLET, new lot. One per agent
     * membership. Posts to a frozen account too (the allocation is already owed); reversible by an admin.
     */
    FRANCHISE_AGENT_ALLOCATION(false, true),
    /**
     * A sale or fee charged to a partner's or franchise agent's prepaid float: Dr AGENT_FLOAT / Cr SYS_APP_REVENUE. Refused with
     * FLOAT_LIMIT_EXCEEDED when it would take the balance below minus the credit limit; blocked on a frozen or closed float.
     */
    PARTNER_FLOAT_DEBIT(true, true),
    /** A fee or sale given back to a partner float: Dr SYS_APP_REVENUE / Cr AGENT_FLOAT. Blocked on a frozen or closed float. */
    PARTNER_FLOAT_CREDIT(true, true),
    /**
     * A settlement between the platform and a partner float. Debit: Dr AGENT_FLOAT / Cr SYS_PURCHASE_CLEARING (the partner
     * settles up); credit: Dr SYS_PURCHASE_CLEARING / Cr AGENT_FLOAT (the platform pays the partner). The debit side obeys the credit limit.
     */
    PARTNER_FLOAT_SETTLEMENT(true, true),
    /**
     * A finished cash ride: the driver kept the whole fare, so the platform's fee is taken from the driver's earnings and what
     * they do not cover becomes dues: Dr DRIVER_EARNINGS (up to its balance) / Dr DRIVER_DUES (the rest) / Cr SYS_APP_REVENUE.
     * The money is already earned, so it posts to a frozen account too; reversible by an admin.
     */
    RIDE_CASH_SALE(false, true),
    /**
     * A finished ride paid through the gateway: Dr SYS_GATEWAY_CLEARING (the fare) / Cr SYS_APP_REVENUE (the fee) / Cr DRIVER_DUES
     * (what the driver owes, up to their share) / Cr DRIVER_EARNINGS (the rest of the share). Posts to a frozen account too.
     */
    RIDE_GATEWAY_SALE(false, true),
    /**
     * A driver payout sent to the bank: Dr DRIVER_EARNINGS / Cr SYS_PAYOUT_CLEARING. Refused when it is more than the earnings;
     * blocked on a frozen account. Not reversed: a payout the bank returns is a {@link #DRIVER_PAYOUT_RETURN}.
     */
    DRIVER_PAYOUT(true, false),
    /** A payout the bank returned: Dr SYS_PAYOUT_CLEARING / Cr DRIVER_EARNINGS. Completes an earlier action, so it posts to a frozen account. */
    DRIVER_PAYOUT_RETURN(false, false),
    /**
     * One sale of any request type (a ride, a matrimony fee, a driver subscription, a food order) with every party's share in one
     * journal (docs/OPERATING_MODEL_DESIGN.md, section 6): Dr the payment source (payer wallet, gateway clearing, or for cash the
     * provider's earnings then dues) / through SYS_SALES / Cr revenue, tax payable, customer pool, each person's wallet, the
     * provider's earnings. A frozen payer is refused by the posting itself; the parties are credited even when frozen. Reversible.
     */
    SALE(false, true),
    /**
     * All or part of a SALE given back after the buyer was refunded (docs/OPERATING_MODEL_DESIGN.md, section 6): the caller names
     * each party's part (the franchise service shares the refund in proportion), and the sale's lines run the other way: Dr each
     * party's account (a person's SALE_SHARE lot is reduced) / through SYS_SALES / Cr the sale's source (gateway clearing, offline
     * sales cash, or the payer's wallet as a new lot). Never more than the sale or any one share; a CASH sale is not refunded here.
     * Posts to frozen accounts too (it completes an earlier sale). Not reversed: a mistaken refund is corrected by an adjustment.
     */
    SALE_REFUND(false, false),
    /**
     * Cash an agent collected for sales (OFFLINE SALEs) handed over to the organization: Dr SYS_CASH_RECEIVED / Cr SYS_OFFLINE_SALES.
     * Never more than the offline sales cash still held. Not reversed: a mistaken handover is corrected by an adjustment.
     */
    OFFLINE_SALE_HANDOVER(false, false),
    /**
     * The one-time move of a driver's unspent wallet-ride earnings (RIDE_EARNING lots) from the spendable wallet into their payout
     * balance, before payouts come from Wallet: Dr CUSTOMER_WALLET / Cr DRIVER_DUES (recovered first) / Cr DRIVER_EARNINGS.
     * Posts to a frozen account too (the money is the driver's either way). Not reversed.
     */
    DRIVER_EARNINGS_TRANSFER(false, false),
    /**
     * A PENDING sale's money arrived (gateway capture, cash handed over): every earnings share the sale parked in a pending twin
     * moves to its payable account: Dr each *_PENDING / Cr its twin (a person's wallet share as a new SALE_SHARE lot, a provider's
     * share recovering dues first). Completes an earlier sale, so it posts to frozen accounts too. Not reversed: a settled sale is
     * corrected by a SALE_REFUND.
     */
    SALE_SETTLEMENT(false, false),
    /**
     * An approved agent or franchise payout sent to the bank: Dr AGENT_EARNINGS or FRANCHISE_EARNINGS / Cr SYS_PAYOUT_CLEARING.
     * Never more than the settled earnings; blocked on a frozen account. Not reversed: a returned payout is an
     * {@link #EARNINGS_PAYOUT_RETURN}.
     */
    EARNINGS_PAYOUT(true, false),
    /** A payout the bank returned: Dr SYS_PAYOUT_CLEARING / Cr the earnings account. Completes an earlier action. */
    EARNINGS_PAYOUT_RETURN(false, false),
    /**
     * A credit the platform pays for a promotion (a driver subscription's next-day cashback, reference DRIVER_SUBSCRIPTION_CASHBACK):
     * Dr SYS_PROMOTION_EXPENSE[app] / Cr DRIVER_DUES (what the driver owes, recovered first) / Cr DRIVER_EARNINGS (the rest). Once per
     * event id. Posts to a frozen account too (the money is owed to the driver); reversible by an admin.
     */
    PROMOTION_CREDIT(false, true);

    private final boolean blockedWhenFrozen;
    private final boolean reversible;

    JournalType(boolean blockedWhenFrozen, boolean reversible) {
        this.blockedWhenFrozen = blockedWhenFrozen;
        this.reversible = reversible;
    }

    /** @return true for the journals of the partner float (sale/fee debit, credit, settlement), which refuse with FLOAT_LIMIT_EXCEEDED */
    public boolean partnerFloat() {
        return this == PARTNER_FLOAT_DEBIT || this == PARTNER_FLOAT_CREDIT || this == PARTNER_FLOAT_SETTLEMENT;
    }

    /**
     * @return true when this journal may not touch a FROZEN customer or agent account. Completions of earlier
     *         actions (capture, release, refund, reversal), commission and admin adjustments still post.
     */
    public boolean blockedWhenFrozen() {
        return blockedWhenFrozen;
    }

    /**
     * @return true when an admin may reverse a journal of this type. Hold journals are closed by capture/release
     *         and refunds instead; refunds and reversals themselves are never reversed.
     */
    public boolean reversible() {
        return reversible;
    }
}
