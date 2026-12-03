package com.railcab.train.account.repository;

/**
 * Per-status IRCTC account count (admin tab badges).
 *
 * @param status the status as stored
 * @param count  number of accounts in that status
 */
public record IrctcAccountStatusCountRow(String status, long count) {
}
