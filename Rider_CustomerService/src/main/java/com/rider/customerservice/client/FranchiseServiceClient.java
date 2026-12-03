package com.rider.customerservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Outbound client for Rider_FranchiseService's internal API (service token only). Account deletion asks it to detach the
 * customer from their demand votes ("Ask for service here"), so a deleted account leaves no user id behind; the votes keep
 * counting anonymously. The call is idempotent, so {@link Idempotency#SAFE} to repeat. The franchise service never calls this
 * service, so there is no cycle.
 *
 * <p>An outage, and any error answer, surfaces as {@link DownstreamUnavailableException}: deletion then stops rather than
 * leave the votes behind.
 */
@Component
public class FranchiseServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    public FranchiseServiceClient(@Qualifier("franchiseServiceWebClient") WebClient webClient,
                                  @Qualifier("franchiseResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    /** Detaches the account from its demand votes in every organization. */
    public void eraseDemandVotes(String userId) {
        try {
            caller.callBlocking(() -> webClient.post()
                    .uri(ClientConstants.FRANCHISE_DEMAND_ERASURE_PATH)
                    .bodyValue(Map.of(ClientConstants.REQUEST_OBJECT_FIELD, Map.of(ClientConstants.USER_ID_FIELD, userId)))
                    .retrieve()
                    .toBodilessEntity(), Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            throw new DownstreamUnavailableException(ClientConstants.FRANCHISE_DOWNSTREAM, DownstreamUnavailableException.Reason.FAILED, e);
        }
    }
}
