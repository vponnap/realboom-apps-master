package com.rider.pricingservice.controller;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.dto.FareConfigRequest;
import com.rider.pricingservice.dto.FareConfigResponse;
import com.rider.pricingservice.dto.FareEstimateRequest;
import com.rider.pricingservice.dto.FareEstimateResponse;
import com.rider.pricingservice.dto.GeoZoneRequest;
import com.rider.pricingservice.dto.GeoZoneResponse;
import com.rider.pricingservice.dto.PromoValidateRequest;
import com.rider.pricingservice.dto.PromoValidateResponse;
import com.rider.pricingservice.dto.QuoteVerifyRequest;
import com.rider.pricingservice.dto.QuoteVerifyResponse;
import com.rider.pricingservice.dto.ResponseObject;
import com.rider.pricingservice.security.AuthPrincipal;
import com.rider.pricingservice.service.FareConfigService;
import com.rider.pricingservice.service.GeoZoneService;
import com.rider.pricingservice.service.PricingEstimateService;
import com.rider.pricingservice.service.PromoCodeService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Thin controllers: delegation to the use case, the envelope, and the staff-only guard on geo zones. */
class ControllerUnitTest {

    private final PricingEstimateService estimate = mock(PricingEstimateService.class);
    private final PromoCodeService promos = mock(PromoCodeService.class);
    private final FareConfigService fareConfigs = mock(FareConfigService.class);
    private final GeoZoneService zones = mock(GeoZoneService.class);

    @Test
    void healthReportsUp() {
        ResponseEntity<ResponseObject> r = new PricingController(estimate, promos).health();

        assertThat(r.getBody().isStatus()).isTrue();
        assertThat(((Map<?, ?>) r.getBody().getObject()).get("status")).isEqualTo("UP");
    }

    @Test
    void publicPricingControllerDelegates() {
        PricingController controller = new PricingController(estimate, promos);
        FareEstimateRequest req = new FareEstimateRequest();
        FareEstimateResponse resp = FareEstimateResponse.builder().build();
        when(estimate.estimateWithPromo(req)).thenReturn(resp);
        QuoteVerifyRequest vreq = new QuoteVerifyRequest("t", "BIKE", 1.0, 2.0);
        QuoteVerifyResponse vresp = new QuoteVerifyResponse(true, 1.0, Money.of(BigDecimal.ONE, "INR"), 1.0, "ok");
        when(estimate.verifyQuote(vreq)).thenReturn(vresp);
        PromoValidateResponse presp = new PromoValidateResponse(true, Money.of(BigDecimal.ONE, "INR"), Money.of(BigDecimal.TEN, "INR"), "m", "C", "FLAT", BigDecimal.ONE);
        when(promos.validate("C", "u", "BIKE", Money.of(BigDecimal.TEN, "INR"))).thenReturn(presp);

        assertThat(controller.estimate(req).getBody().getObject()).isSameAs(resp);
        assertThat(controller.verifyQuote(vreq).getBody().getObject()).isSameAs(vresp);
        assertThat(controller.validatePromo(new PromoValidateRequest("C", "u", "BIKE", Money.of(BigDecimal.TEN, "INR"))).getBody().getObject())
                .isSameAs(presp);
    }

    @Test
    void internalPricingControllerDelegates() {
        com.rider.pricingservice.service.FareCalculationService fares =
                mock(com.rider.pricingservice.service.FareCalculationService.class);
        InternalPricingController controller = new InternalPricingController(estimate,
                org.mockito.Mockito.mock(com.rider.pricingservice.service.LongPickupFeeService.class), fares);
        FareEstimateRequest req = new FareEstimateRequest();
        FareEstimateResponse resp = FareEstimateResponse.builder().build();
        when(estimate.estimateWithPromo(req)).thenReturn(resp);
        QuoteVerifyRequest vreq = new QuoteVerifyRequest("t", "BIKE", 1.0, 2.0);
        QuoteVerifyResponse vresp = new QuoteVerifyResponse(false, null, null, null, "no");
        when(estimate.verifyQuote(vreq)).thenReturn(vresp);
        com.rider.pricingservice.dto.WaitingRateResponse wresp =
                new com.rider.pricingservice.dto.WaitingRateResponse(new BigDecimal("1.5000"), "HYD", "BIKE");
        when(fares.waitingRate("HYD", "BIKE")).thenReturn(wresp);

        assertThat(controller.estimate(req).getBody().getObject()).isSameAs(resp);
        assertThat(controller.verifyQuote(vreq).getBody().getObject()).isSameAs(vresp);
        assertThat(controller.waitingRate("HYD", "BIKE").getBody().getObject()).isSameAs(wresp);
        assertThat(controller.waitingRate("HYD", "BIKE").getBody().isStatus()).isTrue();
    }

