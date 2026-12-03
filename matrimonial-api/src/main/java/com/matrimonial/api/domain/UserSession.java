package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * One row per issued JWT ("id" is the token's own jti claim) - lets a user see and
 * selectively revoke individual logins from the account/security screen, which the
 * existing tokensValidAfter cutoff (see AccountService.logoutAllDevices) can't do since
 * it revokes everything before a timestamp rather than one specific session. Soft-revoked
 * only (never hard-deleted), same "keep the history" convention as PlatformConfigOption.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSession {
    private String id;

    @NotBlank
    private String userId;

    @NotBlank
    private String device;

    @NotBlank
    private String browser;

    @NotBlank
    private String ipAddress;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant lastActiveAt;

    private boolean revoked;

    /**
     * SHA-256 of the opaque refresh token handed to the client at login (never the token
     * itself - a leaked session store must not yield usable credentials). Null for a
     * session created before refresh tokens existed, or one whose client never asked for
     * one; such a session simply can't be refreshed and dies with its access token.
     */
    private String refreshTokenHash;

    /**
     * How long this session may keep minting new access tokens. Deliberately independent
     * of SecurityPolicy.sessionTimeoutMinutes: that idle timeout exists so an unattended
     * browser goes cold, while a phone that's been in a pocket overnight is expected to
     * still be logged in. Null whenever refreshTokenHash is.
     */
    private Instant refreshExpiresAt;
}
