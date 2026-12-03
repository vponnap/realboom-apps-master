package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.FloatTerms;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.PartnerFloat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Terms of partner floats (alert threshold, credit-limit provenance) and the below-alert list. Every read filters on the organization. */
public interface FloatTermsRepository {

    /** @return the terms of a float of this organization, if any were set */
    Optional<FloatTerms> find(String tenantId, UUID accountId);

    /** Sets (or clears, with null) the alert threshold of a float, creating the terms row when needed. */
    void saveAlertThreshold(String tenantId, UUID accountId, Money threshold, Instant now);

    /** Records who set the credit limit now, and why, creating the terms row when needed. */
    void recordCreditLimit(String tenantId, UUID accountId, String setBy, String reason, Instant now);

    /** @return one page of the organization's ACTIVE floats whose balance is below their alert threshold, lowest balance first */
    List<PartnerFloat> belowAlert(String tenantId, int offset, int limit);

    /** @return how many floats of the organization are below their alert threshold */
    long countBelowAlert(String tenantId);
}
