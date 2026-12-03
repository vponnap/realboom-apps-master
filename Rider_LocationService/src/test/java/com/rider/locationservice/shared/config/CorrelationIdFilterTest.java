package com.rider.locationservice.shared.config;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void echoesInboundIdAndExposesItInMdcOnlyDuringTheRequest() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader(CorrelationIdFilter.HEADER, "corr-1");
        MockHttpServletResponse res = new MockHttpServletResponse();
        String[] seen = new String[1];

        filter.doFilter(req, res, (r, s) -> seen[0] = MDC.get(CorrelationIdFilter.MDC_KEY));

        assertThat(seen[0]).isEqualTo("corr-1");
        assertThat(res.getHeader(CorrelationIdFilter.HEADER)).isEqualTo("corr-1");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void mintsAnIdWhenMissingOrBlank() throws Exception {
        for (String header : new String[] {null, "  "}) {
            MockHttpServletRequest req = new MockHttpServletRequest();
            if (header != null) {
                req.addHeader(CorrelationIdFilter.HEADER, header);
            }
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilter(req, res, (r, s) -> { });

            assertThat(res.getHeader(CorrelationIdFilter.HEADER)).isNotBlank().hasSize(36);
        }
    }

    @Test
    void clearsMdcEvenWhenChainFails() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        assertThatThrownBy(() -> filter.doFilter(req, new MockHttpServletResponse(),
                (r, s) -> { throw new IllegalStateException("boom"); })).isInstanceOf(IllegalStateException.class);
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }
}
