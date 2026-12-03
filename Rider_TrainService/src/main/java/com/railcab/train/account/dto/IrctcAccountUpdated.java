package com.railcab.train.account.dto;

/**
 * Result of a PATCH (snake_case names are kept from the original API).
 *
 * @param id               account id
 * @param irctc_user_login the IRCTC login
 * @param is_primary       whether it is the primary account
 * @param status           account status
 * @param updated_at       ISO timestamp
 */
public record IrctcAccountUpdated(Long id, String irctc_user_login, boolean is_primary, String status, String updated_at) {
}
