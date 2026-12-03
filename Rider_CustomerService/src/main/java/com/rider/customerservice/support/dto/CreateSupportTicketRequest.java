package com.rider.customerservice.support.dto;

import jakarta.validation.constraints.NotBlank;

/** Field shape ported from Rider_BookingsAPI's CustomerSupportController#createTicket request map. */
public record CreateSupportTicketRequest(
        @NotBlank String customerId,
        @NotBlank String subject,
        @NotBlank String message,
        String rideId
) {
}
