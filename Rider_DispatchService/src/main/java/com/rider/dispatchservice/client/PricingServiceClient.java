package com.rider.dispatchservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.dispatchservice.client.dto.PricingGeoZone;
import com.rider.dispatchservice.client.dto.ResponseEnvelope;
import com.rider.dispatchservice.shared.constants.HttpHeaderConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Optional;

/**
 * HTTP client for Rider_PricingService, which owns the geo zones (airport, station ...). Dispatch reads them only to
 * order the airport queue. The call is a read, so it is SAFE (retried on transient failure) through a
 * {@link ResilientCaller}; the organization is sent explicitly as {@code X-Tenant-Id} because dispatch rounds also run
 * on consumer and scheduler threads that carry none.
 * <p>
 * Contract: {@code GET {PRICING_SERVICE_URL}/api/v1/internal/pricing/geo-zones?cityCode=..} with the service token,
 * answering the {@code {status, object, errorMsg}} envelope with the organization's active zones.
 */
@Component
@Slf4j
public class PricingServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    public PricingServiceClient(@Qualifier("pricingServiceWebClient") WebClient webClient,
                                @Qualifier("pricingResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    /**
     * The organization's geo zones in a city.
     *
     * @param cityCode the city; null for every zone of the organization
     * @param tenantId the organization; null to send none (shared zones only)
     * @return the zones; empty only when Pricing answered that there are none
     * @throws DownstreamUnavailableException when Pricing could not answer, or rejected the call (an answer dispatch
     *                                        cannot use is treated the same as no answer)
     */
    public List<PricingGeoZone> findGeoZones(String cityCode, String tenantId) {
        try {
            ResponseEnvelope<List<PricingGeoZone>> envelope = caller.callBlocking(() -> webClient.get()
                            .uri(uriBuilder -> uriBuilder
                                    .path(ClientConstants.PRICING_GEO_ZONES_PATH)
                                    .queryParamIfPresent(ClientConstants.PRICING_CITY_CODE_PARAM,
                                            Optional.ofNullable(cityCode))
                                    .build())
                            .headers(headers -> {
                                if (tenantId != null && !tenantId.isBlank()) {
                                    headers.set(HttpHeaderConstants.TENANT_HEADER, tenantId);
                                }
                            })
                            .retrieve()
                            .bodyToMono(new ParameterizedTypeReference<ResponseEnvelope<List<PricingGeoZone>>>() {}),
                    Idempotency.SAFE);
            return envelope != null && envelope.object() != null ? envelope.object() : List.of();
        } catch (WebClientResponseException e) {
            log.warn("Pricing service rejected the geo-zone list for city {}: {}", cityCode, e.getStatusCode());
            throw new DownstreamUnavailableException(ClientConstants.PRICING_DOWNSTREAM,
                    DownstreamUnavailableException.Reason.FAILED, e);
        }
    }
}
