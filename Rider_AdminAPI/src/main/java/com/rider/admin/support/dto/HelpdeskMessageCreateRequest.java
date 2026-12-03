package com.rider.admin.support.dto;

import com.rider.admin.support.HelpdeskConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/helpdesk/tickets/{ticketId}/messages}.
 *
 * @param body the reply, 1..2000 characters
 */
public record HelpdeskMessageCreateRequest(
        @NotBlank @Size(min = 1, max = HelpdeskConstants.MAX_MESSAGE_LENGTH) String body) {
}
