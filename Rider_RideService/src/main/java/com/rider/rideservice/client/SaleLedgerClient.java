package com.rider.rideservice.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.SaleLedgerDtos.PostingRequest;
import java.util.Set;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Books a finished ride's sale to Rider_FranchiseService's commission ledger, with the shared service token. The ledger stores
 * an event id once, so a repeat is harmless and the call is {@link Idempotency#SAFE}. With a payment the franchise service also
 * books it as one Wallet journal with every party's share. The franchise service never calls Ride, so there is no cycle.
 */
@Component
public class SaleLedgerClient {

    /** What became of the sale. */
    public enum Outcome {
        /** Booked now, or booked before under the same event id. */
        BOOKED,
        /** A real answer that a repeat will not change by itself: no plan in force (404) or a refused sale (400, 409). */
        REFUSED,
        /** The wallet refused the payment for good (the rider cannot pay, or their wallet is frozen), or the sale was reversed. */
        SALE_REFUSED,
        /**
         * A posting that carried a payment came back without {@code SALE_BOOKED} (for example {@code SALES_JOURNAL_DISABLED}, or a
         * status this client does not know): nobody was charged, so the sale is not paid and must be tried again later.
         */
        NOT_BOOKED
    }

    /** Answers about the sale itself: invalid or refused (400), no plan or franchise (404), conflict (409), unprocessable (422). */
    private static final Set<Integer> REFUSALS = Set.of(400, 404, 409, 422);

    private final WebClient franchise;
    private final ResilientCaller caller;

    public SaleLedgerClient(@Qualifier("franchiseServiceWebClient") WebClient franchise,
                            @Qualifier("franchiseResilientCaller") ResilientCaller caller) {
        this.franchise = franchise;
        this.caller = caller;
    }

    /** @throws DownstreamUnavailableException when the franchise service cannot answer or fails (5xx) */
    public Outcome post(PostingRequest request) {
        try {
            JsonNode answer = caller.callBlocking(() -> franchise.post()
                    .uri(OperatorClientConstants.LEDGER_POSTING_PATH)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            String wallet = answer == null ? null : answer.path(OperatorClientConstants.RESPONSE_OBJECT_FIELD)
                    .path(OperatorClientConstants.WALLET_FIELD).asText(null);
            return outcomeOf(wallet, request.payment() != null);
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == 409
                    && e.getResponseBodyAsString().contains(OperatorClientConstants.SALE_REFUSED_CODE)) {
                return Outcome.SALE_REFUSED;
            }
            // 401/403 (a token problem) and the rest are not answers about the sale: treated as an outage
            if (REFUSALS.contains(e.getStatusCode().value())) {
                return Outcome.REFUSED;
            }
            throw new DownstreamUnavailableException(OperatorClientConstants.FRANCHISE_DOWNSTREAM,
                    DownstreamUnavailableException.Reason.FAILED, e);
        }
    }

    /**
     * Reads the answer's {@code wallet} status. A sale that carried a payment is paid only when the Wallet journal was booked
     * ({@code SALE_BOOKED}); any other answer, including {@code SALES_JOURNAL_DISABLED} and statuses this client does not know,
     * leaves it unpaid. Without a payment (sales journal off here) the ledger booking is all that was asked for, as before.
     */
    static Outcome outcomeOf(String wallet, boolean paymentSent) {
        if (OperatorClientConstants.SALE_REVERSED.equals(wallet)) {
            return Outcome.SALE_REFUSED;
        }
        if (!paymentSent) {
            return Outcome.BOOKED;
        }
        return OperatorClientConstants.SALE_BOOKED.equals(wallet) ? Outcome.BOOKED : Outcome.NOT_BOOKED;
    }
}
