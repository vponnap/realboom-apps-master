package com.railcab.wallet.domain.model;

/**
 * An app allowed to use the wallet (design section 5.1).
 *
 * @param appCode     UAM application code
 * @param displayName name shown to admins
 * @param enabled     whether the app may use the wallet at all
 * @param canIssue    whether credits may be added from this app (agent loads, grants, purchases, float top-ups)
 * @param canConsume  whether credits may be spent or held in this app
 * @param version     optimistic-lock version
 */
public record WalletApp(String appCode, String displayName, boolean enabled, boolean canIssue, boolean canConsume,
                        long version) {
}
