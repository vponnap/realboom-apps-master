package com.rider.customerservice.customer.dto;

import com.railcab.phone.validation.ValidPhone;

import jakarta.validation.constraints.NotBlank;

/**
 * Explicit customer-creation request. The monolith never had a dedicated "create" endpoint
 * (CustomerController#getProfile/updateProfile lazily created a Customer record on first
 * touch via customerRepository.findById(...).orElseGet(...)), but as its own service of
 * record this service exposes POST /customers explicitly, matching the create/read/update
 * shape the other extracted services (Ride, Payment) already use.
 */
public record CreateCustomerRequest(
        @NotBlank String customerId,
        String name,
        @ValidPhone String phoneNumber,
        String email,
        String city
) {
}
