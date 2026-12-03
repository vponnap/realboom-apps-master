package com.railcab.franchise.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the franchise hierarchy (a state franchise over district franchises over city franchises).
 *
 * @param ownerSeesDescendants whether the owner of a franchise also gets the franchises below it in their token claims, so the apps
 *                             show them everything their sub-franchises do. Off by default: existing franchises behave as before.
 * @param maxDepth             most levels in a chain, the top franchise being level 1
 * @param maxClaimIds          most franchise ids one person's claim may carry once descendants are added (the rest are dropped)
 */
@ConfigurationProperties(prefix = "franchise.hierarchy")
public record FranchiseHierarchyProperties(@DefaultValue("false") boolean ownerSeesDescendants, @DefaultValue("3") int maxDepth,
                                           @DefaultValue("50") int maxClaimIds) {
}
