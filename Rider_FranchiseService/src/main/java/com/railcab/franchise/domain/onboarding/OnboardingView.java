package com.railcab.franchise.domain.onboarding;

import java.time.Instant;
import java.util.List;

/**
 * Everything about a franchise's onboarding in one read: its status, the checklist and whether it can be activated, and the KYC
 * documents (numbers always masked), the bank account and the agreement (each null when none). {@link #forOwner()} is the owner's
 * shape, with the account number and IBAN masked too.
 */
public record OnboardingView(String franchiseId, String code, OnboardingStatus onboardingStatus, Instant activatedAt, String activatedBy,
                             OnboardingChecklist checklist, boolean canActivate, List<String> missing, List<KycDocument> kycDocuments,
                             BankAccount bankAccount, Agreement agreement) {

    public OnboardingView {
        missing = missing == null ? List.of() : List.copyOf(missing);
        kycDocuments = kycDocuments == null ? List.of() : List.copyOf(kycDocuments);
    }

    /** The administrator's view of the franchise: every document's number masked, the bank account in full. */
    public static OnboardingView of(String franchiseId, String code, ActivationState activation, OnboardingChecklist checklist,
                                    List<KycDocument> documents, BankAccount bankAccount, Agreement agreement) {
        return new OnboardingView(franchiseId, code, activation.status(), activation.activatedAt(), activation.activatedBy(), checklist,
                checklist.canActivate(activation.status()), checklist.missing(), documents.stream().map(KycDocument::masked).toList(),
                bankAccount, agreement);
    }

    /** The owner's view: the same, with the bank account number and IBAN masked to their last characters. */
    public OnboardingView forOwner() {
        return new OnboardingView(franchiseId, code, onboardingStatus, activatedAt, activatedBy, checklist, canActivate, missing,
                kycDocuments, bankAccount == null ? null : bankAccount.masked(), agreement);
    }
}
