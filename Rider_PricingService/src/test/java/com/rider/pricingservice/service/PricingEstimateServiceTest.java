package com.rider.pricingservice.service;



import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.dto.FareEstimateRequest;
import com.rider.pricingservice.dto.FareEstimateResponse;
import com.rider.pricingservice.dto.PromoValidateResponse;
import com.rider.pricingservice.dto.QuoteVerifyRequest;
import com.rider.pricingservice.dto.QuoteVerifyResponse;
import com.rider.pricingservice.security.FareQuoteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PricingEstimateServiceTest {

    private FareCalculationService fares;
    private FareQuoteService quotes;
    private PromoCodeService promos;
    private PricingEstimateService service;

    @BeforeEach
    void setUp() {
        fares = mock(FareCalculationService.class);
        quotes = mock(FareQuoteService.class);
        promos = mock(PromoCodeService.class);
        service = new PricingEstimateService(fares, quotes, promos, new MoneyProperties());
    }

    private FareEstimateResponse baseResponse() {
        FareEstimateResponse r = FareEstimateResponse.builder().build();
        r.setTotal(Money.of(new BigDecimal("100.00"), "INR"));
        return r;
    }

    private static FareEstimateRequest request(String promo, String user) {
        FareEstimateRequest r = new FareEstimateRequest();
        r.setVehicleType("BIKE");
        r.setPromoCode(promo);
        r.setUserId(user);
        return r;
    }

    @Test
    void validPromoReducesTheTotal() {
        FareEstimateRequest req = request("SAVE", "u1");
        when(fares.estimate(req)).thenReturn(baseResponse());
        when(promos.validate("SAVE", "u1", "BIKE", Money.of(new BigDecimal("100.00"), "INR"))).thenReturn(
                new PromoValidateResponse(true, Money.of(new BigDecimal("10"), "INR"), Money.of(new BigDecimal("90.00"), "INR"), "ok", "SAVE", "FLAT", BigDecimal.TEN));

        FareEstimateResponse out = service.estimateWithPromo(req);

        assertThat(out.getPromoCode()).isEqualTo("SAVE");
        assertThat(out.getDiscountAmount().value()).isEqualByComparingTo("10");
        assertThat(out.getTotal().value()).isEqualByComparingTo("90.00");
    }

    @Test
    void invalidPromoLeavesTheTotalUnchanged() {
        FareEstimateRequest req = request("BAD", "u1");
        when(fares.estimate(req)).thenReturn(baseResponse());
        when(promos.validate(anyString(), anyString(), anyString(), any())).thenReturn(
                new PromoValidateResponse(false, Money.of(BigDecimal.ZERO, "INR"), Money.of(BigDecimal.ZERO, "INR"), "no", "BAD", null, null));

        FareEstimateResponse out = service.estimateWithPromo(req);

        assertThat(out.getTotal().value()).isEqualByComparingTo("100.00");
        assertThat(out.getPromoCode()).isNull();
    }

    @Test
    void promoIsSkippedWhenCodeOrUserIsMissingOrBlank() {
        for (FareEstimateRequest req : new FareEstimateRequest[]{
                request(null, "u1"), request(" ", "u1"), request("SAVE", null), request("SAVE", " ")}) {
            when(fares.estimate(req)).thenReturn(baseResponse());
            assertThat(service.estimateWithPromo(req).getTotal().value()).isEqualByComparingTo("100.00");
        }
        verify(promos, never()).validate(anyString(), anyString(), anyString(), any());
    }

    @Test
    void verifyQuoteReportsAValidQuote() {
        when(quotes.verify("tok", "BIKE", 1.0, 2.0, null)).thenReturn(
                Optional.of(new FareQuoteService.FareQuote(5.0, new BigDecimal("50.00"), 1.2)));

        QuoteVerifyResponse out = service.verifyQuote(new QuoteVerifyRequest("tok", "BIKE", 1.0, 2.0));

        assertThat(out.valid()).isTrue();
        assertThat(out.fareAmount()).isEqualTo(Money.of(new BigDecimal("50.00"), "INR"));
        assertThat(out.distanceKm()).isEqualTo(5.0);
        assertThat(out.surgeMultiplier()).isEqualTo(1.2);
    }

    @Test
    void verifyQuoteReportsAnInvalidQuote() {
        when(quotes.verify("tok", "BIKE", 1.0, 2.0, null)).thenReturn(Optional.empty());

        QuoteVerifyResponse out = service.verifyQuote(new QuoteVerifyRequest("tok", "BIKE", 1.0, 2.0));

        assertThat(out.valid()).isFalse();
        assertThat(out.fareAmount()).isNull();
        assertThat(out.message()).contains("Recompute");
    }
}
