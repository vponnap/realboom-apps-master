package com.fooddelivery.customer.auth.dto;

import com.fooddelivery.customer.customer.model.Role;
import java.util.Set;

public record AuthResponse(
    String customerId,
    String firstName,
    Role role,
    Set<Role> roles,
    String accessToken,
    String refreshToken,
    long expiresInSeconds) {}
