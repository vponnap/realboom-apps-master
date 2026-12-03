package com.fooddelivery.customer.auth.dto;

import jakarta.validation.constraints.*;

public record RegisterRequest(
    @NotBlank @Size(max = 60) String firstName,
    @NotBlank @Size(max = 60) String lastName,
    @NotBlank @Email String email,
    @NotBlank @Pattern(regexp = "^[1-9][0-9]{7,14}$") String mobile,
    @NotBlank @Size(min = 8, max = 72) String password) {}
