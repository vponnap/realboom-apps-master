package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.config.CorrelationConstants;
import com.railcab.wallet.config.security.SecurityConstants;
import com.railcab.wallet.config.security.WalletPrincipal;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Reads the caller from the security context: the UAM subject, roles, apps and tenant of the verified token (or the
 * internal service). Controllers take identity only from here, never from a request body.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /**
     * @return the authenticated caller
     * @throws WalletDomainException FORBIDDEN when there is no wallet principal (the security chain normally
     *                               answers 401 before a controller runs)
     */
    public static CallerIdentity require() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof WalletPrincipal p)) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, SecurityConstants.UNAUTHENTICATED_MESSAGE);
        }
        return new CallerIdentity(p.userId(), p.roles().isEmpty() ? null : p.roles().get(0), p.roles(), p.apps(),
                p.tenantId(), p.service(), p.franchiseIds());
    }

    /** @return a signed-in end user (not an internal service) */
    public static CallerIdentity requireUser() {
        CallerIdentity caller = require();
        if (caller.service()) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "A user token is required");
        }
        return caller;
    }

    /** @return the correlation id of the current request (set by the correlation filter) */
    public static String correlationId() {
        return MDC.get(CorrelationConstants.MDC_KEY);
    }
}
