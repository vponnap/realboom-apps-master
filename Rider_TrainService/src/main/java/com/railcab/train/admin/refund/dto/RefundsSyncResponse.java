package com.railcab.train.admin.refund.dto;

/**
 * Result of the bulk refund sync.
 *
 * @param updated number of in-progress refunds that reached a final state
 */
public record RefundsSyncResponse(int updated) {
}
