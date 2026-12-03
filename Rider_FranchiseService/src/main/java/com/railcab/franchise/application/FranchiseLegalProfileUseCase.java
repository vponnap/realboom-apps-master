package com.railcab.franchise.application;

import com.railcab.franchise.domain.legal.LegalProfile;
import com.railcab.franchise.domain.legal.LegalProfileDraft;

/**
 * A franchise's legal profile (legal entity, tax ids, addresses). An administrator reaches any franchise of the organization; an
 * owner only their own. A franchise the caller may not reach is answered as not found (404), so ids cannot be probed. A franchise
 * without a saved profile answers an empty one, never a 404.
 */
public interface FranchiseLegalProfileUseCase {

    /** The profile of any franchise of the organization (administrator). */
    LegalProfile get(String tenantId, String franchiseId);

    /**
     * Replaces the profile of any franchise of the organization (administrator).
     *
     * @throws com.railcab.franchise.domain.legal.LegalProfileValidationException (400) when a rule is broken
     * @throws com.railcab.franchise.domain.FranchiseException (CONFLICT, {@code legalProfile.staleVersion}) when the version read is
     *                                                         not the stored one
     */
    LegalProfile update(String tenantId, String actorUserId, String franchiseId, LegalProfileDraft draft);

    /** The profile of a franchise the caller owns. */
    LegalProfile getMine(String tenantId, String callerUserId, String franchiseId);

    /** Replaces the profile of a franchise the caller owns; the same rules as {@link #update}. */
    LegalProfile updateMine(String tenantId, String callerUserId, String franchiseId, LegalProfileDraft draft);
}
