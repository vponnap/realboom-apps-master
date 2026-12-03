package com.railcab.ims.security.rbac;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §3.4/BR-063: "Conflicting role pairs defined in the SoD matrix cannot be held simultaneously
 * without a documented compensating control and an expiry date." A rule with no compensating
 * control described is a hard block; one with a description is allowed, evidenced, and must carry
 * an expiry ({@code compensatingControlExpiresAt} on the assignment check, not stored here).
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class SoDRule {
    private String id;
    private String roleCodeA;
    private String roleCodeB;
    private boolean hardBlock;

    public boolean conflictsWith(String codeA, String codeB) {
        return (roleCodeA.equals(codeA) && roleCodeB.equals(codeB)) || (roleCodeA.equals(codeB) && roleCodeB.equals(codeA));
    }
}
