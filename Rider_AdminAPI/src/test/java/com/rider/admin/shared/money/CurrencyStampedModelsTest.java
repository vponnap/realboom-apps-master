package com.rider.admin.shared.money;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.driver.model.Driver;
import com.rider.admin.fare.model.FareConfig;
import com.rider.admin.finance.model.DriverEarnings;
import com.rider.admin.finance.model.EarningsDispute;
import com.rider.admin.finance.model.PayoutBatch;
import com.rider.admin.finance.model.PayoutItem;
import com.rider.admin.finance.model.VendorEarnings;
import com.rider.admin.ride.model.Ride;
import com.rider.admin.shared.persistence.MongoDocumentStore;
import com.rider.admin.support.model.RefundRequest;
import com.rider.admin.vendor.model.Vendor;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Every stored Admin document keeps a currency next to each amount: filled on save (an amount keeps the currency it has,
 * an unset amount gets none), read as INR on a document written before currencies existed, and never shown in the API
 * JSON (stage 2 changes storage only).
 */
class CurrencyStampedModelsTest {

    private final ObjectMapper api = new ObjectMapper().findAndRegisterModules();

    @Test
    void driverAndVendorEarningsGetTheCurrencyOnSaveAndReadOldDocumentsAsInr() {
        Driver driver = new Driver();
        assertThat(driver.totalEarningsValue()).isEqualByComparingTo("0");
        assertThat(driver.getTotalEarningsCurrency()).isEqualTo("INR");
        driver.fillCurrencies("AED");
        assertThat(driver.getTotalEarningsCurrency()).isEqualTo("AED");
        driver.setTotalEarnings(null);
        driver.fillCurrencies("AED");
        assertThat(driver.getTotalEarningsCurrency()).isNull();

        Vendor vendor = new Vendor();
        vendor.setTotalEarningsCurrency("USD");
        vendor.fillCurrencies("INR");
        assertThat(vendor.getTotalEarningsCurrency()).isEqualTo("USD");
    }

    @Test
    void financeDocumentsStampEverySetAmount() {
        DriverEarnings earnings = new DriverEarnings();
        earnings.setGrossAmountValue(new BigDecimal("100"));
        earnings.setNetPayableValue(new BigDecimal("85"));
        earnings.fillCurrencies("INR");
        assertThat(earnings.getGrossAmountCurrency()).isEqualTo("INR");
        assertThat(earnings.getNetPayableCurrency()).isEqualTo("INR");
        assertThat(earnings.getPlatformCommissionCurrency()).isNull();
        assertThat(earnings.getGstAmountCurrency()).isNull();

        VendorEarnings vendorEarnings = new VendorEarnings();
        vendorEarnings.setGstAmountValue(BigDecimal.TEN);
        vendorEarnings.fillCurrencies("INR");
        assertThat(vendorEarnings.getGstAmountCurrency()).isEqualTo("INR");
        assertThat(vendorEarnings.getGrossAmountCurrency()).isNull();

        EarningsDispute dispute = new EarningsDispute();
        dispute.setClaimedAmountValue(BigDecimal.ONE);
        dispute.fillCurrencies("INR");
        assertThat(dispute.getClaimedAmountCurrency()).isEqualTo("INR");

        PayoutBatch batch = new PayoutBatch();
        batch.setTotalAmountValue(BigDecimal.ONE);
        batch.fillCurrencies("INR");
        assertThat(batch.getTotalAmountCurrency()).isEqualTo("INR");

        PayoutItem item = new PayoutItem();
        item.fillCurrencies("INR");
        assertThat(item.getAmountCurrency()).isNull();
    }

    @Test
    void refundRequestAndLegacyRideStampTheirAmounts() {
        RefundRequest refund = new RefundRequest();
        refund.setAmountValue(new BigDecimal("49.50"));
        refund.fillCurrencies("INR");
        assertThat(refund.getAmountCurrency()).isEqualTo("INR");

        Ride ride = new Ride();
        ride.setTotalFare(new BigDecimal("120.00"));
        ride.fillCurrencies("INR");
        assertThat(ride.getTotalFareCurrency()).isEqualTo("INR");
        assertThat(ride.getBaseFareCurrency()).isNull();
        assertThat(ride.getTipAmountCurrency()).isNull();
        assertThat(ride.getOverriddenFareCurrency()).isNull();
    }

    @Test
    void fareConfigStampsEveryMoneyRateButNotThePercentage() {
        FareConfig.VehicleRate rate = new FareConfig.VehicleRate();
        rate.setBaseFareValue(new BigDecimal("30"));
        rate.setNightChargePct(25);
        FareConfig.VehicleRate missing = new FareConfig.VehicleRate();
        missing.setPerKmRate(null);
        Map<String, FareConfig.VehicleRate> rates = new LinkedHashMap<>();
        rates.put("AUTO", rate);
        rates.put("BIKE", missing);
        rates.put("CAB", null);
        FareConfig config = new FareConfig();
        config.setVehicleRates(rates);

        config.fillCurrencies("INR");

        assertThat(rate.getBaseFareCurrency()).isEqualTo("INR");
        assertThat(rate.getPerKmRateCurrency()).isEqualTo("INR");
        assertThat(rate.getPerMinuteRateCurrency()).isEqualTo("INR");
        assertThat(rate.getMinimumFareCurrency()).isEqualTo("INR");
        assertThat(rate.getWaitingChargePerMinCurrency()).isEqualTo("INR");
        assertThat(missing.getPerKmRateCurrency()).isNull();

        new FareConfig().fillCurrencies("INR"); // no rates: nothing to stamp
    }

    @Test
    void currenciesStayOutOfTheApiJson() throws Exception {
        Driver driver = new Driver();
        driver.fillCurrencies("INR");
        RefundRequest refund = new RefundRequest();
        refund.setAmountValue(new BigDecimal("10.50"));
        refund.fillCurrencies("INR");
        FareConfig.VehicleRate rate = new FareConfig.VehicleRate();
        rate.fillCurrencies("INR");

        assertThat(api.writeValueAsString(driver)).doesNotContain("Currency").contains("\"totalEarnings\":{\"code\":\"INR\",\"value\":0.00}");
        assertThat(api.writeValueAsString(refund)).doesNotContain("Currency").contains("\"amount\":{\"code\":\"INR\",\"value\":10.50}");
        assertThat(api.writeValueAsString(rate)).doesNotContain("Currency").contains("\"baseFare\":{\"code\":\"INR\",\"value\":0.00}");

        RefundRequest fromClient = api.readValue("{\"amount\":12.5,\"amountCurrency\":\"USD\"}", RefundRequest.class);
        assertThat(fromClient.amountValue()).isEqualByComparingTo("12.5");
        assertThat(fromClient.getAmountCurrency()).isEqualTo("INR"); // a legacy number is read in the deployment currency
    }

    @Test
    void theMongoStoreFillsCurrenciesFromTheDeploymentSettingBeforeSaving() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        when(mongo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        MoneyProperties money = new MoneyProperties();
        money.setCurrency("AED");
        MongoDocumentStore store = new MongoDocumentStore(mongo, money);
        RefundRequest refund = new RefundRequest();
        refund.setAmountValue(BigDecimal.TEN);

        RefundRequest saved = store.save(refund);

        assertThat(saved.getAmountCurrency()).isEqualTo("AED");
        verify(mongo).save(refund);
        assertThat(store.save("not a money document")).isEqualTo("not a money document");
    }
}
