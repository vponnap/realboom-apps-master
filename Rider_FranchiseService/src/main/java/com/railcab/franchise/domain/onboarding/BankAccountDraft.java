package com.railcab.franchise.domain.onboarding;

/**
 * A payout bank account as the caller sent it, before normalisation and validation. {@code version} is the version the caller read
 * (null for the first save).
 */
public record BankAccountDraft(String holderName, String country, String currency, String bankName, String accountNumber, String iban,
                               String routingCode, String proofDmsDocumentId, String proofFileName, Long version) {
}
