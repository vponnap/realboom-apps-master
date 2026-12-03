package com.rider.admin.fare.model;


import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.RateJson;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.admin.shared.money.AmountCurrency;
import com.rider.admin.shared.money.CurrencyStamped;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

@Data
@Document(collection = "fare_configs")
@DocumentTable("fare_configs")
public class FareConfig implements CurrencyStamped {

    @Id
    private String id;

    private Instant effectiveFrom;
    private boolean active = false;

    // vehicleType -> VehicleRate
    @JsonAlias("vehicle_rates")
    private Map<String, VehicleRate> vehicleRates;
    @JsonAlias("surge_settings")
    private SurgeSettings surgeSettings;

    private String createdBy;

    @CreatedDate
    private Instant createdAt;

    /**
     * Rates of one vehicle type. Every money rate is a {@link BigDecimal} (zero when not set, as the double it replaced) with
     * its currency next to it; {@code nightChargePct} is a percentage, not money, and stays a double.
     */
    @Data
    public static class VehicleRate implements CurrencyStamped {
        @Field(targetType = FieldType.DECIMAL128)
        @Getter(AccessLevel.NONE)
        @Setter(AccessLevel.NONE)
        private BigDecimal baseFare = BigDecimal.ZERO;
        /** Currency (ISO 4217) of {@code baseFare}; absent on documents written before it existed (read as INR). */
        @JsonIgnore
        private String baseFareCurrency;
        @Field(targetType = FieldType.DECIMAL128)
        @Getter(AccessLevel.NONE)
        @Setter(AccessLevel.NONE)
        private BigDecimal perKmRate = BigDecimal.ZERO;
        /** Currency (ISO 4217) of {@code perKmRate}; absent on documents written before it existed (read as INR). */
        @JsonIgnore
        private String perKmRateCurrency;
        @Field(targetType = FieldType.DECIMAL128)
        @Getter(AccessLevel.NONE)
        @Setter(AccessLevel.NONE)
        private BigDecimal perMinuteRate = BigDecimal.ZERO;
        /** Currency (ISO 4217) of {@code perMinuteRate}; absent on documents written before it existed (read as INR). */
        @JsonIgnore
        private String perMinuteRateCurrency;
        @Field(targetType = FieldType.DECIMAL128)
        @Getter(AccessLevel.NONE)
        @Setter(AccessLevel.NONE)
        private BigDecimal minimumFare = BigDecimal.ZERO;
        /** Currency (ISO 4217) of {@code minimumFare}; absent on documents written before it existed (read as INR). */
        @JsonIgnore
        private String minimumFareCurrency;
        @JsonAlias("night_charge_pct")
        private double nightChargePct;
        @Field(targetType = FieldType.DECIMAL128)
        @Getter(AccessLevel.NONE)
        @Setter(AccessLevel.NONE)
        private BigDecimal waitingChargePerMin = BigDecimal.ZERO;
        /** Currency (ISO 4217) of {@code waitingChargePerMin}; absent on documents written before it existed (read as INR). */
        @JsonIgnore
        private String waitingChargePerMinCurrency;

        /** Currency of {@code baseFare}: the stored one, INR on a document written before currencies were recorded. */
        public String getBaseFareCurrency() {
            return AmountCurrency.stored(baseFareCurrency, baseFare);
        }

        /** Currency of {@code perKmRate}: the stored one, INR on a document written before currencies were recorded. */
        public String getPerKmRateCurrency() {
            return AmountCurrency.stored(perKmRateCurrency, perKmRate);
        }

        /** Currency of {@code perMinuteRate}: the stored one, INR on a document written before currencies were recorded. */
        public String getPerMinuteRateCurrency() {
            return AmountCurrency.stored(perMinuteRateCurrency, perMinuteRate);
        }

        /** Currency of {@code minimumFare}: the stored one, INR on a document written before currencies were recorded. */
        public String getMinimumFareCurrency() {
            return AmountCurrency.stored(minimumFareCurrency, minimumFare);
        }

        /** Currency of {@code waitingChargePerMin}: the stored one, INR on a document written before currencies were recorded. */
        public String getWaitingChargePerMinCurrency() {
            return AmountCurrency.stored(waitingChargePerMinCurrency, waitingChargePerMin);
        }

        /** {@code baseFare} with its currency, as the API shows it ({code, value}); null when not set. */
        public Money getBaseFare() {
            return Money.ofNullable(baseFare, getBaseFareCurrency());
        }

        /** Sets {@code baseFare} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
        @JsonAlias("base_fare")
        public void setBaseFare(Money money) {
            baseFare = Money.valueOf(money);
            baseFareCurrency = Money.codeOf(money);
        }

        /** {@code baseFare} as stored: a decimal without its currency. */
        public BigDecimal baseFareValue() {
            return baseFare;
        }

        /** Sets the stored {@code baseFare}; a missing currency is filled when the document is saved. */
        @JsonIgnore
        public void setBaseFareValue(BigDecimal value) {
            baseFare = value;
        }

