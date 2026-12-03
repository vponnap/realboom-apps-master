package com.railcab.wallet.application.readiness;

import com.railcab.wallet.application.port.WalletReadinessPort;
import com.railcab.wallet.domain.model.WalletApp;

import java.util.Optional;

/**
 * Everything the wallet checks are decided from, each part read independently (one failing query leaves only the
 * checks that need it UNKNOWN).
 *
 * @param app             the app's wallet registration (empty when not registered)
 * @param treasury        whether the organization has a treasury row for the app
 * @param systemAccounts  the organization's per-app system accounts of the app
 */
public record WalletReadinessFacts(ReadinessFact<Optional<WalletApp>> app,
                                   ReadinessFact<Boolean> treasury,
                                   ReadinessFact<WalletReadinessPort.SystemAccounts> systemAccounts) {
}
