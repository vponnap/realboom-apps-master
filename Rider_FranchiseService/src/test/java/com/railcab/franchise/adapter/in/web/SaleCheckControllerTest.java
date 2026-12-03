package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.SaleJournalCheckService;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;

/** The staff comparison: always the caller's own organization (from the token), never one named in the request. */
class SaleCheckControllerTest {
    private static final String PATH = "/api/v1/franchise/ledger/sale-checks";
    private static final Instant FROM = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-11-08T00:00:00Z");

    private final SaleJournalCheckService checks = mock(SaleJournalCheckService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken("staff-1", null, List.of());
        auth.setDetails(new CallerDetails("org-a", false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        mvc = MockMvcBuilders.standaloneSetup(new SaleCheckController(checks)).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void comparesTheCallersOwnOrganizationOverTheWindow() throws Exception {
        when(checks.check("org-a", FROM, TO)).thenReturn(new SaleJournalCheckService.Report(FROM, TO, 3, 1, 1, 1, false,
                List.of(new SaleJournalCheckService.EventCheck("e3", "RIDE_COMPLETED", SaleJournalCheckService.Outcome.DIFFERENT,
                        List.of("PLATFORM/-: 11.00 in Wallet, 10.00 in the ledger")))));

        mvc.perform(get(PATH).param("from", FROM.toString()).param("to", TO.toString()).param("tenantId", "org-b"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.checked").value(3))
                .andExpect(jsonPath("$.responseObject.different").value(1))
                .andExpect(jsonPath("$.responseObject.events[0].differences[0]").value("PLATFORM/-: 11.00 in Wallet, 10.00 in the ledger"));
        verify(checks, never()).check(org.mockito.ArgumentMatchers.eq("org-b"), any(), any());
    }

    @Test
    void aBackwardWindowIsA400() throws Exception {
        when(checks.check("org-a", TO, FROM)).thenThrow(FranchiseException.invalid("from must be before to"));

        mvc.perform(get(PATH).param("from", TO.toString()).param("to", FROM.toString())).andExpect(status().isBadRequest());
    }
}
