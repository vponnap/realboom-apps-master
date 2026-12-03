package com.railcab.wallet.application;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Input of the write use cases, already validated for shape by the web adapter. Amounts are exact {@link BigDecimal}s: the web
 * adapter parses the decimal strings of the contract (the JSON on the wire is unchanged) and the use cases turn them into
 * {@code Money}, which rejects more than two decimals.
 */
public final class WalletCommands {

    private WalletCommands() {
    }

    /** Agent loads credits from float into a customer. */
    public record AgentLoad(String customerUserId, BigDecimal amount, String appCode, String note, String fundingSource) {
    }

    /** Admin grants credits to a customer. */
    public record Grant(String userId, BigDecimal amount, String appCode, String reason) {
    }

    /** Admin tops up an agent's float. */
    public record FloatTopUp(String agentUserId, BigDecimal amount, String appCode, String reason) {
    }

    /** Admin sets an agent's credit limit. */
    public record CreditLimit(String agentUserId, BigDecimal creditLimit, String reason) {
    }

    /** Admin adjusts an account; CREDIT increases the holder's balance. */
    /** Accepts that cash a staff member held is lost. */
    public record WriteOff(String collectorUserId, BigDecimal amount, String appCode, String note) {
    }

    public record Adjustment(String accountId, String direction, BigDecimal amount, String appCode, String reason) {
    }

    /** Admin reverses a journal. */
    public record Reversal(String journalId, String reason) {
    }

    /** Admin freezes or unfreezes an account. */
    public record AccountStatusChange(String accountId, String status, String reason) {
    }

    /** Admin updates an app. */
    /** The organization confirms it received cash a staff member had collected. */
    public record SettleCash(String collectorUserId, String appCode, BigDecimal amount, String note) {
    }

    public record AppCreate(String appCode, String displayName, boolean enabled, boolean canIssue, boolean canConsume) {
    }

    public record AppUpdate(String displayName, boolean enabled, boolean canIssue, boolean canConsume, long version) {
    }

    /** Admin reassigns or ends an agent link. */
    public record LinkUpdate(String action, String newAgentUserId, String reason) {
    }

    /** App backend consumes credits. */
    public record Consume(String userId, String appCode, BigDecimal amount, String referenceType, String referenceId,
                          String description) {
    }

    /** App backend opens a hold. */
    public record OpenHold(String userId, String appCode, BigDecimal amount, String referenceType, String referenceId,
                           Integer ttlSeconds) {
    }

    /** App backend refunds (part of) a consume or capture. */
    public record Refund(String originalJournalId, BigDecimal amount, String reason) {
    }

    /** PaymentService records a verified purchase. */
    public record Purchase(String userId, String appCode, BigDecimal amount, String paymentId) {
    }

    /** App backend links a customer to an agent. */
    public record LinkCustomer(String customerUserId, String agentUserId, String appCode, String source) {
    }

    /** App backend reports a customer activation. */
    public record Activation(String customerUserId, String appCode, String referenceId) {
    }

    /** A manager shares credits from their wallet with people on their team. */
    public record TeamDistribution(String appCode, String note, java.util.List<TeamDistributionItem> items) {
    }

    /** One person on the team and the amount they receive. */
    public record TeamDistributionItem(String recipientUserId, BigDecimal amount) {
    }

    /** App backend records a fee a staff member collected offline, or the confirmation that it was received. */
    public record OfflineCash(String collectorUserId, String appCode, BigDecimal amount, String note, String referenceType,
                              String referenceId) {
    }

