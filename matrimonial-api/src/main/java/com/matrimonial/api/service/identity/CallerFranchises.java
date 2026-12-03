package com.matrimonial.api.service.identity;

import org.springframework.security.core.Authentication;

import java.util.List;

/** The franchises of the signed-in caller (the verified token's franchiseIds): empty for a person in no franchise. */
public final class CallerFranchises {

    private CallerFranchises() {
    }

    /** True when the caller only works as an agent in their franchises (owns none): limited to the customers they manage. */
    public static boolean agentOnly(Authentication authentication) {
        return authentication != null && authentication.getDetails() instanceof CallerSession session && session.agentOnly();
    }

    public static List<String> of(Authentication authentication) {
        return authentication != null && authentication.getDetails() instanceof CallerSession session ? session.franchiseIds() : List.of();
    }
}
