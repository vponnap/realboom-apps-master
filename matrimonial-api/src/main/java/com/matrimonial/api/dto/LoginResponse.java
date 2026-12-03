package com.matrimonial.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse {
    private String accessToken;
    private String tokenType;
    private long expiresInSeconds;

    /**
     * Opaque, single-use (rotated on every redemption) credential for `POST /api/v1/matrimony/auth/refresh`.
     * Clients that store it - the Flutter app - stay signed in across the idle timeout and the
     * access token's own expiry; a client that ignores it behaves exactly as before.
     */
    private String refreshToken;

    private long refreshExpiresInSeconds;

    /**
     * True when this login just reactivated a previously-deactivated account - a
     * successful login is what un-deactivates it. False in every other case.
     */
    private boolean accountReactivated;

    /** True for an account that must change an assigned password - the client should force the change-password screen. */
    private boolean forcePasswordChange;
}
