package com.rider.admin.support.dto;

import com.rider.admin.support.HelpdeskConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/helpdesk/tickets}. The requester (user, type, organization) is never part of it: it comes
 * from the access token.
 *
 * @param subject  short title, 1..200 characters
 * @param category RIDE, PAYMENT, ACCOUNT, SAFETY or OTHER
 * @param message  first message of the thread, 1..2000 characters
 * @param rideId   optional ride the ticket is about
 */
public record HelpdeskTicketCreateRequest(
        @NotBlank @Size(max = HelpdeskConstants.MAX_SUBJECT_LENGTH) String subject,
        @NotBlank @Pattern(regexp = HelpdeskConstants.CATEGORY_PATTERN) String category,
        @NotBlank @Size(max = HelpdeskConstants.MAX_MESSAGE_LENGTH) String message,
        @Size(max = HelpdeskConstants.MAX_RIDE_ID_LENGTH) String rideId) {
}
