package com.railcab.ims.security.rbac;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.railcab.ims.common.AuditInfo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** §3.4: "A named, versioned bundle of permissions with thresholds." */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Role {
    private String id;
    private String code;
    private String name;

    @Builder.Default
    private Set<PermissionCode> permissions = new HashSet<>();

    /** Numeric bound per permission, e.g. "adjust up to 500 units / 2000 USD" (§3.4 "Threshold"). */
    @Builder.Default
    private Map<PermissionCode, BigDecimal> thresholds = new HashMap<>();

    @Builder.Default
    private boolean systemRole = false;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;

    public boolean has(PermissionCode permission) {
        return permissions.contains(permission);
    }
}