    /**
     * A finished ride paid from the rider's wallet. {@code payeeToEarnings} pays the driver into their DRIVER_EARNINGS (the payout
     * balance, dues recovered first) instead of their spendable wallet; the caller sets it (Rider_RideService's
     * {@code RIDE_DRIVER_EARNINGS_ENABLED}).
     */
    public record RideSettlement(String payerUserId, String payeeUserId, String appCode, BigDecimal amount, BigDecimal platformFee,
                                 String referenceType, String referenceId, String description, boolean payeeToEarnings) {

        /** Pays the driver into their spendable wallet, as before. */
        public RideSettlement(String payerUserId, String payeeUserId, String appCode, BigDecimal amount, BigDecimal platformFee,
                              String referenceType, String referenceId, String description) {
            this(payerUserId, payeeUserId, appCode, amount, platformFee, referenceType, referenceId, description, false);
        }
    }

    /** Another system carries a user's balance over: the amount, and where it came from (system and its own reference). */
    public record OpeningBalance(String userId, String appCode, BigDecimal amount, String sourceSystem, String sourceRef) {
    }

    /** A refund of a payment taken outside the wallet is credited to the wallet. */
    public record RefundCredit(String userId, String appCode, BigDecimal amount, String paymentId, String refundId) {
    }

    /**
     * One recipient's share of a franchise event. {@code party} (OWNER, AGENT, REFERRER ...) and the optional plan that
     * produced the share ({@code planId}, {@code planVersion}) are stored with the journal so the credit can be traced to the
     * franchise ledger entry (same event id, party and recipient).
     */
    public record FranchiseShare(String userId, String party, BigDecimal amount, String planId, Integer planVersion) {
        /** A share without plan details (callers that predate the traceability fields). */
        public FranchiseShare(String userId, String party, BigDecimal amount) {
            this(userId, party, amount, null, null);
        }
    }

    /**
     * The shares of one franchise business event, credited together. {@code eventId} is the franchise ledger's event id: one
     * credit per event in an organization.
     */
    public record FranchiseCommission(String appCode, String franchiseId, String eventId, java.util.List<FranchiseShare> shares) {
    }

    /**
     * An agent's share of their franchise's wallet allocation, credited when they join. {@code memberId} is the franchise
     * membership: one allocation per membership in an organization.
     */
    public record FranchiseAgentAllocation(String userId, String appCode, String franchiseId, String memberId, BigDecimal amount) {
    }

    public record ServiceGrant(String userId, String appCode, BigDecimal amount, String reason, String referenceType,
                               String referenceId) {
    }

    /**
     * A debit, credit or top-up of a partner float requested by another service. {@code referenceType} and {@code referenceId}
     * name what it is for (a sale, a fee, a franchise event) so the journal can be traced back to it.
     */
    public record PartnerFloatMove(String userId, String appCode, BigDecimal amount, String referenceType, String referenceId,
                                   String description) {
    }

    /** A settlement against a partner float; {@code direction} is the float's side: DEBIT draws it down, CREDIT builds it up. */
    public record PartnerFloatSettlement(String userId, String appCode, BigDecimal amount, String direction,
                                         String referenceType, String referenceId, String description) {
    }

    /** Admin sets (or clears, with a null threshold) the minimum-balance alert threshold of a partner float. */
    public record AlertThreshold(String userId, BigDecimal threshold, String reason) {
    }

    /** How a finished ride was paid, for its sale in the driver's earnings. */
    public enum RidePayment {
        /** The driver kept the fare in cash: the platform's fee is owed by them. */
        CASH,
        /** The fare was paid through the payment gateway: the driver's share is owed to them. */
        GATEWAY
    }

    /** A finished cash or gateway ride booked to the driver's earnings and dues, once per ride. */
    public record RideSale(String driverUserId, String appCode, String rideId, BigDecimal fare, BigDecimal platformFee, RidePayment payment) {
    }

    /** A driver payout sent to the bank (or returned by it), once per payout id. */
    public record DriverPayout(String driverUserId, String appCode, BigDecimal amount, String payoutId) {
    }

