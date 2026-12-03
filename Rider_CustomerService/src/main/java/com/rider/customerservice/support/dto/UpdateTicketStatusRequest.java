package com.rider.customerservice.support.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateTicketStatusRequest(@NotBlank String status) {
}
