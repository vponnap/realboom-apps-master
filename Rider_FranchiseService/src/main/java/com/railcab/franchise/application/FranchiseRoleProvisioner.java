package com.railcab.franchise.application;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseRoleCodes;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.UamAccess.ApplicationInfo;

/**
 * Makes sure the two fixed roles of an application (franchise owner and franchise agent) exist in UAM and carry their full
 * privilege sets. UAM creates a missing role and adds any privilege a role lacks without ever removing one, so calling this is
 * idempotent, safe from several instances at once, and repairs roles an older release created empty.
 */
public class FranchiseRoleProvisioner {

    private final UamAccess uam;
    private final FranchiseSettings settings;

    public FranchiseRoleProvisioner(UamAccess uam, FranchiseSettings settings) {
        this.uam = uam;
        this.settings = settings;
    }

    /**
     * Ensures the owner and the agent role of the application.
     *
     * @throws RuntimeException when UAM is down or refuses (for example a role that still lacks privileges); the caller decides
     *                          whether that fails the request or is only logged
     */
    public void ensure(String applicationCode) {
        String applicationName = uam.application(applicationCode).map(ApplicationInfo::name)
                .filter(name -> name != null && !name.isBlank()).orElse(applicationCode);
        uam.ensureRole(FranchiseRoleCodes.ownerRole(settings, applicationCode), FranchiseRoleCodes.ownerName(applicationName),
                FranchiseRoleCodes.ownerDescription(applicationName), FranchiseConstants.OWNER_ROLE_PRIVILEGES);
        uam.ensureRole(FranchiseRoleCodes.agentRole(settings, applicationCode), FranchiseRoleCodes.agentName(applicationName),
                FranchiseRoleCodes.agentDescription(applicationName), FranchiseConstants.AGENT_ROLE_PRIVILEGES);
    }
}
