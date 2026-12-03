package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.DirectoryUser;

import java.util.List;

/**
 * The identity directory (Rider_UAM). Implementations never turn an outage into "not found": when the directory
 * can not answer they throw {@code WalletDomainException(DOWNSTREAM_UNAVAILABLE)}.
 */
public interface UserDirectory {

    /** @return true when a user with this id exists */
    boolean exists(String userId);

    /**
     * The people who report directly to a manager in the organization: the only people the manager may share credits with.
     * Empty when the manager has no team or no organization.
     *
     * @param tenantId      the manager's organization
     * @param managerUserId UAM user id of the manager
     */
    List<com.railcab.wallet.domain.model.TeamMember> directReports(String tenantId, String managerUserId);

    /**
     * Everyone below a manager through reporting lines, at any depth, each with the person they report to. Empty when the
     * manager has nobody or no organization.
     */
    List<com.railcab.wallet.domain.model.TeamNode> teamTree(String tenantId, String managerUserId);

    /** The organization's active departments that have a head with a user account. */
    List<com.railcab.wallet.domain.model.DepartmentHead> departmentHeads(String tenantId);

    /**
     * The active applications the given organization uses in the identity service; the only apps that can be given a wallet
     * configuration. The organization is passed on to the identity service in the service token, which lists the applications
     * of the organization named there.
     */
    List<com.railcab.wallet.domain.model.DirectoryApplication> applications(String tenantId);

    /**
     * Display names for user ids, for showing people instead of codes. Ids the directory does not know are left out.
     * Display only: an implementation may return an empty map when it cannot answer.
     *
     * @param userIds at most {@value #MAX_NAMES} ids
     */
    default java.util.Map<String, String> names(java.util.Collection<String> userIds) {
        return java.util.Map.of();
    }

    /**
     * The ids among {@code userIds} that are NOT active members of the organization, so a lookup or a grant never reaches a person
     * of another organization. The default says nobody is outside (for directories without organizations); the identity service
     * client answers from real memberships and throws {@code DOWNSTREAM_UNAVAILABLE} when it cannot (never "everyone is a member").
     */
    default java.util.Set<String> notInOrganization(String tenantId, java.util.Collection<String> userIds) {
        return java.util.Set.of();
    }

    /** Most ids {@link #names} is asked for at once. */
    int MAX_NAMES = 100;

    /**
     * Finds users by phone number or email.
     *
     * @param query      phone or email
     * @param maxResults most users returned
     * @return matching users with masked contact details
     */
    List<DirectoryUser> lookup(String query, int maxResults);
}
