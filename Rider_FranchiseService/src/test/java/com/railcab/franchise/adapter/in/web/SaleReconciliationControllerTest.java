package com.railcab.franchise.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.railcab.franchise.application.SaleReconciliationUseCase;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.reconciliation.MismatchType;
import com.railcab.franchise.domain.reconciliation.ReconciliationRun;
import com.railcab.franchise.domain.reconciliation.ReconciliationRunStatus;
import com.railcab.franchise.domain.reconciliation.SaleReconciler;

/** The nightly runs as staff read them: always the caller's own organization (from the token). */
class SaleReconciliationControllerTest {

    private static final String PATH = "/api/v1/franchise/ledger/sale-checks/nightly";
    private static final ReconciliationRun RUN = new ReconciliationRun("run-1", "org-a", LocalDate.parse("2026-11-09"),
            ReconciliationRunStatus.MISMATCHED, 1, Instant.parse("2026-11-10T03:00:00Z"), Instant.parse("2026-11-10T03:00:05Z"), 3, 3, 2, 1,
            false, null);

    private final SaleReconciliationUseCase reconciliation = mock(SaleReconciliationUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new UsernamePasswordAuthenticationToken("staff-1", null, List.of());
        auth.setDetails(new CallerDetails("org-a", false));
        SecurityContextHolder.getContext().setAuthentication(auth);
        mvc = MockMvcBuilders.standaloneSetup(new SaleReconciliationController(reconciliation))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsTheCallersOwnRuns() throws Exception {
        when(reconciliation.runs(eq("org-a"), any())).thenReturn(new Paging.Result<>(List.of(RUN), 0, 20, 1));

        mvc.perform(get(PATH).param("tenantId", "org-b")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].status").value("MISMATCHED"))
                .andExpect(jsonPath("$.responseObject.items[0].businessDay").value("2026-11-09"));
        verify(reconciliation, never()).runs(eq("org-b"), any());
    }

    @Test
    void readsOneRunWithItsVerticalsAndMismatches() throws Exception {
        when(reconciliation.run(eq("org-a"), eq("run-1"), any())).thenReturn(new SaleReconciliationUseCase.RunDetail(RUN,
                List.of(new SaleReconciler.VerticalTotal("RIDE_COMPLETED", 3, new BigDecimal("300.00"), 3, new BigDecimal("320.00"), 2, 1)),
                new Paging.Result<>(List.of(new SaleReconciler.Mismatch("ride-3", "RIDE_COMPLETED", MismatchType.AMOUNT_DIFFERS,
                        new BigDecimal("100.00"), new BigDecimal("120.00"), "gross 120.00 in Wallet, 100.00 in Franchise")), 0, 50, 1)));

        mvc.perform(get(PATH + "/run-1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.verticals[0].walletGross").value(320.00))
                .andExpect(jsonPath("$.responseObject.mismatches.items[0].type").value("AMOUNT_DIFFERS"));
    }

    @Test
    void anotherOrganizationsRunIsNotFound() throws Exception {
        when(reconciliation.run(eq("org-a"), eq("run-b"), any())).thenThrow(FranchiseException.notFound("Reconciliation run not found"));

        mvc.perform(get(PATH + "/run-b")).andExpect(status().isNotFound());
    }
}
