package com.railcab.ims.valuation;

import java.util.Optional;

/** Store-agnostic port. Small reference config, dual-adapted for consistency with the rest of the platform. */
public interface CostMethodPolicyRepository {
    CostMethodPolicy save(CostMethodPolicy policy);

    Optional<CostMethodPolicy> findByLegalEntityId(String legalEntityId);
}
