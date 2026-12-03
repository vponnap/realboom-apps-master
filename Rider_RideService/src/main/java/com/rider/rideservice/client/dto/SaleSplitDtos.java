package com.rider.rideservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.rider.rideservice.shared.Money;
import java.time.LocalDate;

/** The sale-split call of Rider_FranchiseService ({@code POST /api/v1/franchise/internal/sales/splits}). */
public final class SaleSplitDtos {

    private SaleSplitDtos() {
    }

    /**
     * The ride as a sale: its organization, its operating franchise (null for a company-run ride), the fare, and the day as ISO
     * text ({@code YYYY-MM-DD}): sent as text because this client's JSON encoder would write a date as an array. {@code eventType} is
     * the event the ride is booked to the ledger as, so the split uses the same plan as the booking; {@code providerUserId} is the
     * driver: when the driver belongs to a franchise, that franchise's plan applies instead of the pickup franchise's (D9).
     */
    public record SplitRequest(String tenantId, String franchiseId, String vertical, String cityCode, Money gross,
                               String occurredOn, String eventType, String providerUserId) {

        /** A sale with no event type and no provider. */
        public static SplitRequest on(String tenantId, String franchiseId, String vertical, String cityCode, Money gross,
                                      LocalDate day) {
            return on(tenantId, franchiseId, vertical, cityCode, gross, day, null, null);
        }

        public static SplitRequest on(String tenantId, String franchiseId, String vertical, String cityCode, Money gross,
                                      LocalDate day, String eventType, String providerUserId) {
            return new SplitRequest(tenantId, franchiseId, vertical, cityCode, gross, day.toString(), eventType, providerUserId);
        }
    }

    /** The parts of the answer the ride needs: who decided it, and the provider's (driver's) share and the platform's. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SplitAnswer(String planId, int planVersion, String scopeLevel, Money gross, Money platformFee,
                              Money providerShare) {
    }
}
