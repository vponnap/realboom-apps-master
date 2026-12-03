package com.railcab.uam.auth;

import com.railcab.uam.users.UamUser;
import com.railcab.uam.dto.LoginRequest;
import com.railcab.uam.dto.LoginResponse;

public interface AuthServiceUseCase {

    /**
     * Result is either a {@link LoginResponse} (success) or a
     * {@link com.railcab.uam.dto.MfaChallengeRequiredResponse} (password correct, account has 2FA
     * enabled, caller must resubmit with {@code totpCode}).
     */
    record LoginInput(LoginRequest request) {}
    record LoginOutput(Object result) {}
    LoginOutput login(LoginInput input);

    /**
     * Bridges an already externally-authenticated user (Keycloak/OIDC) onto the exact same
     * session + refresh-token + JWT machinery every other login path uses.
     */
    record LoginViaExternalProviderInput(UamUser user) {}
    record LoginViaExternalProviderOutput(LoginResponse response) {}
    LoginViaExternalProviderOutput loginViaExternalProvider(LoginViaExternalProviderInput input);

    /**
     * Redeems a refresh token: verifies it, rotates it (old one revoked, new one issued), keeps
     * the linked session alive, and returns a fresh access token alongside the new refresh token.
     */
    record RefreshInput(String rawRefreshToken) {}
    record RefreshOutput(LoginResponse response) {}
    RefreshOutput refresh(RefreshInput input);
}
