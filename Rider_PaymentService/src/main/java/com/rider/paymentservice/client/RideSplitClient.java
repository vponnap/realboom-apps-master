package com.rider.paymentservice.client;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.paymentservice.client.dto.RideSplitResponse;
import com.rider.paymentservice.config.RestClientConstants;
import com.rider.paymentservice.config.RideServiceProperties;
import com.rider.paymentservice.shared.PaymentCommonConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Optional;

/**
 * Reads a finished ride's fare split from Rider_RideService's internal API (service token, organization in
 * {@code X-Tenant-Id}). Empty when the ride service has no finished ride by that id; an outage is
 * {@link com.railcab.resilient.DownstreamUnavailableException}.
 */
@Component
@RequiredArgsConstructor
public class RideSplitClient {

    private final WebClient rideServiceWebClient;
    private final ResilientCaller rideResilientCaller;
    private final RideServiceProperties rideServiceProperties;

    public Optional<RideSplitResponse> splitOf(String rideId, String tenantId) {
        URI uri = UriComponentsBuilder.fromUriString(rideServiceProperties.getBaseUrl())
                .path(RestClientConstants.RIDE_SPLIT_PATH).buildAndExpand(rideId).toUri();
        try {
            return Optional.ofNullable(rideResilientCaller.callBlocking(() -> rideServiceWebClient.get().uri(uri)
                    .headers(h -> {
                        if (StringUtils.hasText(tenantId)) {
                            h.set(PaymentCommonConstants.TENANT_HEADER, tenantId);
                        }
                    })
                    .retrieve().bodyToMono(RideSplitResponse.class), Idempotency.SAFE));
        } catch (WebClientResponseException.NotFound e) {
            return Optional.empty();
        }
    }
}
