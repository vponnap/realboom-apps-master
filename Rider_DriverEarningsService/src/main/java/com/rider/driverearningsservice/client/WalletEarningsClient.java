package com.rider.driverearningsservice.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.driverearningsservice.shared.exception.DriverEarningsServiceException;
import com.rider.driverearningsservice.shared.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Rider_WalletService's driver earnings (docs/OPERATING_MODEL_DESIGN.md, section 6): Wallet is the one balance driver payouts are
 * made from. Service token, the caller's organization forwarded. A payout is keyed by its id, so a repeat books nothing twice and
 * the call is {@link Idempotency#SAFE}. Amounts travel as {@code {code, value}}. An outage is {@code DownstreamUnavailableException} (503), never a zero balance.
 */
@Component
public class WalletEarningsClient {

    private final WebClient wallet;
    private final ResilientCaller caller;

    public WalletEarningsClient(@Qualifier("walletServiceWebClient") WebClient wallet,
                                @Qualifier("walletResilientCaller") ResilientCaller caller) {
        this.wallet = wallet;
        this.caller = caller;
    }

    /** What the driver may be paid out now (their Wallet earnings; dues are always recovered from earnings first). */
    public BigDecimal payable(String driverId) {
        JsonNode answer = caller.callBlocking(() -> wallet.get().uri(ClientConstants.WALLET_EARNINGS_PATH, driverId)
                .retrieve().bodyToMono(JsonNode.class), Idempotency.SAFE);
        JsonNode payable = answer == null ? null : answer.path(ClientConstants.RESPONSE_OBJECT_FIELD).path(ClientConstants.PAYABLE_FIELD);
        if (payable == null || payable.isMissingNode() || payable.isNull()) {
            throw new IllegalStateException("The wallet's answer has no payable amount for driver " + driverId);
        }
        // {code, value} since money stage 3; a legacy bare number or numeric string is still read
        JsonNode value = payable.isObject() ? payable.path(ClientConstants.MONEY_VALUE_FIELD) : payable;
        if (value.isMissingNode() || value.isNull()) {
            throw new IllegalStateException("The wallet's answer has no payable amount for driver " + driverId);
        }
        BigDecimal amount = value.isNumber() ? value.decimalValue() : new BigDecimal(value.asText());
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Takes the payout from the driver's earnings.
     *
     * @throws DriverEarningsServiceException when it is more than the earnings (the wallet's INSUFFICIENT_BALANCE)
     */
    public void bookPayout(String driverId, String appCode, String payoutId, Money amount) {
        post(ClientConstants.WALLET_PAYOUTS_PATH, ClientConstants.PAYOUT_KEY_PREFIX + payoutId, driverId, appCode, payoutId, amount);
    }

    /** Gives a payout back to the driver's earnings (it was not paid after all). */
    public void returnPayout(String driverId, String appCode, String payoutId, Money amount) {
        post(ClientConstants.WALLET_PAYOUT_RETURNS_PATH, ClientConstants.PAYOUT_RETURN_KEY_PREFIX + payoutId, driverId, appCode, payoutId,
                amount);
    }

    private void post(String path, String key, String driverId, String appCode, String payoutId, Money amount) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("driverUserId", driverId);
        body.put("appCode", appCode);
        body.put("amount", amount);
        body.put("payoutId", payoutId);
        try {
            caller.callBlocking(() -> wallet.post().uri(path).header(ClientConstants.IDEMPOTENCY_KEY_HEADER, key).bodyValue(body)
                    .retrieve().bodyToMono(String.class).defaultIfEmpty(""), Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            if (e.getResponseBodyAsString().contains(ClientConstants.INSUFFICIENT_BALANCE)) {
                throw new DriverEarningsServiceException("Requested amount exceeds what's available for payout.");
            }
            throw new IllegalStateException("The wallet refused payout " + payoutId + " with " + e.getStatusCode().value(), e);
        }
    }
}
