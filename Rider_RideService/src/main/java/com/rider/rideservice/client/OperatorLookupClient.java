package com.rider.rideservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.CommonEnvelope;
import com.rider.rideservice.client.dto.OperatorLookups.OperatingModelAnswer;
import com.rider.rideservice.client.dto.OperatorLookups.OperatorAnswer;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * The two internal lookups behind a ride's operator, both with the shared service token: the organization's model from
 * Rider_UAM, and the franchise covering a place from Rider_FranchiseService. Both are reads, so {@link Idempotency#SAFE}.
 * An outage, and any error answer (a wrong service token, a refused request), surfaces as
 * {@link DownstreamUnavailableException} (503), never as an empty answer or a 500. The one exception is UAM answering 404 for
 * the organization: an organization UAM does not know has never chosen FRANCHISE, so it has no model (DIRECT). Neither service
 * calls this one, so there is no call cycle.
 */
@Component
public class OperatorLookupClient {

    private final WebClient uam;
    private final ResilientCaller uamCaller;
    private final WebClient franchise;
    private final ResilientCaller franchiseCaller;

    public OperatorLookupClient(@Qualifier("uamServiceWebClient") WebClient uam,
                                @Qualifier("uamResilientCaller") ResilientCaller uamCaller,
                                @Qualifier("franchiseServiceWebClient") WebClient franchise,
                                @Qualifier("franchiseResilientCaller") ResilientCaller franchiseCaller) {
        this.uam = uam;
        this.uamCaller = uamCaller;
        this.franchise = franchise;
        this.franchiseCaller = franchiseCaller;
    }

    /** The organization's model today (DIRECT or FRANCHISE); empty when UAM has none for it (or does not know it). */
    public Optional<String> operatingModel(String tenantId) {
        return modelAnswer(tenantId).map(OperatingModelAnswer::model);
    }

    /**
     * The IANA zone the organization's days are counted in, from the same UAM answer; empty when UAM names none (an older UAM) or
     * does not know the organization.
     *
     * @throws DownstreamUnavailableException when UAM cannot answer
     */
    public Optional<String> organizationTimeZone(String tenantId) {
        return modelAnswer(tenantId).map(OperatingModelAnswer::timeZone).filter(zone -> !zone.isBlank());
    }

    private Optional<OperatingModelAnswer> modelAnswer(String tenantId) {
        try {
            CommonEnvelope<OperatingModelAnswer> envelope = uamCaller.callBlocking(() -> uam.get()
                            .uri(OperatorClientConstants.OPERATING_MODEL_PATH, tenantId)
                            .retrieve()
                            .bodyToMono(new ParameterizedTypeReference<CommonEnvelope<OperatingModelAnswer>>() {}),
                    Idempotency.SAFE);
            return Optional.ofNullable(envelope).map(CommonEnvelope::responseObject);
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return Optional.empty();
            }
            throw unavailable(OperatorClientConstants.UAM_DOWNSTREAM, e);
        }
    }

    /** The franchise covering the place for the application; empty when none does. */
    public Optional<OperatorAnswer> coveringFranchise(String tenantId, String applicationCode, String locationId) {
        return coveringFranchise(tenantId, applicationCode, locationId, null, null);
    }

    /**
     * The franchise covering the sale: with the pickup point, Rider_FranchiseService first tries the most specific place containing
     * it (a ward inside the city), then {@code locationId} (the city's place, may be null when the city is not linked to one).
     * Empty when none covers it.
     */
    public Optional<OperatorAnswer> coveringFranchise(String tenantId, String applicationCode, String locationId, Double lat, Double lng) {
        try {
            CommonEnvelope<OperatorAnswer> envelope = franchiseCaller.callBlocking(() -> franchise.get()
                            .uri(builder -> builder.path(OperatorClientConstants.OPERATOR_PATH)
                                    .queryParam(OperatorClientConstants.PARAM_TENANT_ID, tenantId)
                                    .queryParam(OperatorClientConstants.PARAM_APPLICATION_CODE, applicationCode)
                                    .queryParamIfPresent(OperatorClientConstants.PARAM_LOCATION_ID, Optional.ofNullable(locationId))
                                    .queryParamIfPresent(OperatorClientConstants.PARAM_LAT, Optional.ofNullable(lat))
                                    .queryParamIfPresent(OperatorClientConstants.PARAM_LNG, Optional.ofNullable(lng))
                                    .build())
                            .retrieve()
                            .bodyToMono(new ParameterizedTypeReference<CommonEnvelope<OperatorAnswer>>() {}),
                    Idempotency.SAFE);
            return Optional.ofNullable(envelope).map(CommonEnvelope::responseObject).filter(OperatorAnswer::covered);
        } catch (WebClientResponseException e) {
            throw unavailable(OperatorClientConstants.FRANCHISE_DOWNSTREAM, e);
        }
    }

    private static DownstreamUnavailableException unavailable(String downstream, WebClientResponseException e) {
        return new DownstreamUnavailableException(downstream, DownstreamUnavailableException.Reason.FAILED, e);
    }
}
