package com.railcab.uam.identity.oidc;

import com.railcab.uam.application.client.ApiClient;
import com.railcab.uam.permissions.Permission;
import com.railcab.uam.role.UamRole;
import com.railcab.uam.users.UamUser;
import com.railcab.uam.identity.IdentityProviderSyncAdapter;
import com.railcab.uam.identity.IdentityProviderSyncOperation;
import com.railcab.uam.organization.Tenant;
import com.railcab.uam.identity.IdentityProviderType;
import org.springframework.stereotype.Service;

@Service
public class OidcIdentityProviderSyncService implements IdentityProviderSyncAdapter {
    public IdentityProviderType providerType() {
        return IdentityProviderType.OIDC;
    }

    public boolean supports(IdentityProviderSyncOperation operation) {
        return false;
    }

    public void syncOrganization(Tenant tenant) {
    }

    public void syncClient(ApiClient client) {
    }

    public void syncUser(UamUser user) {
    }

    public void setUserPassword(UamUser user, String rawPassword, boolean temporary) {
    }

    public void setTotpRequired(UamUser user, boolean required) {
    }

    public void syncRole(UamRole role) {
    }

    public void syncPermission(Permission permission) {
    }

    public void deleteOrganization(Tenant tenant) {
    }

    public void deleteClient(ApiClient client) {
    }

    public void deleteUser(UamUser user) {
    }

    public void deleteRole(UamRole role) {
    }

    public void deletePermission(Permission permission) {
    }

}
