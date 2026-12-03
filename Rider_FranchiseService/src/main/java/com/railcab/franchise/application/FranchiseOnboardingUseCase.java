package com.railcab.franchise.application;

import com.railcab.franchise.domain.onboarding.AgreementDraft;
import com.railcab.franchise.domain.onboarding.BankAccountDraft;
import com.railcab.franchise.domain.onboarding.KycDocumentDraft;
import com.railcab.franchise.domain.onboarding.OnboardingView;

/**
 * A franchise's onboarding: KYC documents, the payout bank account, the agreement and activation. An administrator reaches any
 * franchise of the organization; an owner only their own ({@code ...Mine} methods), and is answered in the owner's shape (bank
 * account number and IBAN masked). A franchise the caller may not reach is answered as not found (404) before anything is validated,
 * so ids cannot be probed. Every change answers the whole onboarding read model.
 *
 * <p>Rule failures are {@link com.railcab.franchise.domain.onboarding.OnboardingValidationException} (400, with the field);
 * conflicts are {@link com.railcab.franchise.domain.FranchiseException} of kind CONFLICT with a {@code franchiseOnboarding.*} key.
 */
public interface FranchiseOnboardingUseCase {

    /** The onboarding of any franchise of the organization (administrator). */
    OnboardingView get(String tenantId, String franchiseId);

    /** The onboarding of a franchise the caller owns (owner shape). */
    OnboardingView getMine(String tenantId, String callerUserId, String franchiseId);

    /** Adds a KYC document to any franchise of the organization (administrator). */
    OnboardingView submitDocument(String tenantId, String actorUserId, String franchiseId, KycDocumentDraft draft);

    /** Adds a KYC document to a franchise the caller owns (owner shape). */
    OnboardingView submitDocumentMine(String tenantId, String callerUserId, String franchiseId, KycDocumentDraft draft);

    /**
     * Withdraws a KYC document of a franchise the caller owns; a VERIFIED one cannot be withdrawn (409
     * {@code franchiseOnboarding.documentVerified}), and a document of another franchise is a 404.
     */
    OnboardingView withdrawDocumentMine(String tenantId, String callerUserId, String franchiseId, String documentId);

    /** Verifies or rejects a KYC document (administrator). */
    OnboardingView reviewDocument(String tenantId, String actorUserId, String franchiseId, String documentId, String decision, String reason);

    /** Saves the payout bank account of any franchise of the organization (administrator); any save makes it SUBMITTED again. */
    OnboardingView saveBankAccount(String tenantId, String actorUserId, String franchiseId, BankAccountDraft draft);

    /** Saves the payout bank account of a franchise the caller owns (owner shape). */
    OnboardingView saveBankAccountMine(String tenantId, String callerUserId, String franchiseId, BankAccountDraft draft);

    /** Verifies or rejects the bank account (administrator); 409 {@code franchiseOnboarding.noBankAccount} when there is none. */
    OnboardingView reviewBankAccount(String tenantId, String actorUserId, String franchiseId, String decision, String reason);

    /** Records (or replaces) the franchise agreement (administrator). */
    OnboardingView recordAgreement(String tenantId, String actorUserId, String franchiseId, AgreementDraft draft);

    /**
     * Activates the franchise (administrator): 409 {@code franchiseOnboarding.alreadyActive} when it is ONBOARDED, and
     * {@link com.railcab.franchise.domain.onboarding.OnboardingIncompleteException} (409 with the missing items) when the checklist is
     * not complete.
     */
    OnboardingView activate(String tenantId, String actorUserId, String franchiseId);
}
