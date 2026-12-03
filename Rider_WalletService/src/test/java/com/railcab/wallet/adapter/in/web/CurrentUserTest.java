package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.config.security.WalletPrincipal;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CurrentUserTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private static void login(Object principal) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void anonymousCallerIsForbidden() {
        assertEquals(WalletErrorCode.FORBIDDEN,
                assertThrows(WalletDomainException.class, CurrentUser::require).errorCode());
        login("just-a-string");
        assertThrows(WalletDomainException.class, CurrentUser::require);
    }

    @Test
    void identityComesFromThePrincipal() {
        login(new WalletPrincipal("u1", List.of("AGENT", "X"), List.of("WALLET"), "org-a", false));
        CallerIdentity id = CurrentUser.requireUser();
        assertEquals("u1", id.userId());
        assertEquals("AGENT", id.role());
        assertEquals("org-a", id.tenantId());
    }

    @Test
    void callerWithoutRolesHasNullRoleAndServiceCallersAreNotUsers() {
        login(new WalletPrincipal("svc", List.of(), List.of(), "org-a", true));
        assertNull(CurrentUser.require().role());
        assertEquals(WalletErrorCode.FORBIDDEN,
                assertThrows(WalletDomainException.class, CurrentUser::requireUser).errorCode());
    }

    @Test
    void correlationIdIsReadFromMdc() {
        assertNull(CurrentUser.correlationId());
    }
}
