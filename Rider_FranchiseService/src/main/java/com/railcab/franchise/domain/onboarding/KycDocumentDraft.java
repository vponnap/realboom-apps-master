package com.railcab.franchise.domain.onboarding;

/** A KYC document as the caller sent it, before normalisation and validation. */
public record KycDocumentDraft(String type, String number, String dmsDocumentId, String fileName, String contentType) {
}
