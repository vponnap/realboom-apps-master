package com.rider.admin.support.dto;

import java.time.Instant;

/**
 * One visible message of a ticket thread, as its requester sees it.
 *
 * @param sender REQUESTER or SUPPORT
 */
public record HelpdeskMessageResponse(
        String id,
        String sender,
        String senderName,
        String body,
        Instant createdAt) {
}
