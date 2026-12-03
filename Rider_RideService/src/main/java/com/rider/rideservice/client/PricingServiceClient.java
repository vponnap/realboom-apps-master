package com.rider.rideservice.client;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.LongPickupFeeRequest;
import com.rider.rideservice.client.dto.LongPickupFeeResponse;
import com.rider.rideservice.client.dto.PricingEstimateRequest;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.client.dto.PricingQuoteVerifyRequest;
import com.rider.rideservice.client.dto.PricingQuoteVerifyResponse;
import com.rider.rideservice.client.dto.ResponseEnvelope;
import com.rider.rideservice.client.dto.WaitingRateResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Outbound client for the Pricing microservice.
 *
 * CONTRACT (reconciled against the actual Rider_PricingService build):
 *   POST /internal/pricing/estimate
 *       body:  PricingEstimateRequest (distanceKm/durationMinutes are required — resolve
 *              them via LocationServiceClient.getRoute() before calling this)
 *       resp:  ResponseEnvelope&lt;PricingEstimateResponse&gt; — Pricing wraps every
 *              response in {status, object, errorMsg}, same as Location/Dispatch.
 *   POST /internal/pricing/quote/verify
 *       body:  PricingQuoteVerifyRequest (quoteToken, vehicleType, pickupLat, pickupLng)
 *       resp:  ResponseEnvelope&lt;PricingQuoteVerifyResponse&gt;
 *   POST /internal/pricing/long-pickup-fee
 *       body:  LongPickupFeeRequest (cityCode, vehicleType, pickupDistanceKm)
 *       resp:  ResponseEnvelope&lt;LongPickupFeeResponse&gt; (fee, freeKm, perKmFee, maxFee)
 *
 * Default base URL: http://localhost:9114/api/v1 (env: PRICING_SERVICE_URL).
 *
 * Uses a WebFlux WebClient wrapped in a {@link ResilientCaller} (timeout, bulkhead, circuit breaker,
 * retry) and called synchronously — this service's controllers are plain blocking endpoints. Both
 * calls are pure computations/reads, so they are {@link Idempotency#SAFE} (the long-pickup fee too: it computes
 * a fee and stores nothing, Ride applies it once).
 *
 * An outage surfaces as {@link com.railcab.resilient.DownstreamUnavailableException}; it is never
 * swallowed here. Callers decide whether to degrade (ride creation) or fail (quote verification).
 */
@Component
public class PricingServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    @Autowired
    public PricingServiceClient(@Qualifier("pricingServiceWebClient") WebClient webClient,
                                @Qualifier("pricingResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    /**
     * @throws com.railcab.resilient.DownstreamUnavailableException if Pricing timed out, kept failing,
     *         its circuit is open or the bulkhead is full.
     */
    public PricingEstimateResponse estimate(PricingEstimateRequest request) {
        ResponseEnvelope<PricingEstimateResponse> envelope = caller.callBlocking(() -> webClient.post()
                        .uri(PricingClientConstants.ESTIMATE_PATH)
                        .bodyValue(request)
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<PricingEstimateResponse>>() {}),
                Idempotency.SAFE);
        return envelope != null ? envelope.object() : null;
    }

    /**
     * Backs {@link com.rider.rideservice.service.RideService#verifyQuote(String, String)}.
     *
     * @throws com.railcab.resilient.DownstreamUnavailableException if Pricing could not answer
     *         (mapped to 503 by the global exception handler).
     */
    public PricingQuoteVerifyResponse verifyQuote(PricingQuoteVerifyRequest request) {
        ResponseEnvelope<PricingQuoteVerifyResponse> envelope = caller.callBlocking(() -> webClient.post()
                        .uri(PricingClientConstants.QUOTE_VERIFY_PATH)
                        .bodyValue(request)
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<PricingQuoteVerifyResponse>>() {}),
                Idempotency.SAFE);
        return envelope != null ? envelope.object() : null;
    }

    /**
     * The long-pickup fee for an assigned driver's distance. A pure computation on Pricing's side (nothing stored), so
     * repeating it is safe; Ride applies the fee to the ride once.
     *
     * @return the fee answer, or null when Pricing answered with an empty body
     * @throws com.railcab.resilient.DownstreamUnavailableException if Pricing could not answer
     */
    public LongPickupFeeResponse longPickupFee(LongPickupFeeRequest request) {
        ResponseEnvelope<LongPickupFeeResponse> envelope = caller.callBlocking(() -> webClient.post()
                        .uri(PricingClientConstants.LONG_PICKUP_FEE_PATH)
                        .bodyValue(request)
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<LongPickupFeeResponse>>() {}),
                Idempotency.SAFE);
        return envelope != null ? envelope.object() : null;
    }

    /**
     * The waiting charge per minute of a city and vehicle type ({@code GET /internal/pricing/waiting-rate}), read when
     * the driver arrives at pickup. A read, so it is retried like the other calls.
     *
     * @param cityCode    the ride's city, may be null (Pricing then uses the default card)
     * @param vehicleType the ride's vehicle type
     * @return the answer, or null when Pricing answered with an empty body
     * @throws com.railcab.resilient.DownstreamUnavailableException if Pricing could not answer
     */
    public WaitingRateResponse waitingRate(String cityCode, String vehicleType) {
        ResponseEnvelope<WaitingRateResponse> envelope = caller.callBlocking(() -> webClient.get()
                        .uri(uri -> {
                            uri.path(PricingClientConstants.WAITING_RATE_PATH)
                                    .queryParam(PricingClientConstants.PARAM_VEHICLE_TYPE, vehicleType);
                            if (cityCode != null && !cityCode.isBlank()) {
                                uri.queryParam(PricingClientConstants.PARAM_CITY_CODE, cityCode);
                            }
                            return uri.build();
                        })
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<WaitingRateResponse>>() {}),
                Idempotency.SAFE);
        return envelope != null ? envelope.object() : null;
    }
}