    @Test
    void fareConfigControllerDelegates() {
        FareConfigController controller = new FareConfigController(fareConfigs);
        FareConfigResponse resp = FareConfigResponse.builder().id("f1").build();
        FareConfigRequest req = new FareConfigRequest();
        when(fareConfigs.list(null)).thenReturn(List.of(resp));
        when(fareConfigs.create(req)).thenReturn(resp);
        when(fareConfigs.activate("f1")).thenReturn(resp);

        assertThat(controller.list(null).getBody().getObject()).isEqualTo(List.of(resp));
        assertThat(controller.create(req).getBody().getObject()).isSameAs(resp);
        assertThat(controller.activate("f1").getBody().getObject()).isSameAs(resp);
    }

    @Test
    void geoZonesAreOpenToStaffAndDelegate() {
        GeoZoneController controller = new GeoZoneController(zones);
        AuthPrincipal staff = new AuthPrincipal("s", "ADMIN");
        GeoZoneRequest req = new GeoZoneRequest();
        GeoZoneResponse resp = new GeoZoneResponse("z1", "n", null, List.of(), Money.of(BigDecimal.ZERO, "INR"), null, true, null, null, "OTHER", Money.of(BigDecimal.ZERO, "INR"), Money.of(BigDecimal.ZERO, "INR"), List.of(), true, 0, false, null, null, null);
        when(zones.list()).thenReturn(List.of(resp));
        when(zones.get("z1")).thenReturn(resp);
        when(zones.create(req)).thenReturn(resp);
        when(zones.update("z1", req)).thenReturn(resp);

        assertThat(controller.list(staff).getBody().getObject()).isEqualTo(List.of(resp));
        assertThat(controller.get(staff, "z1").getBody().getObject()).isSameAs(resp);
        assertThat(controller.create(staff, req).getBody().getObject()).isSameAs(resp);
        assertThat(controller.update(staff, "z1", req).getBody().getObject()).isSameAs(resp);
        ResponseEntity<ResponseObject> deleted = controller.delete(staff, "z1");
        assertThat(deleted.getStatusCode().value()).isEqualTo(200);
        assertThat(deleted.getBody().getObject()).isNull();
        verify(zones).delete("z1");
    }

    @Test
    void geoZonesAreForbiddenForCustomersDriversAndAnonymous() {
        GeoZoneController controller = new GeoZoneController(zones);
        GeoZoneRequest req = new GeoZoneRequest();

        for (AuthPrincipal caller : new AuthPrincipal[]{new AuthPrincipal("c", "CUSTOMER"), new AuthPrincipal("d", "DRIVER"), null}) {
            assertThat(controller.list(caller).getStatusCode().value()).isEqualTo(403);
            assertThat(controller.get(caller, "z1").getStatusCode().value()).isEqualTo(403);
            assertThat(controller.create(caller, req).getStatusCode().value()).isEqualTo(403);
            assertThat(controller.update(caller, "z1", req).getStatusCode().value()).isEqualTo(403);
            ResponseEntity<ResponseObject> r = controller.delete(caller, "z1");
            assertThat(r.getStatusCode().value()).isEqualTo(403);
            assertThat(r.getBody().isStatus()).isFalse();
            assertThat(r.getBody().getErrorMsg()).contains("staff");
        }
        verifyNoInteractions(zones);
        verify(zones, never()).delete("z1");
    }
}