    /** How a sale was paid. */
    public enum SaleSource {
        /** From the payer's wallet ({@code payerUserId}). */
        WALLET,
        /** Through the payment gateway (Rider_PaymentService); the money is in the app's gateway clearing. */
        GATEWAY,
        /** In cash, kept by the provider: their own share stays with them, the rest is taken from their earnings, then owed. */
        CASH,
        /**
         * In cash to a staff member or agent and recorded in the system by hand (the matrimony success fee): the money is in the
         * app's SYS_OFFLINE_SALES account; {@code payerUserId} names who collected it.
         */
        OFFLINE,
        /**
         * From the payer's ride earnings (a driver's subscription, docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D6): the payer is the
         * driver ({@code payerUserId}); their DRIVER_EARNINGS pay first and what they do not cover is added to their DRIVER_DUES. The
         * money is already in hand, so the sale is never pending, and it is never refused for lack of money.
         */
        EARNINGS
    }

    /** A platform-funded credit to a driver's earnings (a subscription cashback), once per event id. */
    public record PromotionCredit(String driverUserId, String appCode, BigDecimal amount, String reference, String eventId) {
    }

    /** Who a share of a sale goes to (the franchise service's commission parties). */
    public enum SaleParty {
        PLATFORM, OWNER, AGENT, REFERRER, CUSTOMER_POOL, MEMBER_CASHBACK, PROVIDER, TAX
    }

    /**
     * What kind of party a share of a sale is booked to (sale request v2, docs/FRANCHISE_PLAN.md "Build contract"): it decides the
     * account. USER = a person's spendable wallet, AGENT = the agent's payable earnings, FRANCHISE = the franchise's payable
     * earnings, PROVIDER = the provider's earnings (dues recovered first), PLATFORM / TAX / CUSTOMER_POOL = the app's system accounts.
     */
    public enum SharePartyType {
        USER, AGENT, FRANCHISE, PROVIDER, PLATFORM, TAX, CUSTOMER_POOL
    }

    /**
     * One share of a sale. v1 shape: {@code party} (the commission role) and {@code userId}; v2 shape: {@code partyType} and
     * {@code partyId}, with {@code party} optional. A share with no party id is kept unassigned.
     */
    public record SaleShare(SaleParty party, SharePartyType partyType, String partyId, BigDecimal amount) {

        /** The v1 shape: a role and the person it belongs to (null when only the role is known). */
        public SaleShare(SaleParty party, String userId, BigDecimal amount) {
            this(party, null, userId, amount);
        }

        /** @return the party id (v1: the user id) */
        public String userId() {
            return partyId;
        }
    }

    /**
     * One sale of any request type with every party's share (one SALE journal). The shares add up to {@code gross}; a CASH sale
     * names the provider in its PROVIDER share.
     */
    public record Sale(String appCode, String requestType, String eventId, BigDecimal gross, SaleSource source, String payerUserId,
                       java.util.List<SaleShare> shares, String eventType, String channel) {

        /** A v1 sale, with no event type. */
        public Sale(String appCode, String requestType, String eventId, BigDecimal gross, SaleSource source, String payerUserId,
                    java.util.List<SaleShare> shares) {
            this(appCode, requestType, eventId, gross, source, payerUserId, shares, null, null);
        }

        /**
         * A sale without a collection channel. {@code channel} (CASH or UPI) says how a CASH sale reached the provider (paid to the
         * driver directly, docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D13); it is kept in the journal's metadata only.
         */
        public Sale(String appCode, String requestType, String eventId, BigDecimal gross, SaleSource source, String payerUserId,
                    java.util.List<SaleShare> shares, String eventType) {
            this(appCode, requestType, eventId, gross, source, payerUserId, shares, eventType, null);
        }
    }

    /**
     * All or part of a booked sale given back (one SALE_REFUND journal per {@code refundEventId}). {@code shares} are the parts each
     * party gives back and add up to {@code amount}.
     */
    public record SaleRefund(String appCode, String saleEventId, String refundEventId, BigDecimal amount,
                             java.util.List<SaleShare> shares) {
    }
}
