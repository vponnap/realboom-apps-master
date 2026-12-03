package com.railcab.train.common.money;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.persistence.TrainBookingCurrencies;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.persistence.TrainCancellationCurrencies;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AmountCurrencyTest {

    @Test
    void aCurrencyIsKeptOnlyNextToASetAmount_andAnExistingOneWins() {
        assertThat(AmountCurrency.pick(new BigDecimal("1.00"), null, "INR")).isEqualTo("INR");
        assertThat(AmountCurrency.pick(new BigDecimal("1.00"), "AED", "INR")).isEqualTo("AED");
        assertThat(AmountCurrency.pick(null, "AED", "INR")).isNull();
    }

    @Test
    void anOldDocumentWithoutACurrencyReadsAsInr() {
        assertThat(AmountCurrency.stored(null, BigDecimal.TEN)).isEqualTo(MoneyConstants.DEFAULT_CURRENCY);
        assertThat(AmountCurrency.stored("AED", BigDecimal.TEN)).isEqualTo("AED");
        assertThat(AmountCurrency.stored(null, null)).isNull();
    }

    @Test
    void everyBookingAmountGetsItsCurrency_andAClearedAmountLosesIt() {
        TrainBooking b = new TrainBooking();
        b.setTicketFare(new BigDecimal("1000.00"));
        b.setTotalAmount(new BigDecimal("1100.00"));
        b.setPaidAmount(new BigDecimal("1100.00"));
        b.setRefundAmount(new BigDecimal("50.00"));
        b.setRefundAmountCurrency("AED");
        b.setPlatformCommissionPct(new BigDecimal("2.000"));   // a percentage: never gets a currency

        TrainBookingCurrencies.fill(b, "INR");

        assertThat(b.getTicketFareCurrency()).isEqualTo("INR");
        assertThat(b.getTotalAmountCurrency()).isEqualTo("INR");
        assertThat(b.getPaidAmountCurrency()).isEqualTo("INR");
        assertThat(b.getRefundAmountCurrency()).isEqualTo("AED");
        assertThat(b.getCateringChargeCurrency()).isNull();
        assertThat(b.getRefundedAmountCurrency()).isNull();

        b.setTicketFare(null);
        TrainBookingCurrencies.fill(b, "INR");
        assertThat(b.getTicketFareCurrency()).isNull();
    }

    @Test
    void everyCancellationAmountGetsItsCurrency() {
        TrainCancellation c = new TrainCancellation();
        c.setRefundAmount(new BigDecimal("80.00"));
        c.setCancellationCharges(new BigDecimal("20.00"));

        TrainCancellationCurrencies.fill(c, "AED");
        TrainCancellationCurrencies.fill(c, "INR");   // the first currency set stays

        assertThat(c.getRefundAmountCurrency()).isEqualTo("AED");
        assertThat(c.getCancellationChargesCurrency()).isEqualTo("AED");
        assertThat(c.getCashDeductedCurrency()).isNull();
    }
}