        /**
         * {@code perKmRate} as the API shows it: a plain number. It is a rate (money per km), not an amount, so it carries no currency
         * object, as Rider_PricingService has it; null when not set.
         */
        public BigDecimal getPerKmRate() {
            return perKmRate;
        }

        /** Sets {@code perKmRate} from the API: a plain number, or the value of a {@code { code, value }} an older client may send. */
        @JsonAlias("per_km_rate")
        public void setPerKmRate(JsonNode rate) {
            perKmRate = RateJson.read(rate);
        }

        /** {@code perKmRate} as stored: a decimal without its currency. */
        public BigDecimal perKmRateValue() {
            return perKmRate;
        }

        /** Sets the stored {@code perKmRate}; a missing currency is filled when the document is saved. */
        @JsonIgnore
        public void setPerKmRateValue(BigDecimal value) {
            perKmRate = value;
        }

        /**
         * {@code perMinuteRate} as the API shows it: a plain number. It is a rate (money per minute), not an amount, so it carries no currency
         * object, as Rider_PricingService has it; null when not set.
         */
        public BigDecimal getPerMinuteRate() {
            return perMinuteRate;
        }

        /** Sets {@code perMinuteRate} from the API: a plain number, or the value of a {@code { code, value }} an older client may send. */
        @JsonAlias("per_minute_rate")
        public void setPerMinuteRate(JsonNode rate) {
            perMinuteRate = RateJson.read(rate);
        }

        /** {@code perMinuteRate} as stored: a decimal without its currency. */
        public BigDecimal perMinuteRateValue() {
            return perMinuteRate;
        }

        /** Sets the stored {@code perMinuteRate}; a missing currency is filled when the document is saved. */
        @JsonIgnore
        public void setPerMinuteRateValue(BigDecimal value) {
            perMinuteRate = value;
        }

        /** {@code minimumFare} with its currency, as the API shows it ({code, value}); null when not set. */
        public Money getMinimumFare() {
            return Money.ofNullable(minimumFare, getMinimumFareCurrency());
        }

        /** Sets {@code minimumFare} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
        @JsonAlias("minimum_fare")
        public void setMinimumFare(Money money) {
            minimumFare = Money.valueOf(money);
            minimumFareCurrency = Money.codeOf(money);
        }

        /** {@code minimumFare} as stored: a decimal without its currency. */
        public BigDecimal minimumFareValue() {
            return minimumFare;
        }

        /** Sets the stored {@code minimumFare}; a missing currency is filled when the document is saved. */
        @JsonIgnore
        public void setMinimumFareValue(BigDecimal value) {
            minimumFare = value;
        }

        /**
         * {@code waitingChargePerMin} as the API shows it: a plain number. It is a rate (money per waiting minute), not an amount, so it carries no currency
         * object, as Rider_PricingService has it; null when not set.
         */
        public BigDecimal getWaitingChargePerMin() {
            return waitingChargePerMin;
        }

        /** Sets {@code waitingChargePerMin} from the API: a plain number, or the value of a {@code { code, value }} an older client may send. */
        @JsonAlias("waiting_charge_per_min")
        public void setWaitingChargePerMin(JsonNode rate) {
            waitingChargePerMin = RateJson.read(rate);
        }

        /** {@code waitingChargePerMin} as stored: a decimal without its currency. */
        public BigDecimal waitingChargePerMinValue() {
            return waitingChargePerMin;
        }

        /** Sets the stored {@code waitingChargePerMin}; a missing currency is filled when the document is saved. */
        @JsonIgnore
        public void setWaitingChargePerMinValue(BigDecimal value) {
            waitingChargePerMin = value;
        }

        @Override
        public void fillCurrencies(String currency) {
            baseFareCurrency = AmountCurrency.pick(baseFare, baseFareCurrency, currency);
            perKmRateCurrency = AmountCurrency.pick(perKmRate, perKmRateCurrency, currency);
            perMinuteRateCurrency = AmountCurrency.pick(perMinuteRate, perMinuteRateCurrency, currency);
            minimumFareCurrency = AmountCurrency.pick(minimumFare, minimumFareCurrency, currency);
            waitingChargePerMinCurrency = AmountCurrency.pick(waitingChargePerMin, waitingChargePerMinCurrency, currency);
        }
    }

    /** Stamps the currency of every vehicle rate (see {@link VehicleRate#fillCurrencies(String)}). */
    @Override
    public void fillCurrencies(String currency) {
        if (vehicleRates != null) {
            vehicleRates.values().stream().filter(Objects::nonNull).forEach(rate -> rate.fillCurrencies(currency));
        }
    }

    @Data
    public static class SurgeSettings {
        @JsonAlias("max_surge")
        private double maxSurgeMultiplier;
        @JsonAlias("trigger_driver_count_below")
        private int triggerDriverCountBelow;
        @JsonAlias("trigger_ride_requests_above")
        private int triggerRideRequestsAbove;
    }
}
