package com.rider.customerservice.support.dto;

public record SupportTicketResponse(
        String id,
        String customerId,
        String subject,
        String message,
        String rideId,
        String status,
        String createdAt,
        String updatedAt
) {
}
