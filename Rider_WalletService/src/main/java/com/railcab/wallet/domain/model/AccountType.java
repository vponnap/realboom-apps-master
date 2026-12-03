package com.railcab.wallet.domain.model;

/**
 * Chart of accounts (design section 4). The normal side is the side that increases the balance; customer and
 * agent balances are platform liabilities (normal side CREDIT).
 */
public enum AccountType {
    CUSTOMER_WALLET(OwnerType.CUSTOMER, Direction.CREDIT, false, "CW"),
    CUSTOMER_HELD(OwnerType.CUSTOMER, Direction.CREDIT, false, "CH"),
    AGENT_FLOAT(OwnerType.AGENT, Direction.CREDIT, false, "AF"),
    AGENT_EARNINGS(OwnerType.AGENT, Direction.CREDIT, false, "AE"),
    SYS_ISSUANCE(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-ISS"),
    SYS_PURCHASE_CLEARING(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-PUR"),
    SYS_APP_REVENUE(OwnerType.SYSTEM, Direction.CREDIT, true, "SYS-REV"),
    SYS_COMMISSION_EXPENSE(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-COM"),
    SYS_EXPIRED(OwnerType.SYSTEM, Direction.CREDIT, true, "SYS-EXP"),
    SYS_ADJUSTMENT(OwnerType.SYSTEM, Direction.DEBIT, false, "SYS-ADJ"),
    /** Cash a staff member has collected offline and not yet handed over (an asset: it grows on the debit side). */
    COLLECTOR_CASH(OwnerType.AGENT, Direction.DEBIT, false, "CC"),
    /** Cash the organization has confirmed it received from collectors, per app. */
    SYS_CASH_RECEIVED(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-CSH"),
    /** Cash a staff member held that the organization has accepted as lost (an expense: it grows on the debit side). */
    SYS_WRITE_OFF(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-WO"),
    /**
     * Balances carried over from another system (an OPENING_BALANCE journal debits it, so its balance is the total moved
     * in). It is a clearing account: it is expected to match the old system's liability, and nothing else posts to it.
     */
    SYS_OPENING_BALANCE(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-OPN"),
    /**
     * Money returned to a customer's wallet for a payment taken outside the wallet (a gateway or booking refund
     * credited to the wallet). A REFUND_CREDIT journal debits it; kept apart from SYS_PURCHASE_CLEARING so purchases
     * and refunds can be told apart in reports.
     */
    SYS_REFUND_CLEARING(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-RFC"),
    /**
     * What franchises' wallet allocations have credited to their agents (a FRANCHISE_AGENT_ALLOCATION journal debits it), per
     * app; kept apart from issuance and commission so the allocations funded by franchise fees can be reported on their own.
     */
    SYS_FRANCHISE_ALLOCATION(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-FAL"),
    /**
     * What a driver has earned from rides and not been paid out yet (docs/OPERATING_MODEL_DESIGN.md, section 6): the one balance
     * driver payouts are made from. Not spendable credits, so it has no lots. Never below zero.
     */
    DRIVER_EARNINGS(OwnerType.CUSTOMER, Direction.CREDIT, false, "DE"),
    /**
     * Platform fees a driver owes for cash rides (they kept the whole fare). Recovered from their next earnings before anything
     * else, so a driver with dues has no earnings left. An asset of the platform: it grows on the debit side, never below zero.
     */
    DRIVER_DUES(OwnerType.CUSTOMER, Direction.DEBIT, false, "DD"),
    /** Ride fares received through the payment gateway (Rider_PaymentService), per app, before they are paid out to drivers. */
    SYS_GATEWAY_CLEARING(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-GWC"),
    /** Driver payouts sent to the bank, per app; a returned payout comes back out of it. */
    SYS_PAYOUT_CLEARING(OwnerType.SYSTEM, Direction.CREDIT, true, "SYS-PAY"),
    /**
     * Every sale of the app passes through it (a SALE journal credits it the gross and debits it the same, out to the parties), so
     * its entries are the app's sales turnover, each tagged with its request type. Its balance is always zero.
     */
    SYS_SALES(OwnerType.SYSTEM, Direction.CREDIT, true, "SYS-SAL"),
    /** The tax (GST) part of the app's sales, owed to the government. */
    SYS_TAX_PAYABLE(OwnerType.SYSTEM, Direction.CREDIT, true, "SYS-TAX"),
    /** The customer pool share of the app's sales, kept for customer rewards that are not yet given to anyone. */
    SYS_CUSTOMER_POOL(OwnerType.SYSTEM, Direction.CREDIT, true, "SYS-CPL"),
    /** Shares of a sale booked to a role and not to a person (an owner, agent or referrer not known), kept until assigned. */
    SYS_UNASSIGNED_SHARES(OwnerType.SYSTEM, Direction.CREDIT, true, "SYS-UNA"),
    /**
     * Sales paid in cash to a staff member or agent and recorded by hand (an OFFLINE SALE debits it), per app: its balance is the
     * cash collected for sales that the organization still has to receive from them. Kept apart from COLLECTOR_CASH (fees a
     * collector records for themselves) so sales can be reconciled on their own.
     */
    SYS_OFFLINE_SALES(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-OFS"),
    /**
     * What a franchise has earned from sales (its OWNER share, {@code partyType=FRANCHISE}) and not been paid out yet: payable to
     * the franchise, not spendable credits, so it has no lots. Created on the first posting, one per franchise per organization.
     * Never below zero; payouts draw only this settled balance.
     */
    FRANCHISE_EARNINGS(OwnerType.FRANCHISE, Direction.CREDIT, false, "FE"),
    /**
     * Earnings shares of a sale whose money has not arrived yet (gateway not captured, cash not handed over): one pending twin per
     * payable account type. A SALE_SETTLEMENT journal moves them to the twin ({@link #settlesTo()}); a cancelled sale takes them
     * back. Never below zero and never paid out or spent.
     */
    CUSTOMER_WALLET_PENDING(OwnerType.CUSTOMER, Direction.CREDIT, false, "CWP"),
    /** Pending twin of {@link #AGENT_EARNINGS}. */
    AGENT_EARNINGS_PENDING(OwnerType.AGENT, Direction.CREDIT, false, "AEP"),
    /** Pending twin of {@link #FRANCHISE_EARNINGS}. */
    FRANCHISE_EARNINGS_PENDING(OwnerType.FRANCHISE, Direction.CREDIT, false, "FEP"),
    /** Pending twin of {@link #DRIVER_EARNINGS}: a provider's share of a gateway sale; dues are recovered when it settles. */
    DRIVER_EARNINGS_PENDING(OwnerType.CUSTOMER, Direction.CREDIT, false, "DEP"),
    /**
     * What the platform has paid for promotions (a PROMOTION_CREDIT journal debits it), per app: the drivers' subscription cashback.
     * An expense: it grows on the debit side; kept apart from commission so promotions can be reported on their own.
     */
    SYS_PROMOTION_EXPENSE(OwnerType.SYSTEM, Direction.DEBIT, true, "SYS-PRM");

    private final OwnerType ownerType;
    private final Direction normalSide;
    private final boolean perApp;
    private final String accountNoPrefix;

    AccountType(OwnerType ownerType, Direction normalSide, boolean perApp, String accountNoPrefix) {
        this.ownerType = ownerType;
        this.normalSide = normalSide;
        this.perApp = perApp;
        this.accountNoPrefix = accountNoPrefix;
    }

    /** @return the owner type every account of this type has */
    public OwnerType ownerType() {
        return ownerType;
    }

    /** @return the side that increases the balance */
    public Direction normalSide() {
        return normalSide;
    }

    /** @return true when one account exists per app (system accounts only) */
    public boolean perApp() {
        return perApp;
    }

    /** @return the prefix of the human-readable account number */
    public String accountNoPrefix() {
        return accountNoPrefix;
    }

    /** @return true for the pending twins, which hold earnings until their sale settles */
    public boolean pending() {
        return settlesTo() != null;
    }

    /** @return the payable account type a pending twin settles into, or null for every other type */
    public AccountType settlesTo() {
        return switch (this) {
            case CUSTOMER_WALLET_PENDING -> CUSTOMER_WALLET;
            case AGENT_EARNINGS_PENDING -> AGENT_EARNINGS;
            case FRANCHISE_EARNINGS_PENDING -> FRANCHISE_EARNINGS;
            case DRIVER_EARNINGS_PENDING -> DRIVER_EARNINGS;
            default -> null;
        };
    }

    /** @return the pending twin of a payable account type, or null when it has none */
    public AccountType pendingTwin() {
        for (AccountType type : values()) {
            if (type.settlesTo() == this) {
                return type;
            }
        }
        return null;
    }
}
