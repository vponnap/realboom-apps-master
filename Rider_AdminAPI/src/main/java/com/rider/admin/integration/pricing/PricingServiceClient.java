package com.rider.admin.integration.pricing;

import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.fare.model.FareConfig;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import reactor.core.publisher.Mono;
import com.rider.admin.shared.exception.riderException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Rider_PricingService's service-authenticated admin fare-config API
 * (/api/v1/internal/admin/fare-configs). Response vehicleRates are keyed by VehicleType enum name
 * (BIKE, AUTO, CAB_ECONOMY, CAB_PREMIUM, BATTERY_CAB) -- the same keys Admin's FareConfig uses.
 * Also the manual zone surges Pricing owns on its geo zones (/api/v1/internal/pricing/geo-zones/**, envelope
 * {status, object, errorMsg}). Reads are retried; writes are not (no idempotency key). An outage is a 503.
 */
@Component
public class PricingServiceClient {


    private static final ParameterizedTypeReference<PricingEnvelope<List<PricingZoneSurge>>> SURGE_LIST =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<PricingEnvelope<PricingZoneSurge>> SURGE_ONE =
            new ParameterizedTypeReference<>() { };

    private final WebClient webClient;
    private final ResilientCaller caller;

    public PricingServiceClient(@Qualifier("pricingServiceWebClient") WebClient webClient, ResilientCallers callers) {
        this.webClient = webClient;
        this.caller = callers.get(DownstreamDefaults.PRICING);
    }

    public Optional<FareConfig> findActive() {
        try {
            return Optional.ofNullable(caller.callBlocking(() -> webClient.get().uri(IntegrationConstants.PRICING_ACTIVE_FARE_CONFIG_PATH)
                    .retrieve().bodyToMono(FareConfig.class), com.railcab.resilient.Idempotency.SAFE));
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return Optional.empty();
            }
            throw InternalApiErrors.translate(IntegrationConstants.PRICING_SERVICE, e);
        } catch (com.railcab.resilient.DownstreamUnavailableException e) {
            throw InternalApiErrors.unavailable(IntegrationConstants.PRICING_SERVICE, e);
        }
    }

    /** Creates {@code config} as the new, only active config (Pricing deactivates the rest in one transaction). */
    public FareConfig createActive(FareConfig config) {
        Map<String, Object> body = new HashMap<>();
        body.put("vehicleRates", config.getVehicleRates());
        body.put("surgeSettings", config.getSurgeSettings());
        body.put("createdBy", config.getCreatedBy());
        return InternalApiErrors.post(IntegrationConstants.PRICING_SERVICE, caller, () -> webClient.post().uri(IntegrationConstants.PRICING_FARE_CONFIGS_PATH)
                .bodyValue(body).retrieve().bodyToMono(FareConfig.class));
    }

    /** Zones of the caller's organization with a manual surge that has not expired. */
    public List<PricingZoneSurge> listZoneSurges() {
        PricingEnvelope<List<PricingZoneSurge>> envelope = surgeCall(Idempotency.SAFE,
                () -> webClient.get().uri(IntegrationConstants.PRICING_ZONE_SURGES_PATH).retrieve().bodyToMono(SURGE_LIST));
        return envelope == null || envelope.object() == null ? List.of() : envelope.object();
    }

    /** Sets or replaces a zone's manual surge in Pricing (zoneId = Pricing geo-zone id). Not retried. */
    public PricingZoneSurge setZoneSurge(String zoneId, BigDecimal multiplier, Instant expiresAt, String setBy) {
        Map<String, Object> body = new HashMap<>();
        body.put("multiplier", multiplier);
        body.put("expiresAt", expiresAt == null ? null : expiresAt.toString());
        body.put("setBy", setBy);
        PricingEnvelope<PricingZoneSurge> envelope = surgeCall(Idempotency.UNSAFE,
                () -> webClient.put().uri(IntegrationConstants.PRICING_ZONE_SURGE_PATH, zoneId).bodyValue(body)
                        .retrieve().bodyToMono(SURGE_ONE));
        return envelope == null ? null : envelope.object();
    }

    /** Removes a zone's manual surge in Pricing. Not retried. */
    public void clearZoneSurge(String zoneId) {
        surgeCall(Idempotency.UNSAFE, () -> webClient.delete().uri(IntegrationConstants.PRICING_ZONE_SURGE_PATH, zoneId)
                .retrieve().bodyToMono(SURGE_ONE));
    }

    /**
     * Runs a zone-surge call. Pricing answers 403 when the zone is shared and the caller's organization may not change
     * it: that is the admin's scope, not a credential problem (a bad service token is a 401), so it stays a 403.
     */
    private <T> T surgeCall(Idempotency idempotency, Supplier<Mono<T>> request) {
        try {
            return caller.callBlocking(request, idempotency);
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.FORBIDDEN.value()) {
                throw new riderException(IntegrationConstants.PRICING_ZONE_FORBIDDEN_MESSAGE, HttpStatus.FORBIDDEN);
            }
            throw InternalApiErrors.translate(IntegrationConstants.PRICING_SERVICE, e);
        } catch (DownstreamUnavailableException e) {
            throw InternalApiErrors.unavailable(IntegrationConstants.PRICING_SERVICE, e);
        }
    }
}
