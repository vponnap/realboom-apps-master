package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Posting matrimony sales to the Wallet-only ledger as SALE journals ({@code app.sales-journal.*}, docs/OPERATING_MODEL_DESIGN.md,
 * section 6). Off by default: while off nothing is recorded or posted, and the offline onboarding fee keeps its own
 * {@code OFFLINE_COLLECTION} journal exactly as before. On, gateway subscription and credit-pack purchases and new offline
 * onboarding-fee collections are posted through Rider_FranchiseService, which books one SALE journal in Rider_WalletService.
 * Needs {@code FRANCHISE_SALESJOURNAL_ENABLED} in the franchise service (Wallet first, then the franchise service, then this switch).
 */
@Data
@ConfigurationProperties(prefix = "app.sales-journal")
public class MatrimonySalesJournalProperties {

    /** The switch ({@code MATRIMONY_SALES_JOURNAL_ENABLED}). Off by default. */
    private boolean enabled = false;

    /**
     * Posts the agent's activation commission as a franchise commission plan event ({@code MATRIMONY_ACTIVATION}) when an
     * agent-added customer is activated ({@code MATRIMONY_ACTIVATION_COMMISSION_ENABLED}). Off by default, and only active while
     * {@link #enabled} is on too: it needs the organization's activation commission plan first (see
     * docs/OPERATING_MODEL_DESIGN.md, section 6). The Wallet no longer pays this commission.
     */
    private boolean activationCommissionEnabled = false;

    /**
     * The vertical the activation event is posted under (and the commission plan is looked up by). Blank: the application code
     * plus {@code _ACTIVATION}.
     */
    private String activationVertical = "";

    /**
     * Names the buyer on each sale posting ({@code customerUserId}), so the franchise service books the plan's AGENT and REFERRER
     * shares to whoever brought the customer in (docs/FRANCHISE_PLAN.md, step 6). On by default
     * ({@code MATRIMONY_SALES_SEND_CUSTOMER}); switch it off while the matrimony commission plan still has an AGENT or REFERRER line
     * that the Wallet activation commission or referral reward already pays, or that agent would be paid twice.
     */
    private boolean sendCustomer = true;

    /** Pause between two runs of the background posting, in milliseconds. */
    private long pollMs = 60_000;

    /** Most sales one run posts. */
    private int batchSize = 50;

    /** First wait after a failed posting; doubles per failure up to {@link #retryMax}. */
    private Duration retryBase = Duration.ofMinutes(5);

    /** Longest wait between two tries of one sale. */
    private Duration retryMax = Duration.ofHours(6);
}
