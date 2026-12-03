package com.railcab.franchise.domain.attribution;

import java.util.Optional;

/** Port of the customer attributions. Every read and write is filtered on the organization. */
public interface CustomerAttributionStore {

    Optional<CustomerAttribution> find(String tenantId, String applicationCode, String customerUserId);

    /**
     * Stores the attribution, or fills the empty fields of the stored one (a field already set is never overwritten, also when two
     * calls race), and returns what is stored afterwards.
     */
    CustomerAttribution upsert(CustomerAttribution attribution);
}
