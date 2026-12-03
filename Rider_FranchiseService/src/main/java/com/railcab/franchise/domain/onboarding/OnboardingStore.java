package com.railcab.franchise.domain.onboarding;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Port to franchise onboarding: the onboarding status on the franchise, its KYC documents, its payout bank account and its
 * agreement. Every call is limited to one organization.
 */
public interface OnboardingStore {

    /** The franchise's onboarding status and activation, empty when the organization has no such franchise. */
    Optional<ActivationState> activation(String tenantId, String franchiseId);

    /**
     * Marks an ONBOARDING franchise ONBOARDED, with who activated it and when.
     *
     * @return false when the franchise is not ONBOARDING (nothing is changed)
     */
    boolean activate(String tenantId, String franchiseId, String actorUserId, Instant now);

    // ---- KYC documents -------------------------------------------------------------------------------------------------

    /** The franchise's documents, oldest first. */
    List<KycDocument> documents(String tenantId, String franchiseId);

    /** One document of the franchise; empty when the franchise has no document with this id. */
    Optional<KycDocument> document(String tenantId, String franchiseId, String documentId);

    /** How many documents the franchise has. */
    int countDocuments(String tenantId, String franchiseId);

    /** Saves a new document of the franchise. */
    void insertDocument(String tenantId, String franchiseId, KycDocument document);

    /**
     * Deletes a document of the franchise that is not VERIFIED.
     *
     * @return false when there is no such document or it is VERIFIED (nothing is changed)
     */
    boolean deleteUnverifiedDocument(String tenantId, String franchiseId, String documentId);

    /**
     * Sets a document's review outcome.
     *
     * @return false when the franchise has no such document
     */
    boolean reviewDocument(String tenantId, String franchiseId, String documentId, ReviewStatus status, String reason, String actorUserId,
                           Instant now);

    // ---- bank account --------------------------------------------------------------------------------------------------

    /** The franchise's payout bank account, empty when none has been saved. */
    Optional<BankAccount> bankAccount(String tenantId, String franchiseId);

    /**
     * Saves the first bank account of a franchise at version {@link OnboardingConstants#FIRST_VERSION}.
     *
     * @return false when the franchise already has one (nothing is changed)
     */
    boolean insertBankAccount(String tenantId, String franchiseId, BankAccount account, String actorUserId, Instant now);

    /**
     * Replaces the bank account (status SUBMITTED, review cleared) and moves the version on by one, only when the stored version is
     * {@code expectedVersion}.
     *
     * @return false when there is none or its version differs (nothing is changed)
     */
    boolean updateBankAccount(String tenantId, String franchiseId, BankAccount account, long expectedVersion, String actorUserId, Instant now);

    /**
     * Sets the bank account's review outcome (the version stays: a review does not change what the owner entered).
     *
     * @return false when the franchise has no bank account
     */
    boolean reviewBankAccount(String tenantId, String franchiseId, ReviewStatus status, String reason, String actorUserId, Instant now);

    // ---- agreement -----------------------------------------------------------------------------------------------------

    /** The franchise's agreement, empty when none has been recorded. */
    Optional<Agreement> agreement(String tenantId, String franchiseId);

    /**
     * Records the first agreement of a franchise at version {@link OnboardingConstants#FIRST_VERSION}.
     *
     * @return false when the franchise already has one (nothing is changed)
     */
    boolean insertAgreement(String tenantId, String franchiseId, Agreement agreement, String actorUserId, Instant now);

    /**
     * Replaces the agreement and moves the version on by one, only when the stored version is {@code expectedVersion}.
     *
     * @return false when there is none or its version differs (nothing is changed)
     */
    boolean updateAgreement(String tenantId, String franchiseId, Agreement agreement, long expectedVersion, String actorUserId, Instant now);
}
