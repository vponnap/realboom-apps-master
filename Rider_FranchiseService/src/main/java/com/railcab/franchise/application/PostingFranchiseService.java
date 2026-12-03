package com.railcab.franchise.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.commission.ProviderFranchiseStore;

/**
 * The driver's franchise wins over the pickup point's (D9). A provider with no active DRIVER membership (company-run, or no driver at
 * all) leaves the caller's choice untouched, so organizations without driver franchises behave exactly as before.
 */
@Service
public class PostingFranchiseService implements PostingFranchiseUseCase {

    private static final Logger log = LoggerFactory.getLogger(PostingFranchiseService.class);

    private final ProviderFranchiseStore providers;

    public PostingFranchiseService(ProviderFranchiseStore providers) {
        this.providers = providers;
    }

    @Override
    public String franchiseOf(String tenantId, String vertical, String requestedFranchiseId, String providerUserId) {
        String requested = blankToNull(requestedFranchiseId);
        String provider = blankToNull(providerUserId);
        if (provider == null || blankToNull(tenantId) == null || blankToNull(vertical) == null) {
            return requested;
        }
        return providers.activeDriverFranchise(tenantId.trim(), provider, vertical.trim()).map(own -> {
            if (!own.equals(requested)) {
                log.debug("Sale of provider {} in {} is shared under the driver's franchise {} instead of {}", provider, tenantId, own, requested);
            }
            return own;
        }).orElse(requested);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
