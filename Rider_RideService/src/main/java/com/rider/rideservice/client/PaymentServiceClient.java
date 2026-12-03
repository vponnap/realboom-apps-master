package com.rider.rideservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.DirectCollectionRequest;
import java.util.Set;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Records a direct collection (a cash or UPI fare paid to the driver) in Rider_PaymentService, with the shared service token and the
 * ride's organization. The payment service stores one record per ride, so a repeat after an unknown outcome is harmless and the
 * call is {@link Idempotency#SAFE}. Called only from a background job, never on a request path: the payment service calls this
 * service on its own request paths, so a synchronous call back would make a cycle.
 */
@Component
public class PaymentServiceClient {

    /** What became of the record. */
    public enum Outcome {
        /** Recorded now, or recorded before for the same ride. */
        RECORDED,
        /** A real answer that a repeat will not change by itself (invalid, conflicting or unprocessable). */
        REFUSED
    }

    /** Answers about the record itself: invalid (400), not found (404), conflict (409), unprocessable (422). */
    private static final Set<Integer> REFUSALS = Set.of(400, 404, 409, 422);

    private final WebClient payment;
    private final ResilientCaller caller;

    public PaymentServiceClient(@Qualifier("paymentServiceWebClient") WebClient payment,
                                @Qualifier("paymentResilientCaller") ResilientCaller caller) {
        this.payment = payment;
        this.caller = caller;
    }

    /**
     * @param tenantId the ride's organization (sent as {@code X-Tenant-Id}); may be null for a ride without one, which the payment
     *                 service refuses
     * @throws DownstreamUnavailableException when the payment service cannot answer or fails (5xx, 401, 403)
     */
    public Outcome recordDirectCollection(String tenantId, DirectCollectionRequest request) {
        try {
            caller.callBlocking(() -> payment.post()
                    .uri(PaymentClientConstants.DIRECT_COLLECTIONS_PATH)
                    .headers(h -> {
                        if (tenantId != null && !tenantId.isBlank()) {
                            h.set(PaymentClientConstants.TENANT_HEADER, tenantId);
                        }
                    })
                    .bodyValue(request)
                    .retrieve()
                    .toBodilessEntity(), Idempotency.SAFE);
            return Outcome.RECORDED;
        } catch (WebClientResponseException e) {
            if (REFUSALS.contains(e.getStatusCode().value())) {
                return Outcome.REFUSED;
            }
            // 401/403 (a token problem) and the rest are not answers about the record: treated as an outage
            throw new DownstreamUnavailableException(PaymentClientConstants.PAYMENT_DOWNSTREAM,
                    DownstreamUnavailableException.Reason.FAILED, e);
        }
    }
}
