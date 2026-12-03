package com.fooddelivery.customer.auth.dto;

import jakarta.validation.constraints.*;

public record LoginRequest(@NotBlank String identifier, @NotBlank String password) {}
