package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.port.UserDirectory;

import java.util.List;
import java.util.Set;

/**
 * Keeps wallet actions inside the caller's organization: a person of another organization cannot be found, loaded or granted
 * credits. The answer is the same "not found" as for someone who does not exist, so it reveals nothing about other organizations.
 */
public final class OrganizationPeople {

    private OrganizationPeople() {
    }

    /** Throws CUSTOMER_NOT_FOUND unless {@code userId} is an active member of the organization. */
    public static void requireMember(UserDirectory directory, String tenantId, String userId) {
        if (directory.notInOrganization(tenantId, List.of(userId)).contains(userId)) {
            throw new WalletDomainException(WalletErrorCode.CUSTOMER_NOT_FOUND, "Customer not found");
        }
    }

    /** The ids that are not members, for filtering a list of found people. */
    public static Set<String> outsiders(UserDirectory directory, String tenantId, List<String> userIds) {
        return userIds.isEmpty() ? Set.of() : directory.notInOrganization(tenantId, userIds);
    }
}
