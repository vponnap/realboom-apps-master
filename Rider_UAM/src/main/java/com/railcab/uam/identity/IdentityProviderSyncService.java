package com.railcab.uam.identity;

import com.railcab.uam.application.client.ApiClient;
import com.railcab.uam.permissions.Permission;
import com.railcab.uam.role.UamRole;
import com.railcab.uam.users.UamUser;
import com.railcab.uam.organization.Tenant;

public interface IdentityProviderSyncService {
    void syncOrganization(Tenant tenant);

    void syncClient(ApiClient client);

    void syncUser(UamUser user);

    void setUserPassword(UamUser user, String rawPassword, boolean temporary);

    void setTotpRequired(UamUser user, boolean required);

    void syncRole(UamRole role);

    void syncPermission(Permission permission);

    void deleteOrganization(Tenant tenant);

    void deleteClient(ApiClient client);

    void deleteUser(UamUser user);

    void deleteRole(UamRole role);

    void deletePermission(Permission permission);

}
