package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.rule.ScopeLevel;

/**
 * How one sale is split (docs/OPERATING_MODEL_DESIGN.md, section 6): the one place that answers "what is the platform's share
 * and what goes to the provider". The services that settle sales (ride wallet settlement, payments, earnings) ask it instead
 * of keeping their own percentages. It only calculates; nothing is booked.
 */
public interface SaleSplitUseCase {

    /**
     * A sale to split. {@code franchiseId} is the franchise operating it, null for a sale the organization runs itself (DIRECT):
     * the plan is then the organization's city, vertical or platform plan. {@code providerUserId} is the provider (the driver): when
     * they are an active DRIVER member of a franchise for the vertical, that franchise's plan applies instead (D9).
     */
    record SaleQuery(String tenantId, String franchiseId, String vertical, String cityCode, BigDecimal gross, LocalDate occurredOn,
                     String eventType, String providerUserId) {

        /** A sale with no provider named: the franchise named is the one whose plan applies. */
        public SaleQuery(String tenantId, String franchiseId, String vertical, String cityCode, BigDecimal gross, LocalDate occurredOn,
                         String eventType) {
            this(tenantId, franchiseId, vertical, cityCode, gross, occurredOn, eventType, null);
        }

        /** A sale with no event type: the plan is chosen without the event-type tier. */
        public SaleQuery(String tenantId, String franchiseId, String vertical, String cityCode, BigDecimal gross, LocalDate occurredOn) {
            this(tenantId, franchiseId, vertical, cityCode, gross, occurredOn, null);
        }
    }

    /** One party's share of the sale. */
    record Share(CommissionParty party, BigDecimal amount) {
    }

    /**
     * The split: the plan that decided it (with the level of the rule it came from), the GST part and every party's share. The
     * shares and the GST add up to the gross. {@code platformFee} and {@code providerShare} are the PLATFORM and PROVIDER shares
     * (zero when the plan has none). {@code franchiseId} is the franchise the sale was split for (the driver's own, else the one named; null: company-run).
     */
    record Split(String planId, int planVersion, ScopeLevel scopeLevel, BigDecimal gross, BigDecimal gst, List<Share> shares,
                 BigDecimal platformFee, BigDecimal providerShare, String franchiseId) {

        /** A split that does not say which franchise it was made for. */
        public Split(String planId, int planVersion, ScopeLevel scopeLevel, BigDecimal gross, BigDecimal gst, List<Share> shares,
                     BigDecimal platformFee, BigDecimal providerShare) {
            this(planId, planVersion, scopeLevel, gross, gst, shares, platformFee, providerShare, null);
        }
    }

    /**
     * @throws com.railcab.franchise.domain.FranchiseException NOT_FOUND when no commission plan is in force for the sale, INVALID
     *         for a missing organization, vertical or day, or an amount of zero or less
     */
    Split split(SaleQuery query);
}
