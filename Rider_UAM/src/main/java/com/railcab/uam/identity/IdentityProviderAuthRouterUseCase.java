package com.railcab.uam.identity;

import com.railcab.uam.dto.LoginResponse;
import com.railcab.uam.dto.ProviderLoginRequest;
import com.railcab.uam.dto.ProviderRefreshRequest;

public interface IdentityProviderAuthRouterUseCase {

    record LoginInput(ProviderLoginRequest request) {}
    record LoginOutput(LoginResponse response) {}
    LoginOutput login(LoginInput input);

    record RefreshInput(ProviderRefreshRequest request) {}
    record RefreshOutput(LoginResponse response) {}
    RefreshOutput refresh(RefreshInput input);

    record LogoutInput(ProviderRefreshRequest request) {}
    record LogoutOutput() {}
    LogoutOutput logout(LogoutInput input);
}
