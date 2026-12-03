package com.rider.admin.support.service;

import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.shared.security.SecurityConstants;
import com.rider.admin.support.HelpdeskConstants;
import com.rider.admin.support.model.RequesterType;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;

/**
 * Turns the verified caller into a help-desk requester. The type comes from the role claims: DRIVER when the user holds
 * the DRIVER role, otherwise CUSTOMER when they hold CUSTOMER (the same precedence as UAM's userType claim). Anyone else
 * (staff, vendors, services) and any token without an organization is refused with 403; staff use the
 * {@code /api/v1/admin/support} endpoints.
 */
public final class HelpdeskRequesterResolver {

    private HelpdeskRequesterResolver() {
    }

    /** The requester of this call, or a 403 {@code HELPDESK_REQUESTER_NOT_ALLOWED}. */
    public static HelpdeskRequester resolve(AuthContext auth) {
        if (auth == null || !StringUtils.hasText(auth.getUserId())) {
            throw refused("Sign in as a customer or driver to use the help desk");
        }
        RequesterType type = typeOf(auth);
        if (type == null) {
            throw refused("The help desk is for customers and drivers");
        }
        if (!StringUtils.hasText(auth.getTenantId())) {
            throw refused("The session has no organization");
        }
        return new HelpdeskRequester(auth.getUserId(), type, auth.getTenantId(), auth.getFullName());
    }

    /** DRIVER, CUSTOMER or null, from every role the caller holds (case-insensitive, ROLE_ prefix ignored). */
    static RequesterType typeOf(AuthContext auth) {
        List<String> roles = auth.getRoles() == null || auth.getRoles().isEmpty()
                ? (auth.getRole() == null ? List.of() : List.of(auth.getRole()))
                : auth.getRoles();
        boolean customer = false;
        for (String raw : roles) {
            String role = normalize(raw);
            if (HelpdeskConstants.DRIVER_ROLE.equals(role)) {
                return RequesterType.DRIVER;
            }
            customer |= HelpdeskConstants.CUSTOMER_ROLE.equals(role);
        }
        return customer ? RequesterType.CUSTOMER : null;
    }

    private static String normalize(String role) {
        if (role == null) {
            return "";
        }
        String upper = role.trim().toUpperCase(Locale.ROOT);
        return upper.startsWith(SecurityConstants.ROLE_PREFIX) ? upper.substring(SecurityConstants.ROLE_PREFIX.length()) : upper;
    }

    private static riderException refused(String message) {
        return new riderException(message, HttpStatus.FORBIDDEN, HelpdeskConstants.REQUESTER_NOT_ALLOWED);
    }
}
