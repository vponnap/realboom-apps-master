package com.matrimonial.api.config;

import com.matrimonial.api.service.wallet.CreditAction;
import com.matrimonial.api.service.wallet.WalletConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Rider_WalletService: the only source of credits and debits for matrimony customers and agents. Prices and the
 * referral reward are in wallet credits.
 */
@Data
@Validated
@ConfigurationProperties(prefix = "app.wallet")
public class WalletProperties {

    /** Wallet base URL ({@code WALLET_SERVICE_URL}). */
    @NotBlank
    private String baseUrl = WalletConstants.DEFAULT_BASE_URL;

    /** Shared service credential sent in X-Rider-Service-Token ({@code RIDER_INTERNAL_SERVICE_TOKEN}). */
    private String serviceToken = "";

    @NotBlank
    private String serviceName = WalletConstants.DEFAULT_SERVICE_NAME;

    /** App code this service spends and issues under. */
    @NotBlank
    private String appCode = WalletConstants.DEFAULT_APP_CODE;

    @NotNull
    private Duration connectTimeout = Duration.ofMillis(WalletConstants.DEFAULT_CONNECT_TIMEOUT_MS);

    @NotNull
    private Duration readTimeout = Duration.ofMillis(WalletConstants.DEFAULT_READ_TIMEOUT_MS);

    /** Attempts for idempotent calls (1 = no retry). */
    @Min(1)
    private int maxAttempts = WalletConstants.DEFAULT_MAX_ATTEMPTS;

    @NotNull
    private Duration retryInitialBackoff = Duration.ofMillis(WalletConstants.DEFAULT_RETRY_INITIAL_BACKOFF_MS);

    @NotNull
    private Duration retryMaxBackoff = Duration.ofMillis(WalletConstants.DEFAULT_RETRY_MAX_BACKOFF_MS);

    @Valid
    @NotNull
    private Prices prices = new Prices();

    /** Wallet credits granted per customer referral reward credit configured in Operational Settings. */
    @NotNull
    @DecimalMin("0.01")
    private BigDecimal referralRewardAmount = new BigDecimal(WalletConstants.DEFAULT_ACTION_PRICE);

    /** @return the configured price of an action */
    public BigDecimal priceOf(CreditAction action) {
        return switch (action) {
            case CONTACT_REVEAL -> prices.getContactReveal();
            case EXTRA_INTEREST -> prices.getExtraInterest();
            case PROFILE_BOOST -> prices.getProfileBoost();
        };
    }

    /** Wallet credits charged per action. */
    @Data
    public static class Prices {
        @NotNull
        @DecimalMin("0.01")
        private BigDecimal contactReveal = new BigDecimal(WalletConstants.DEFAULT_ACTION_PRICE);
        @NotNull
        @DecimalMin("0.01")
        private BigDecimal extraInterest = new BigDecimal(WalletConstants.DEFAULT_ACTION_PRICE);
        @NotNull
        @DecimalMin("0.01")
        private BigDecimal profileBoost = new BigDecimal(WalletConstants.DEFAULT_ACTION_PRICE);
    }
}
