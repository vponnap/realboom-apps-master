package com.rider.rideservice.client.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rider.rideservice.shared.Money;
import java.time.LocalDate;

/** The ledger posting call of Rider_FranchiseService ({@code POST /api/v1/franchise/internal/ledger/postings}). */
public final class SaleLedgerDtos {

    private SaleLedgerDtos() {
    }

    /**
     * How the ride was paid, so the franchise service books it as one Wallet journal with every party's share
     * (docs/OPERATING_MODEL_DESIGN.md, section 6): {@code WALLET} (from the rider's wallet, {@code payerUserId}), {@code GATEWAY}
     * or {@code CASH} (kept by the driver). {@code channel} says how a CASH sale reached the driver: {@code CASH} or {@code UPI}
     * (paid to the driver's own UPI id); null for the other sources.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Payment(String source, String payerUserId, String channel) {

        /** A payment with no collection channel (wallet and gateway sales). */
        public Payment(String source, String payerUserId) {
            this(source, payerUserId, null);
        }
    }

    /**
     * One finished ride as a sale. {@code franchiseId} is null for a company-run ride; {@code providerUserId} is the driver the
     * PROVIDER share is booked to; {@code payment} is null when the sale journal is off. The day is ISO text ({@code YYYY-MM-DD})
     * because this client's JSON encoder would write a date as an array. {@code customerUserId} is the rider: the franchise service
     * books the AGENT and REFERRER shares to whoever brought that customer in (docs/FRANCHISE_PLAN.md, step 6, decision D6).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PostingRequest(String tenantId, String franchiseId, String eventId, String eventType, String vertical,
                                 Money gross, String occurredOn, String providerUserId, String cityCode,
                                 Payment payment, String customerUserId) {

        public static PostingRequest of(String tenantId, String franchiseId, String eventId, String eventType, String vertical,
                                        Money gross, LocalDate day, String providerUserId, String cityCode) {
            return of(tenantId, franchiseId, eventId, eventType, vertical, gross, day, providerUserId, cityCode, null, null);
        }

        public static PostingRequest of(String tenantId, String franchiseId, String eventId, String eventType, String vertical,
                                        Money gross, LocalDate day, String providerUserId, String cityCode,
                                        Payment payment, String customerUserId) {
            return new PostingRequest(tenantId, franchiseId, eventId, eventType, vertical, gross, day.toString(),
                    providerUserId, cityCode, payment, customerUserId);
        }
    }
}
