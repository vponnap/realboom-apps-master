package com.railcab.franchise.domain.onboarding;

/**
 * A franchise agreement as the caller sent it, before normalisation and validation: dates are ISO-8601 text here so a malformed one
 * is reported against its field. {@code version} is the version the caller read (null for the first recording).
 */
public record AgreementDraft(String agreementNumber, String signedOn, String startsOn, String endsOn, String renewal,
                             Boolean exclusiveTerritory, MoneyAmount securityDeposit, String signedCopyDmsDocumentId,
                             String signedCopyFileName, Long version) {
}
