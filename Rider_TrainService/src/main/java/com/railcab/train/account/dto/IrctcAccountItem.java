package com.railcab.train.account.dto;

/**
 * A linked IRCTC account as returned to the apps (snake_case names are kept from the original API).
 *
 * @param id               account id
 * @param irctc_user_login the IRCTC login
 * @param is_primary       whether it is the primary account
 * @param status           ACTIVE
 * @param created_at       ISO timestamp
 */
public record IrctcAccountItem(Long id, String irctc_user_login, boolean is_primary, String status, String created_at) {
}
