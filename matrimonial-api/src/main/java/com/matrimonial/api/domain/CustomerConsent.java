package com.matrimonial.api.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A customer's consent to one purpose (DPDP Act 2023): when and how it was given, which notice text it was given against, who
 * recorded it, and when it was withdrawn. Rows are never deleted; a withdrawal sets {@code withdrawnAt}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerConsent {
    private String id;
    private String tenantId;
    private String customerUserId;
    private ConsentPurpose purpose;
    /** Which version of the privacy notice the customer agreed to. */
    private String noticeVersion;
    private ConsentMethod method;
    /** Scanned signed form, when {@code method} is SIGNED_FORM. */
    private String evidenceDocumentId;
    /** When the customer proved their mobile with a code, when {@code method} is OTP. */
    private Instant otpVerifiedAt;
    private Instant grantedAt;
    /** The staff member who recorded it; null when the customer gave it themselves. */
    private String recordedByUserId;
    private Instant withdrawnAt;
}
