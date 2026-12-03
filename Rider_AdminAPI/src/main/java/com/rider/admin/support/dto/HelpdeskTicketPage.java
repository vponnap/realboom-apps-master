package com.rider.admin.support.dto;

import java.util.List;

/**
 * One page of a requester's tickets, newest first.
 *
 * @param page  zero-based page number
 * @param size  page size actually used (capped at 50)
 * @param total number of the requester's tickets in the organization
 */
public record HelpdeskTicketPage(
        List<HelpdeskTicketResponse> items,
        int page,
        int size,
        long total) {
}
