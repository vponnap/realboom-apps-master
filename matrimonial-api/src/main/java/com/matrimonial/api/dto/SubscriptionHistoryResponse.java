package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * One purchase-or-renewal of a plan with what the member used during it. The member sees their own rows; Ops sees every member of
 * the organization (then {@link #profileId}, {@link #memberName} and {@link #memberEmail} say whose).
 */
@Data
@Builder
public class SubscriptionHistoryResponse {
    private String id;
    private String planId;
    private String planName;
    private String tier;
    private Instant startedAt;
    private Instant expiresAt;
    /** ACTIVE only while the plan is running; an ACTIVE row whose end has passed is reported as EXPIRED. */
    private DomainEnums.SubscriptionStatus status;
    /** True for the plan the member is on right now. */
    private boolean current;
    /** Amount {code, value} (the currency is inside; the separate currency field is gone). */
    private Money amount;
    private String paymentTransactionId;
    /** Contacts revealed while this plan ran. */
    private long contactViewsUsed;
    /** Contacts the plan includes: -1 unlimited, 0 none, n a cap. */
    private int contactViewsIncluded;
    /** Interests sent while this plan ran. */
    private long interestsSent;
    /** Messages sent while this plan ran. */
    private long messagesSent;
    /** Members who looked at the profile while this plan ran (each member counted at their latest look). */
    private long profileViewsReceived;
    /** Profiles saved to favourites while this plan ran (and still saved). */
    private long profilesSaved;
    /** Searches run with a premium filter while this plan ran. */
    private long premiumSearches;
    private String profileId;
    private String memberName;
    private String memberEmail;
}
