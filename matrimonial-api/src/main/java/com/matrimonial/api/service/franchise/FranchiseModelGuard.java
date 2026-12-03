package com.matrimonial.api.service.franchise;

import com.matrimonial.api.config.FranchiseMatrimonyProperties;
import com.matrimonial.api.exception.FranchiseModelNotInUseException;
import com.matrimonial.api.service.identity.OperatingModelClient;
import com.matrimonial.api.service.identity.UamIdentityConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * A franchise sale (a proposal) can only start while the organization runs through franchises (docs/OPERATING_MODEL_DESIGN.md):
 * FRANCHISE or HYBRID (a proposal already carries its franchise, so a HYBRID organization needs no place lookup here). A DIRECT
 * organization, one that switched to DIRECT, or one whose model this version does not know, starts none. Proposals already started keep their franchise. Off
 * unless {@code app.franchise-matrimony.operating-model-check} is on, so nothing changes until the organizations' models are set.
 * A UAM outage refuses the proposal (503) rather than guess.
 */
@Component
@RequiredArgsConstructor
public class FranchiseModelGuard {

    private final OperatingModelClient models;
    private final FranchiseMatrimonyProperties properties;

    /** @throws FranchiseModelNotInUseException when the check is on and the organization is neither FRANCHISE nor HYBRID today */
    public void requireFranchiseModel(String tenantId) {
        if (!properties.isOperatingModelCheck()) {
            return;
        }
        String model = models.modelOf(tenantId).orElse(null);
        if (!UamIdentityConstants.MODEL_FRANCHISE.equalsIgnoreCase(model) && !UamIdentityConstants.MODEL_HYBRID.equalsIgnoreCase(model)) {
            throw new FranchiseModelNotInUseException();
        }
    }
}
