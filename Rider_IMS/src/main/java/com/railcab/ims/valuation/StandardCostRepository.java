package com.railcab.ims.valuation;

import java.util.Optional;

public interface StandardCostRepository {
    StandardCost save(StandardCost standardCost);

    Optional<StandardCost> findByItemIdAndLegalEntityId(String itemId, String legalEntityId);
}
