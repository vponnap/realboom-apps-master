package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * Settings of the franchise (broker-led) matrimony flow. The success fee is what the franchise ledger shares when both
 * families have confirmed a marriage; while it is zero nothing is booked (the amount is still to be decided by the business).
 */
@Data
@ConfigurationProperties(prefix = "app.franchise-matrimony")
public class FranchiseMatrimonyProperties {

    /** The success fee booked to the franchise ledger per confirmed marriage, GST-inclusive as the commission plan says. Zero books nothing. */
    private BigDecimal successFeeAmount = BigDecimal.ZERO;

    /**
     * When the two customers belong to different franchises, the percentage of the success fee booked to the second customer's franchise
     * (the first customer's franchise gets the rest). 0 to 100; the default splits it evenly. Ignored when only one franchise is involved.
     */
    private int successFeeSideBPercent = 50;

    /** Currency of {@link #successFeeAmount} (ISO code). */
    private String successFeeCurrency = "INR";

    /** Whether confirmed marriages whose booking failed are retried in the background. */
    private boolean retryEnabled = true;

    /** Pause between retry rounds, in milliseconds. */
    private long retryDelayMs = 300_000;

    /** Most proposals retried in one round. */
    private int retryBatchSize = 20;

    /**
     * Whether a proposal may only start while the organization's operating model (UAM) is FRANCHISE. Off by default: switch it on
     * once the franchise organizations are set to FRANCHISE, or every proposal would be refused.
     */
    private boolean operatingModelCheck = false;

    /**
     * Whether customers of FRANCHISE organizations (and franchise customers of HYBRID ones) act through their agent: no direct
     * interest, no chat, personal details locked. On by default: it only affects organizations whose operating model (UAM) is
     * FRANCHISE or HYBRID, so DIRECT (company-run) organizations behave as before. A customer's phone and email are never shown to
     * another customer in any case. Set {@code MATRIMONY_AGENT_LED_ENGAGEMENT_ENABLED=false} to switch it off.
     */
    private boolean agentLedEngagementEnabled = true;

    /** Hours the agents have to act on a customer's request before they are told it is overdue. Zero switches the check off. */
    private int firstResponseHours = 24;

    /** How many hours before a meeting the agents of both sides are reminded. */
    private int meetingReminderLeadHours = 24;

    /** Whether meeting reminders and overdue-request alerts run in the background. */
    private boolean remindersEnabled = true;

    /** Pause between reminder rounds, in milliseconds. */
    private long reminderDelayMs = 900_000;

    /** Most proposals handled in one reminder round. */
    private int reminderBatchSize = 50;

    /**
     * Whether a person who only works as an agent in their franchise (owns none) reaches only the customers they manage, and the
     * proposals of those customers, instead of every customer of the franchise. On by default; the franchise owner always keeps the whole
     * franchise. Needs the token's agent claim, so it applies after the person's next sign-in or token refresh.
     */
    private boolean agentScopingEnabled = true;

    /** How long an organization's operating model is kept before UAM is asked again, in seconds. */
    private long modelCacheSeconds = 60;

    /** Most organizations whose model is cached at once; the cache is emptied when it is reached. */
    private int modelCacheMaxEntries = 1000;
}
