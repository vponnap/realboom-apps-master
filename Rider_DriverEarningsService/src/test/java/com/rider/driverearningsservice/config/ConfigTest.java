package com.rider.driverearningsservice.config;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilientCaller;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.reactive.function.client.WebClient;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigTest {

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    void correlationIdIsReusedAndEchoed() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader(CorrelationIdPropagation.HEADER, "corr-1");
        MockHttpServletResponse res = new MockHttpServletResponse();
        String[] inside = new String[1];
        new CorrelationIdFilter().doFilter(req, res, (rq, rs) -> inside[0] = MDC.get(CorrelationIdPropagation.MDC_KEY));
        assertThat(inside[0]).isEqualTo("corr-1");
        assertThat(res.getHeader(CorrelationIdPropagation.HEADER)).isEqualTo("corr-1");
        assertThat(MDC.get(CorrelationIdPropagation.MDC_KEY)).isNull();
    }

    @Test
    void correlationIdIsMintedWhenMissingOrBlank() throws Exception {
        for (String h : new String[]{null, "  "}) {
            MockHttpServletRequest req = new MockHttpServletRequest();
            if (h != null) req.addHeader(CorrelationIdPropagation.HEADER, h);
            MockHttpServletResponse res = new MockHttpServletResponse();
            new CorrelationIdFilter().doFilter(req, res, (rq, rs) -> { });
            assertThat(res.getHeader(CorrelationIdPropagation.HEADER)).isNotBlank().hasSize(36);
        }
    }

    @Test
    void downstreamDefaultsAndProfile() {
        DownstreamResilienceProperties p = new DownstreamResilienceProperties();
        assertThat(p.getRide().getCallTimeoutMs()).isEqualTo(8000);
        assertThat(p.getRide().getMaxAttempts()).isEqualTo(2);
        assertThat(p.getCustomer().getCallTimeoutMs()).isEqualTo(3000);
        assertThat(p.getDispatch().getMaxAttempts()).isEqualTo(3);
        assertThat(p.getRide().toProfile()).isNotNull();

        DownstreamResilienceProperties.Downstream d = new DownstreamResilienceProperties.Downstream();
        d.setCallTimeoutMs(1000);
        d.setMaxAttempts(1);
        d.setMaxConcurrentCalls(2);
        d.setBreakerWindowSize(10);
        d.setBreakerMinimumCalls(5);
        d.setBreakerFailureRatePercent(60f);
        d.setBreakerOpenMs(500);
        assertThat(d.getBreakerOpenMs()).isEqualTo(500);
        assertThat(d.getBreakerFailureRatePercent()).isEqualTo(60f);
        assertThat(d.getMaxConcurrentCalls()).isEqualTo(2);
        assertThat(d.getBreakerWindowSize()).isEqualTo(10);
        assertThat(d.getBreakerMinimumCalls()).isEqualTo(5);
        assertThat(d.toProfile()).isNotNull();
        p.setCustomer(d);
        assertThat(p.getCustomer()).isSameAs(d);
        p.setRide(d);
        p.setDispatch(d);
        assertThat(p.getRide()).isSameAs(d);
        assertThat(p.getDispatch()).isSameAs(d);
    }

    @Test
    void resilientCallerBeansAreCreated() {
        ResilientCallerConfig cfg = new ResilientCallerConfig(new DownstreamResilienceProperties());
        assertThat(cfg.customerResilientCaller()).isInstanceOf(ResilientCaller.class);
        assertThat(cfg.rideResilientCaller()).isNotNull();
        assertThat(cfg.dispatchResilientCaller()).isNotNull();
    }

    @Test
    void httpClientPropertiesDefaultsAndSetters() {
        HttpClientProperties p = new HttpClientProperties();
        assertThat(p.getConnectTimeoutMs()).isEqualTo(3000);
        assertThat(p.getReadTimeoutMs()).isEqualTo(5000);
        assertThat(p.getWriteTimeoutMs()).isEqualTo(5000);
        assertThat(p.getResponseTimeoutMs()).isEqualTo(5000);
        p.setReadTimeoutMs(10);
        p.setConnectTimeoutMs(11);
        p.setWriteTimeoutMs(12);
        p.setResponseTimeoutMs(13);
        assertThat(p.getReadTimeoutMs()).isEqualTo(10);
        assertThat(p.getResponseTimeoutMs()).isEqualTo(13);
    }

    @Test
    void webClientBeansAreBuilt() {
        WebClientConfig cfg = new WebClientConfig(new HttpClientProperties());
        WebClient ride = cfg.rideServiceWebClient("http://localhost:1/ride");
        WebClient customer = cfg.customerServiceWebClient("http://localhost:2/customer");
        WebClient dispatch = cfg.dispatchServiceWebClient("http://localhost:3/dispatch");
        assertThat(ride).isNotNull();
        assertThat(customer).isNotNull().isNotSameAs(ride);
        assertThat(dispatch).isNotNull();
    }
}
