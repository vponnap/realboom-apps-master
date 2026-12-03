package com.railcab.franchise.domain.commission;

import java.math.BigDecimal;
import java.util.List;

/**
 * Port to Rider_WalletService, the only writer of balances. The franchise ledger decides who earns what; this credits those
 * shares to the people's wallets. Idempotent on the event id: repeating a call credits nothing twice.
 */
public interface WalletPosting {

    /**
     * One person's share of an event. {@code planId} and {@code planVersion} name the plan that produced it; the wallet keeps
     * them with the credit so a statement line can be traced back to this ledger entry (event id, party, person). {@code currency} is
     * the ISO 4217 currency of the amount (the ledger entry's); null means the deployment currency.
     */
    record Share(String userId, CommissionParty party, BigDecimal amount, String planId, Integer planVersion, String currency) {
        /** A share whose currency is the deployment's. */
        public Share(String userId, CommissionParty party, BigDecimal amount, String planId, Integer planVersion) {
            this(userId, party, amount, planId, planVersion, null);
        }

        /** A share without plan details. */
        public Share(String userId, CommissionParty party, BigDecimal amount) {
            this(userId, party, amount, null, null, null);
        }
    }

    /**
     * Credits the shares in one journal.
     *
     * @param appCode the application the event belongs to (the wallet's app)
     * @param eventId the franchise ledger's event id; the wallet credits one journal per event
     */
    void creditShares(String tenantId, String appCode, String franchiseId, String eventId, List<Share> shares);

    /**
     * Credits a new agent's share of their franchise's wallet allocation to their central wallet (FRANCHISE_AGENT_ALLOCATION).
     * Idempotent on the membership: repeating it for the same membership credits nothing twice.
     *
     * @param appCode the application the agent joined for (the app whose franchise funds it)
     */
    void creditAgentAllocation(String tenantId, String appCode, String franchiseId, String memberId, String agentUserId, BigDecimal amount);

    /** As {@link #creditAgentAllocation(String, String, String, String, String, BigDecimal)}, the amount in {@code currency}. */
    default void creditAgentAllocation(String tenantId, String appCode, String franchiseId, String memberId, String agentUserId, BigDecimal amount,
                                       String currency) {
        creditAgentAllocation(tenantId, appCode, franchiseId, memberId, agentUserId, amount);
    }

    /** How a sale was paid: from the payer's wallet, through the payment gateway, or in cash kept by the provider. */
    enum SaleSource {
        WALLET, GATEWAY, CASH,
        /** In cash to a staff member or agent and recorded by hand (the matrimony success fee); the payer is who collected it. */
        OFFLINE,
        /**
         * From the payer's ride earnings (a driver's subscription): Wallet debits their DRIVER_EARNINGS and books what those do not
         * cover as DRIVER_DUES; never pending, never refused for lack of money.
         */
        EARNINGS
    }

    /**
     * The kind of party a share is booked to (Wallet sale request v2, docs/WALLET_API_CONTRACT.md "Sales"): it decides the Wallet
     * account. USER: the person's spendable wallet; AGENT: the agent's payable earnings; FRANCHISE: the franchise's payable earnings
     * (owner = the franchise id); PROVIDER: the provider's earnings; the system types name nobody.
     */
    enum PartyType { USER, AGENT, FRANCHISE, PROVIDER, PLATFORM, TAX, CUSTOMER_POOL }

    /**
     * One share of a sale. {@code userId} is the party's id (a person's user id, an agent's user id or, for a FRANCHISE share, the
     * franchise id); null when the share is booked to a role and not to anyone known. {@code partyType} null means the v1 shape
     * (the wallet derives the account from the role).
     */
    record SaleShare(CommissionParty party, String userId, BigDecimal amount, PartyType partyType) {
        /** A v1 share (no party type): read back from Wallet, or written by an older caller. */
        public SaleShare(CommissionParty party, String userId, BigDecimal amount) {
            this(party, userId, amount, null);
        }
    }

    /**
     * One sale with every party's share, booked as one SALE journal (docs/OPERATING_MODEL_DESIGN.md, section 6). The shares add up
     * to {@code gross}; {@code payerUserId} is required for a WALLET sale. {@code currency} is the currency of every amount of the sale
     * (null: the deployment currency).
     */
    record Sale(String appCode, String requestType, String eventId, BigDecimal gross, SaleSource source, String payerUserId,
                List<SaleShare> shares, String currency, String channel) {
        /** A sale whose currency is the deployment's. */
        public Sale(String appCode, String requestType, String eventId, BigDecimal gross, SaleSource source, String payerUserId,
                    List<SaleShare> shares) {
            this(appCode, requestType, eventId, gross, source, payerUserId, shares, null, null);
        }

        /**
         * A sale without a collection channel. {@code channel} (CASH or UPI) says how a CASH sale reached the provider; the wallet
         * keeps it in the SALE journal's metadata (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D13).
         */
        public Sale(String appCode, String requestType, String eventId, BigDecimal gross, SaleSource source, String payerUserId,
                    List<SaleShare> shares, String currency) {
            this(appCode, requestType, eventId, gross, source, payerUserId, shares, currency, null);
        }
    }

    /**
     * Books the sale in one journal. Idempotent on the event id: repeating it books nothing twice.
     *
     * @throws SaleRefusedException when the wallet refuses for good (the payer cannot pay, or their wallet is frozen)
     */
    default void bookSale(String tenantId, Sale sale) {
        throw new UnsupportedOperationException("This wallet cannot book sales");
    }

    /**
     * All or part of a booked sale given back after a refund: each party's part (positive amounts adding up to {@code amount}), in
     * {@code currency} (null: the deployment currency). Booked once per {@code refundEventId}.
     */
    record SaleRefund(String appCode, String saleEventId, String refundEventId, BigDecimal amount, List<SaleShare> shares,
                      String currency) {
    }

    /**
     * Gives the parts back in one SALE_REFUND journal. Idempotent on the refund event id: repeating it books nothing twice.
     *
     * @throws SaleRefusedException when the wallet refuses for good (a person already spent their share)
     */
    default void refundSale(String tenantId, SaleRefund refund) {
        throw new UnsupportedOperationException("This wallet cannot refund sales");
    }

    /** A sale as Wallet booked it: its request type, POSTED or REVERSED, gross and shares. */
    record BookedSale(String eventId, String requestType, String status, BigDecimal gross, List<SaleShare> shares) {
    }

    /** The sales Wallet booked for these event ids (at most 100); events it did not book are absent. */
    default List<BookedSale> bookedSales(String tenantId, List<String> eventIds) {
        throw new UnsupportedOperationException("This wallet cannot read sales back");
    }
}
