package com.matrimonial.api.service.franchise;


import com.matrimonial.api.util.Money;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matrimonial.api.config.FranchiseClientProperties;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.util.ServiceCallConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.time.LocalDate;

/**
 * Books a business event to Rider_FranchiseService's commission ledger (its internal API, service token only). The call carries
 * the event id, which the ledger honours, so repeating it after a timeout stores nothing twice and the call may be retried.
 * An outage or a refusal (for example no commission plan yet) surfaces as {@code DownstreamUnavailableException}.
 */
@Component
public class FranchiseLedgerClient {

    private static final Logger log = LoggerFactory.getLogger(FranchiseLedgerClient.class);

    /**
     * How the sale was paid, so the franchise service can book it as one Wallet journal with every party's share: the success fee
     * is paid in cash to the agent and recorded by hand ({@code OFFLINE}, {@code payerUserId} = the agent who collected it).
     */
    public record Payment(String source, String payerUserId) {
    }

    /**
     * The event to share; mirrors the ledger endpoint's request. {@code customerUserId} is the buyer: when no agent is named the
     * franchise service books the AGENT and REFERRER shares to whoever brought that customer in (null: not looked up).
     */
    public record Posting(String tenantId, String franchiseId, String eventId, String eventType, String vertical, Money gross,
                          LocalDate occurredOn, String agentUserId, Payment payment, String customerUserId) {

        /** A posting that names no customer. */
        public Posting(String tenantId, String franchiseId, String eventId, String eventType, String vertical, Money gross,
                       LocalDate occurredOn, String agentUserId, Payment payment) {
            this(tenantId, franchiseId, eventId, eventType, vertical, gross, occurredOn, agentUserId, payment, null);
        }
    }

    /**
     * What the ledger stored, and {@code wallet}: what became of the Wallet booking ({@code SALE_BOOKED} is the only value that
     * means a sale sent with a payment was booked).
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PostingResult(boolean duplicate, int entries, String wallet) {

        /** A result without a wallet status (a posting sent without a payment). */
        public PostingResult(boolean duplicate, int entries) {
            this(duplicate, entries, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(PostingResult responseObject) {
    }

    /**
     * A refund of a posted sale; mirrors the ledger reversal endpoint's request. {@code eventId} is the sale's, {@code refundEventId}
     * the refund's own (the idempotency key), {@code amount} what the buyer got back.
     */
    public record Reversal(String tenantId, String eventId, String refundEventId, String vertical, Money amount) {
    }

    /** What the ledger did with a refund: stored now or before, and whether Wallet gave it back (SALE_REFUNDED) or only the ledger. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReversalResult(boolean duplicate, int entries, String wallet) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ReversalEnvelope(ReversalResult responseObject) {
    }

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final String serviceToken;

    public FranchiseLedgerClient(FranchiseClientProperties properties, InternalServiceProperties internal,
                                 @LoadBalanced WebClient.Builder loadBalanced) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        boolean explicit = StringUtils.hasText(properties.getBaseUrl());
        String baseUrl = explicit ? properties.getBaseUrl() : properties.getDiscoveryUrl();
        this.webClient = (explicit ? WebClient.builder() : loadBalanced.clone()).baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = new ResilientCaller(FranchiseMatrimonyConstants.LEDGER_CALLER, ResilienceProfile.defaults().withCallTimeout(timeout));
        this.serviceToken = internal.getServiceToken();
    }

    /**
     * Books the event; returns what the ledger stored. A posting that carries a payment counts as booked only when the answer is
     * {@code SALE_BOOKED}: any other answer ({@code SALES_JOURNAL_DISABLED}, {@code SALE_REVERSED}, a commission status, or none)
     * throws {@link SaleNotBookedException}, so the caller keeps the sale pending and retries.
     */
    public PostingResult post(Posting posting) {
        if (!StringUtils.hasText(serviceToken)) {
            throw new IllegalStateException("app.internal.service-token (RIDER_INTERNAL_SERVICE_TOKEN) is not set, so the franchise ledger cannot be called");
        }
        Envelope envelope;
        try {
            // Keyed by the event id on the callee's side, so a repeat is harmless and the call may be retried.
            envelope = caller.callBlocking(() -> webClient.post()
                    .uri(FranchiseMatrimonyConstants.LEDGER_POSTINGS_PATH)
                    .header(ServiceCallConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .header(ServiceCallConstants.IDEMPOTENCY_KEY_HEADER, posting.eventId())
                    .bodyValue(posting)
                    .retrieve().bodyToMono(Envelope.class), Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            log.warn("franchise.ledger.rejected path={} status={}", FranchiseMatrimonyConstants.LEDGER_POSTINGS_PATH, e.getStatusCode().value());
            throw new DownstreamUnavailableException(FranchiseMatrimonyConstants.LEDGER_CALLER, DownstreamUnavailableException.Reason.FAILED, e);
        }
        if (envelope == null || envelope.responseObject() == null) {
            throw new DownstreamUnavailableException(FranchiseMatrimonyConstants.LEDGER_CALLER, DownstreamUnavailableException.Reason.FAILED, null);
        }
        return requireBooked(posting, envelope.responseObject());
    }

    /** With a payment, only {@code SALE_BOOKED} means the Wallet journal was booked; without one the ledger answer is enough. */
    static PostingResult requireBooked(Posting posting, PostingResult result) {
        if (posting.payment() != null && !FranchiseMatrimonyConstants.WALLET_SALE_BOOKED.equals(result.wallet())) {
            log.warn("franchise.ledger.sale-not-booked eventId={} wallet={}", posting.eventId(), result.wallet());
            throw new SaleNotBookedException(posting.eventId(), result.wallet());
        }
        return result;
    }

    /**
     * Gives back the refunded part of a posted sale (every party's share in proportion, done by the franchise service). Keyed by the
     * refund event id, so a repeat after a timeout books nothing twice and the call may be retried. An outage or a refusal (for
     * example a person already spent their share) surfaces as {@code DownstreamUnavailableException}.
     */
    public ReversalResult reverse(Reversal reversal) {
        if (!StringUtils.hasText(serviceToken)) {
            throw new IllegalStateException("app.internal.service-token (RIDER_INTERNAL_SERVICE_TOKEN) is not set, so the franchise ledger cannot be called");
        }
        ReversalEnvelope envelope;
        try {
            envelope = caller.callBlocking(() -> webClient.post()
                    .uri(FranchiseMatrimonyConstants.LEDGER_REVERSALS_PATH)
                    .header(ServiceCallConstants.SERVICE_TOKEN_HEADER, serviceToken)
                    .header(ServiceCallConstants.IDEMPOTENCY_KEY_HEADER, reversal.refundEventId())
                    .bodyValue(reversal)
                    .retrieve().bodyToMono(ReversalEnvelope.class), Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            log.warn("franchise.ledger.rejected path={} status={}", FranchiseMatrimonyConstants.LEDGER_REVERSALS_PATH, e.getStatusCode().value());
            throw new DownstreamUnavailableException(FranchiseMatrimonyConstants.LEDGER_CALLER, DownstreamUnavailableException.Reason.FAILED, e);
        }
        if (envelope == null || envelope.responseObject() == null) {
            throw new DownstreamUnavailableException(FranchiseMatrimonyConstants.LEDGER_CALLER, DownstreamUnavailableException.Reason.FAILED, null);
        }
        return envelope.responseObject();
    }
}
