package com.rider.admin.shared.security;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * The verified caller of a request, built from the access token by {@link JwtAuthenticationFilter} (or by
 * {@link InternalJwtAuthFilter} for a service). {@code tenantId}, {@code roles} and {@code fullName} are empty for a
 * service caller and for code that builds a context by hand with the two-argument constructor.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuthContext {
    private String userId;
    private String role;
    /** Organization of the session (the token's {@code tenantId} claim). */
    private String tenantId;
    /** Every role the user holds (normalized, without the ROLE_ prefix). */
    private List<String> roles = List.of();
    /** The user's display name (the token's {@code fullName} claim). */
    private String fullName;

    public AuthContext(String userId, String role) {
        this(userId, role, null, role == null ? List.of() : List.of(role), null);
    }
}
