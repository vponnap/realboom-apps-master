package com.rider.rideservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.CommonEnvelope;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitAnswer;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitRequest;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Asks Rider_FranchiseService how a ride's fare is split by the commission plan in force (the one rule for the platform's
 * share, docs/OPERATING_MODEL_DESIGN.md section 6), with the shared service token. A calculation that books nothing, so
 * {@link Idempotency#SAFE}. No plan in force is an empty answer; an outage or any other error answer is
 * {@link DownstreamUnavailableException}. The franchise service never calls Ride, so there is no cycle.
 */
@Component
public class SaleSplitClient {

    private final WebClient franchise;
    private final ResilientCaller caller;

    public SaleSplitClient(@Qualifier("franchiseServiceWebClient") WebClient franchise,
                           @Qualifier("franchiseResilientCaller") ResilientCaller caller) {
        this.franchise = franchise;
        this.caller = caller;
    }

    /** The split, or empty when the organization has no commission plan in force for the ride. */
    public Optional<SplitAnswer> split(SplitRequest request) {
        try {
            CommonEnvelope<SplitAnswer> envelope = caller.callBlocking(() -> franchise.post()
                            .uri(OperatorClientConstants.SALE_SPLIT_PATH)
                            .bodyValue(Map.of(OperatorClientConstants.REQUEST_OBJECT_FIELD, request))
                            .retrieve()
                            .bodyToMono(new ParameterizedTypeReference<CommonEnvelope<SplitAnswer>>() {}),
                    Idempotency.SAFE);
            return Optional.ofNullable(envelope).map(CommonEnvelope::responseObject);
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return Optional.empty();
            }
            throw new DownstreamUnavailableException(OperatorClientConstants.FRANCHISE_DOWNSTREAM,
                    DownstreamUnavailableException.Reason.FAILED, e);
        }
    }
}
