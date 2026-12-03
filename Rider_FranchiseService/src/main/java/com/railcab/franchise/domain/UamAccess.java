package com.railcab.franchise.domain;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Port to Rider_UAM, which owns logins, roles, organization memberships, application subscriptions and grants. The franchise
 * service never touches those tables; it asks UAM through this port.
 *
 * <p>Every method may throw {@code DownstreamUnavailableException} when UAM cannot answer, and a {@link FranchiseException}
 * (CONFLICT) when UAM refuses with a conflict. An outage is never answered with an empty result.
 */
public interface UamAccess {

    /** A login as UAM shows it. */
    record UamUser(String userId, String displayName, String email, List<String> roles) {

        public boolean holdsRole(String roleCode) {
            return roles != null && roles.stream().anyMatch(roleCode::equalsIgnoreCase);
        }
    }

    /** An application as the welcome message needs it: its name and the web addresses it can be reached at. */
    record ApplicationInfo(String code, String name, String landingPage, String baseUrl) {
    }

    /** Whether an organization uses an application; the names are null when UAM did not give them. */
    record SubscriptionStatus(boolean subscribed, String organizationName, String applicationName) {
    }

    boolean applicationExists(String applicationCode);

    /** The codes (upper case, sorted) of every active application UAM knows, so each one's owner and agent roles can be made. */
    List<String> applicationCodes();

    /** Name and addresses of an application, empty when UAM does not know it. */
    Optional<ApplicationInfo> application(String applicationCode);

    /** The account with this email (as email or username) that is an active member of the organization, if any. */
    Optional<UamUser> userByEmail(String tenantId, String email);

    /** The account with this id, only when it is an active member of the organization. */
    Optional<UamUser> user(String tenantId, String userId);

    /**
     * Several accounts at once, by id, keyed by id: only active members of the organization are in the map. One call however many
     * ids, so listing many franchises does not ask UAM once per owner.
     */
    java.util.Map<String, UamUser> users(String tenantId, java.util.Collection<String> userIds);

    boolean isActiveMember(String tenantId, String userId);

    /** Makes an account that already exists a member of the organization (or turns a paused or removed membership back on). */
    void addMember(String tenantId, String userId, String actor);

    /** The support email of the organization: where requests to its administrator go. */
    Optional<String> supportEmail(String tenantId);

    /** The codes (upper case) of the roles the organization can use. */
    Set<String> roleCodes(String tenantId);

    /** True when an active member of the organization already has a login with this email. */
    boolean emailInUse(String tenantId, String email);

    /**
     * Makes sure a role with this code exists, creating it with the given privileges when it does not. A role that already
     * exists is left exactly as it is, so what an administrator changed is never undone.
     */
    void ensureRole(String roleCode, String name, String description, Set<String> privileges);

    /**
     * Gives the account these roles as well as the ones it has; nothing is removed. UAM refuses (CONFLICT or INVALID) the
     * administrator roles and roles of another organization.
     */
    void addRoles(String tenantId, String userId, Set<String> roleCodes);

    /**
     * Whether the organization uses the application today (an active subscription), with the names the refusal message shows. This
     * only looks: the franchise service never subscribes an organization and never grants anyone access to an application; an
     * administrator does both deliberately in Access management.
     */
    SubscriptionStatus subscription(String tenantId, String applicationCode);

    /** The applications the organization uses today (its active subscriptions), upper case, sorted. Read only. */
    List<String> subscribedApplications(String tenantId);

    /**
     * The organization's operating model today as UAM answers it: DIRECT, FRANCHISE or HYBRID (an unknown answer is passed on as
     * it is; the caller treats it as DIRECT).
     */
    String operatingModel(String tenantId);

    /**
     * The IANA time zone the organization's days are counted in, as UAM's operating-model answer names it; empty when UAM names none
     * (an older UAM). Used to make a franchise's own plans effective from the organization's today.
     */
    default Optional<String> organizationTimeZone(String tenantId) {
        return Optional.empty();
    }

    /** True when the organization uses the application today. */
    default boolean isSubscribed(String tenantId, String applicationCode) {
        return subscription(tenantId, applicationCode).subscribed();
    }

    /**
     * Whether an active member of the organization holds the privilege (exact name in privilege.json) through the roles of that
     * organization. False for someone who is not an active member. Decided from privileges only, never from role names.
     */
    boolean holdsPrivilege(String tenantId, String userId, String privilege);

    /** Creates a login that is a member of the organization and returns its id. */
    String createLogin(String tenantId, String email, String name, String phone, List<String> roleCodes);

    /**
     * Removes a login that {@link #createLogin} made a moment ago and that was never used, so its email is free again. Idempotent:
     * a login that is already gone is not an error. Needs UAM to offer {@code DELETE /tenants/{tenant}/logins/{userId}}.
     */
    void deleteLogin(String tenantId, String userId);
}
