package com.railcab.franchise.application;

import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.BlankText;
import com.railcab.franchise.domain.attribution.CustomerAttribution;
import com.railcab.franchise.domain.attribution.CustomerAttributionStore;
import com.railcab.franchise.domain.commission.CommissionParty;

/** {@link PostingPartiesUseCase} on the event type catalog and the customer attributions. */
@Service
public class PostingPartiesService implements PostingPartiesUseCase {

    private final EventTypeCatalog catalog;
    private final CustomerAttributionStore attributions;

    public PostingPartiesService(EventTypeCatalog catalog, CustomerAttributionStore attributions) {
        this.catalog = catalog;
        this.attributions = attributions;
    }

    @Override
    public void complete(Sale sale, Map<CommissionParty, String> refs) {
        catalog.requireKnown(sale.tenantId(), sale.eventType());
        String customer = BlankText.toNull(sale.customerUserId());
        String application = BlankText.toNull(sale.applicationCode());
        boolean needsAgent = !refs.containsKey(CommissionParty.AGENT) && sale.franchiseId() != null;
        boolean needsReferrer = !refs.containsKey(CommissionParty.REFERRER);
        if (customer == null || application == null || (!needsAgent && !needsReferrer)) {
            return;
        }
        attributions.find(sale.tenantId(), application.toUpperCase(Locale.ROOT), customer).ifPresent(found -> {
            if (needsAgent && found.agentUserId() != null && sameFranchise(found, sale.franchiseId())) {
                refs.put(CommissionParty.AGENT, found.agentUserId());
            }
            if (needsReferrer && found.referrerUserId() != null) {
                refs.put(CommissionParty.REFERRER, found.referrerUserId());
            }
        });
    }

    private static boolean sameFranchise(CustomerAttribution attribution, String saleFranchiseId) {
        return attribution.franchiseId() == null || attribution.franchiseId().equals(saleFranchiseId);
    }
}
