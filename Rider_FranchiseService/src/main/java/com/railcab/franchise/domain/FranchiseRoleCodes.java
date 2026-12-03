package com.railcab.franchise.domain;

import java.util.Locale;

import com.railcab.franchise.domain.UamAccess.UamUser;

/**
 * Naming of the franchise roles. Each application a franchise takes has exactly two fixed roles, made automatically:
 * {@code <ownerRole>_<APPLICATION>} and {@code <agentRole>_<APPLICATION>} (for example {@code FRANCHISE_OWNER_MATRIMONY}).
 * The generic {@code ownerRole} / {@code agentRole} codes of the first release stay valid for people who already hold them.
 */
public final class FranchiseRoleCodes {

    private FranchiseRoleCodes() {
    }

    /** Role code of the owner of a franchise in the application, upper case. */
    public static String ownerRole(FranchiseSettings settings, String applicationCode) {
        return scoped(settings.ownerRole(), applicationCode);
    }

    /** Role code of an agent in the application, upper case. */
    public static String agentRole(FranchiseSettings settings, String applicationCode) {
        return scoped(settings.agentRole(), applicationCode);
    }

    /** Readable name, for example {@code Franchise owner - Matrimony}. */
    public static String ownerName(String applicationName) {
        return FranchiseConstants.ROLE_NAME_TEMPLATE.formatted(FranchiseConstants.OWNER_ROLE_NAME, applicationName);
    }

    public static String agentName(String applicationName) {
        return FranchiseConstants.ROLE_NAME_TEMPLATE.formatted(FranchiseConstants.AGENT_ROLE_NAME, applicationName);
    }

    public static String ownerDescription(String applicationName) {
        return FranchiseConstants.OWNER_ROLE_DESCRIPTION_FOR_APPLICATION.formatted(applicationName);
    }

    public static String agentDescription(String applicationName) {
        return FranchiseConstants.AGENT_ROLE_DESCRIPTION_FOR_APPLICATION.formatted(applicationName);
    }

    /** True when the code is the base role itself or the base role scoped to an application ({@code BASE} or {@code BASE_<SUFFIX>}); never a longer word that merely starts with it. */
    public static boolean isRoleOf(String base, String roleCode) {
        if (base == null || roleCode == null) {
            return false;
        }
        String wanted = base.trim().toUpperCase(Locale.ROOT);
        String code = roleCode.trim().toUpperCase(Locale.ROOT);
        return code.equals(wanted) || (code.startsWith(wanted + FranchiseConstants.ROLE_CODE_SEPARATOR)
                && code.length() > wanted.length() + FranchiseConstants.ROLE_CODE_SEPARATOR.length());
    }

    /** True when the login holds the generic owner role or an application-scoped one. */
    public static boolean isOwner(FranchiseSettings settings, UamUser user) {
        return holdsAny(settings.ownerRole(), user);
    }

    /** True when the login holds the generic agent role or an application-scoped one. */
    public static boolean isAgent(FranchiseSettings settings, UamUser user) {
        return holdsAny(settings.agentRole(), user);
    }

    private static boolean holdsAny(String base, UamUser user) {
        return user != null && user.roles() != null && user.roles().stream().anyMatch(role -> isRoleOf(base, role));
    }

    private static String scoped(String base, String applicationCode) {
        return base.trim().toUpperCase(Locale.ROOT) + FranchiseConstants.ROLE_CODE_SEPARATOR + applicationCode.trim().toUpperCase(Locale.ROOT);
    }
}
