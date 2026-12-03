package com.rider.pricingservice.security;

import com.rider.pricingservice.config.PricingSettings;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Quote tokens carry the city and the fee lines; a city given at verify time must match. */
class FareQuoteCityTest {

    private final FareQuoteProperties props = new FareQuoteProperties();
    private final FareQuoteService service = new FareQuoteService(props, new PricingSettings(props));

    @Test
    void cityAndFeesRoundTrip() {
        String token = service.issue("BIKE", 5, new BigDecimal("270.00"), 1.5, 17.4, 78.48,
                new FareQuoteService.QuoteExtras("HYD", new BigDecimal("50.00"), new BigDecimal("70.00"), new BigDecimal("0.00")));

        Optional<FareQuoteService.FareQuote> quote = service.verify(token, "BIKE", 17.4, 78.48, "hyd");

        assertThat(quote).isPresent();
        assertThat(quote.get().fareAmount()).isEqualByComparingTo("270.00");
        assertThat(quote.get().cityCode()).isEqualTo("HYD");
        assertThat(quote.get().zonePickupFee()).isEqualByComparingTo("50.00");
        assertThat(quote.get().zoneDropFee()).isEqualByComparingTo("70.00");
        assertThat(quote.get().outsideAreaFee()).isEqualByComparingTo("0");
    }

    @Test
    void wrongCityIsRefusedButNoCityIsNotCompared() {
        String token = service.issue("BIKE", 5, BigDecimal.TEN, 1, 17.4, 78.48,
                new FareQuoteService.QuoteExtras("HYD", null, null, null));
        assertThat(service.verify(token, "BIKE", 17.4, 78.48, "BLR")).isEmpty();

        String again = service.issue("BIKE", 5, BigDecimal.TEN, 1, 17.4, 78.48,
                new FareQuoteService.QuoteExtras("HYD", null, null, null));
        Optional<FareQuoteService.FareQuote> quote = service.verify(again, "BIKE", 17.4, 78.48, " ");
        assertThat(quote).isPresent();
        assertThat(quote.get().zonePickupFee()).isNull();
    }

    @Test
    void quoteWithoutCityIsRefusedWhenACityIsAsked() {
        String token = service.issue("BIKE", 5, BigDecimal.TEN, 1, 17.4, 78.48, null);

        assertThat(service.verify(token, "BIKE", 17.4, 78.48, "HYD")).isEmpty();
    }
}
