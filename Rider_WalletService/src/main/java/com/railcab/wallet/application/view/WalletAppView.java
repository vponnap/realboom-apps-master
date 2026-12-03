package com.railcab.wallet.application.view;

import com.railcab.wallet.domain.model.WalletApp;

/**
 * An app allowed to use the wallet (contract {@code WalletApp}).
 *
 * @param appCode     app code
 * @param displayName name
 * @param enabled     enabled flag
 * @param canIssue    may add credits
 * @param canConsume  may spend credits
 * @param version     version for optimistic updates
 */
public record WalletAppView(String appCode, String displayName, boolean enabled, boolean canIssue, boolean canConsume,
                            long version) {

    /** @return the view of an app */
    public static WalletAppView of(WalletApp a) {
        return new WalletAppView(a.appCode(), a.displayName(), a.enabled(), a.canIssue(), a.canConsume(), a.version());
    }
}
