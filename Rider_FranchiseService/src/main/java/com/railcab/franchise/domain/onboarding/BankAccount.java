package com.railcab.franchise.domain.onboarding;

import java.time.Instant;

/**
 * The account a franchise is paid out to (one per franchise). The full account number and IBAN are kept; responses to the owner
 * and audit records use {@link #masked()}. {@code version}, {@code updatedAt} and {@code updatedBy} are null until it is saved.
 */
public record BankAccount(String holderName, String country, String currency, String bankName, String accountNumber, String iban,
                          String routingCode, RoutingType routingType, String proofDmsDocumentId, String proofFileName,
                          ReviewStatus status, String rejectReason, String reviewedBy, Instant reviewedAt, Long version,
                          Instant updatedAt, String updatedBy) {

    /** The same account with the account number and IBAN masked to their last characters. */
    public BankAccount masked() {
        return new BankAccount(holderName, country, currency, bankName, OnboardingMasks.tail(accountNumber), OnboardingMasks.tail(iban),
                routingCode, routingType, proofDmsDocumentId, proofFileName, status, rejectReason, reviewedBy, reviewedAt, version,
                updatedAt, updatedBy);
    }
}
