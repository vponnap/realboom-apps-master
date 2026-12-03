package com.railcab.uam.bootstrap;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.railcab.uam.enums.UamEnums.ModuleCategory;
import com.railcab.uam.enums.UamEnums.PermissionAction;
import com.railcab.uam.enums.UamEnums.ResourceType;

/**
 * One entry in {@code privilege.json} — deserialized by {@link PermissionCatalogLoader}.
 * {@code privilegeId}/{@code apipath} are the numeric id + route this permission corresponds to,
 * persisted onto {@code Permission.attributes} so the ApiGateway's PrivilegeBasedAccessFilter can
 * resolve them live from the database per request (role -> permission codes -> privilegeId) rather
 * than from any JWT claim -- see the gateway's RolePrivilegeRepository/RolePrivilegeCacheService.
 * Ignores {@code type} (always "API" today, not needed here).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PermissionCatalogEntry(int privilegeId,
                                      @JsonProperty("name") String code,
                                      String apipath,
                                      ModuleCategory module,
                                      @JsonProperty("submodule") ResourceType resource,
                                      @JsonProperty("operation") PermissionAction action,
                                      String description) {
    public String displayName() {
        return code.replace('_', ' ');
    }
}
