package com.matrimonial.api.dto;

import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * What to replay into the wallet. Only the ids named here are touched. {@code dryRun} defaults to true: nothing is sent to
 * the wallet unless the caller says {@code "dryRun": false}.
 *
 * @param dryRun                     null or true = report only
 * @param offlineCollectionProfileIds profiles whose agent-collected onboarding fee was never posted
 * @param referredUserIds            activated customers whose referral reward was never posted
 */
public record WalletReplayRequest(
        Boolean dryRun,
        @Size(max = 50) List<String> offlineCollectionProfileIds,
        @Size(max = 50) List<String> referredUserIds) {

    public boolean isDryRun() {
        return dryRun == null || dryRun;
    }

    public List<String> collections() {
        return offlineCollectionProfileIds == null ? List.of() : offlineCollectionProfileIds;
    }

    public List<String> referrals() {
        return referredUserIds == null ? List.of() : referredUserIds;
    }
}
