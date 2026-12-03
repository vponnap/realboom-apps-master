package com.railcab.wallet.application.statement;

import com.railcab.wallet.domain.model.StatementCategory;

import java.util.Map;

/** Fixed values of the statements: account selectors, labels and the default page (the currency is the ledger setting). */
public final class StatementConstants {

    private StatementConstants() {
    }

    /** Selector of a person's wallet (the default). */
    public static final String ACCOUNT_WALLET = "WALLET";
    /** Selector of the amount held for a pending action. */
    public static final String ACCOUNT_HELD = "HELD";
    /** Selector of an agent's float. */
    public static final String ACCOUNT_FLOAT = "FLOAT";
    /** Selector of an agent's earnings. */
    public static final String ACCOUNT_EARNINGS = "EARNINGS";
    /** Lines per page when the caller does not say. */
    public static final int DEFAULT_PAGE_SIZE = 50;
    /** Audit action recorded when a statement is exported. */
    public static final String ADMIN_ACTION_EXPORT = "STATEMENT_EXPORT";
    /** Target type of the export audit event. */
    public static final String TARGET_TYPE_ACCOUNT = "ACCOUNT";
    /** Description of a line whose journal has none and whose category has no label of its own. */
    public static final String FALLBACK_DESCRIPTION = "Wallet movement";
    /** Prefix of the description of a franchise commission line; the party and the event follow. */
    public static final String FRANCHISE_LINE_PREFIX = "Franchise commission";

    /** English label of each category, used for a line without a description and in the PDF summary. */
    public static final Map<StatementCategory, String> CATEGORY_LABELS = Map.ofEntries(
            Map.entry(StatementCategory.TOP_UP, "Top-up"),
            Map.entry(StatementCategory.ADMIN_GRANT, "Grant by admin"),
            Map.entry(StatementCategory.SPEND, "Spent"),
            Map.entry(StatementCategory.HOLD, "Held"),
            Map.entry(StatementCategory.REFUND, "Refund"),
            Map.entry(StatementCategory.COMMISSION, "Commission"),
            Map.entry(StatementCategory.FRANCHISE_COMMISSION, "Franchise commission"),
            Map.entry(StatementCategory.FRANCHISE_ALLOCATION, "Franchise agent allocation"),
            Map.entry(StatementCategory.PARTNER_FLOAT_DEBIT, "Float charge"),
            Map.entry(StatementCategory.PARTNER_FLOAT_CREDIT, "Float credit"),
            Map.entry(StatementCategory.PARTNER_FLOAT_SETTLEMENT, "Float settlement"),
            Map.entry(StatementCategory.TRANSFER, "Transfer"),
            Map.entry(StatementCategory.RIDE, "Ride"),
            Map.entry(StatementCategory.DRIVER_PAYOUT, "Driver payout"),
            Map.entry(StatementCategory.EARNINGS_PAYOUT, "Earnings payout"),
            Map.entry(StatementCategory.SALE, "Sale"),
            Map.entry(StatementCategory.OFFLINE_CASH, "Offline cash"),
            Map.entry(StatementCategory.ADJUSTMENT, "Adjustment"),
            Map.entry(StatementCategory.REVERSAL, "Reversal"),
            Map.entry(StatementCategory.OPENING_BALANCE, "Opening balance"),
            Map.entry(StatementCategory.PROMOTION, "Promotion"),
            Map.entry(StatementCategory.OTHER, "Other"));
}
