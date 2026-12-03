package com.railcab.wallet.domain.model;

/**
 * An application registered in the identity service (UAM), which can be given a wallet configuration.
 *
 * @param code UAM application code
 * @param name name shown to admins
 */
public record DirectoryApplication(String code, String name) {
}
