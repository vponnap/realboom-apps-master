package com.matrimonial.api.service.franchise;

import com.matrimonial.api.config.UamAuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * {@link CustomerAttributionWriter} through {@link FranchiseAttributionClient}, under this app's primary application code (the
 * vertical its sales are posted under, so the franchise service finds the attribution when a sale names the customer). A customer
 * with no organization is skipped: attribution is per organization and never defaults.
 */
@Service
public class FranchiseAttributionService implements CustomerAttributionWriter {

    private static final Logger log = LoggerFactory.getLogger(FranchiseAttributionService.class);

    private final FranchiseAttributionClient client;
    private final UamAuthProperties uamAuth;

    public FranchiseAttributionService(FranchiseAttributionClient client, UamAuthProperties uamAuth) {
        this.client = client;
        this.uamAuth = uamAuth;
    }

    @Override
    public void agentAddedCustomer(String tenantId, String customerUserId, String franchiseId, String agentUserId) {
        if (!StringUtils.hasText(agentUserId)) {
            return;
        }
        send(tenantId, new FranchiseAttributionClient.Attribution(uamAuth.primaryApplicationCode(), customerUserId, blankToNull(franchiseId),
                agentUserId, null, FranchiseMatrimonyConstants.ATTRIBUTION_AGENT_CREATED));
    }

    @Override
    public void customerSignedUp(String tenantId, String customerUserId, String franchiseId, String referrerUserId) {
        String franchise = blankToNull(franchiseId);
        String referrer = blankToNull(referrerUserId);
        if (franchise == null && referrer == null) {
            return;
        }
        String source = franchise != null ? FranchiseMatrimonyConstants.ATTRIBUTION_FRANCHISE_CODE
                : FranchiseMatrimonyConstants.ATTRIBUTION_REFERRAL_CODE;
        send(tenantId, new FranchiseAttributionClient.Attribution(uamAuth.primaryApplicationCode(), customerUserId, franchise, null,
                referrer, source));
    }

    private void send(String tenantId, FranchiseAttributionClient.Attribution attribution) {
        if (!StringUtils.hasText(tenantId) || !StringUtils.hasText(attribution.customerUserId())) {
            log.warn("franchise.attribution.skipped customer={} reason=no-organization", attribution.customerUserId());
            return;
        }
        try {
            FranchiseAttributionClient.Outcome outcome = client.put(tenantId, attribution);
            if (outcome == FranchiseAttributionClient.Outcome.REFUSED) {
                log.warn("franchise.attribution.refused tenantId={} customer={} source={}", tenantId, attribution.customerUserId(), attribution.source());
            }
        } catch (RuntimeException e) {
            // A boundary: the customer exists whatever the franchise service says; the backfill script copies what is missed.
            log.warn("franchise.attribution.pending tenantId={} customer={} source={} reason={}", tenantId, attribution.customerUserId(),
                    attribution.source(), e.getClass().getSimpleName());
        }
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
