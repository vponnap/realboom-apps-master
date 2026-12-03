package com.rider.driverearningsservice.earnings.controller;


import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.earnings.dto.DriverEarningsResponse;
import com.rider.driverearningsservice.earnings.dto.DriverPaymentResponse;
import com.rider.driverearningsservice.earnings.dto.DriverPerformanceResponse;
import com.rider.driverearningsservice.earnings.dto.DriverTripTodayResponse;
import com.rider.driverearningsservice.earnings.service.DriverEarningsService;
import com.rider.driverearningsservice.incentive.controller.DriverIncentiveController;
import com.rider.driverearningsservice.incentive.dto.DriverIncentiveResponse;
import com.rider.driverearningsservice.incentive.service.DriverIncentiveService;
import com.rider.driverearningsservice.payout.controller.DriverPayoutController;
import com.rider.driverearningsservice.payout.dto.DriverPayoutResponse;
import com.rider.driverearningsservice.payout.service.DriverPayoutService;
import com.rider.driverearningsservice.security.AuthPrincipal;
import com.rider.driverearningsservice.shared.exception.DriverEarningsServiceException;
import com.rider.driverearningsservice.shared.exception.GlobalExceptionHandler;
import com.rider.driverearningsservice.shared.exception.UpstreamServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web-layer tests of the three controllers: ownership guard, delegation, status codes and error mapping. */
class DriverControllersTest {

    private static final String BASE = "/api/v1/driver-earnings/drivers/";

    private final DriverEarningsService earningsService = mock(DriverEarningsService.class);
    private final DriverPayoutService payoutService = mock(DriverPayoutService.class);
    private final DriverIncentiveService incentiveService = mock(DriverIncentiveService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                        new DriverEarningsController(earningsService),
                        new DriverPayoutController(payoutService),
                        new DriverIncentiveController(incentiveService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("d1", "DRIVER", "org-a"), null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void earningsAreReturnedForTheCallerAndForwardTheAuthorizationHeader() throws Exception {
        when(earningsService.getDriverEarnings("d1", "Bearer t")).thenReturn(new DriverEarningsResponse(
                inr("1.00"), inr("2.00"), inr("3.00"),
                inr("0.90"), inr("1.80"), inr("2.70"),
                inr("0.30"), inr("2.70"), inr("0.00"), inr("0.00"), inr("1.00"), 1L));

        mvc.perform(get(BASE + "d1/earnings").header("Authorization", "Bearer t"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthly_earnings.code").value("INR"))
                .andExpect(jsonPath("$.monthly_earnings.value").value(3.00))
                .andExpect(jsonPath("$.available_for_payout.value").value(2.70))
                .andExpect(jsonPath("$.pending_split_monthly.value").value(1.00))
                .andExpect(jsonPath("$.pending_split_rides").value(1));
    }

    @Test
    void tripsPaymentsAndPerformanceAreDelegated() throws Exception {
        when(earningsService.getDriverTripsToday("d1", null))
                .thenReturn(List.of(new DriverTripTodayResponse("r1", "CLOSED", inr("50.00"))));
        when(earningsService.getDriverPayments("d1", null))
                .thenReturn(List.of(new DriverPaymentResponse("r1", "r1", inr("50.00"), "2026-01-01T10:00:00")));
        when(earningsService.getDriverPerformance("d1", null))
                .thenReturn(new DriverPerformanceResponse(4.5, 10, 8, 2, 75.0));

        mvc.perform(get(BASE + "d1/trips-today")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rideId").value("r1")).andExpect(jsonPath("$[0].fareAmount.value").value(50.00));
        mvc.perform(get(BASE + "d1/payments")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].amount.value").value(50.00));
        mvc.perform(get(BASE + "d1/performance")).andExpect(status().isOk())
                .andExpect(jsonPath("$.completedTrips").value(8))
                .andExpect(jsonPath("$.acceptanceRate").value(75.0));
    }

    @Test
    void anotherDriversDataIsForbiddenOnEveryEndpointAndNeverReachesTheService() throws Exception {
        mvc.perform(get(BASE + "d2/earnings")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "d2/trips-today")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "d2/payments")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "d2/performance")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "d2/payout-requests")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "d2/incentives")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "d2/incentives/weekly").param("weekStart", "2026-01-05")).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "d2/incentives/calculate")).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "d2/payout-requests").contentType(MediaType.APPLICATION_JSON).content(validPayoutJson("500")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(earningsService, payoutService, incentiveService);
    }

    @Test
    void unauthenticatedCallerIsForbidden() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(get(BASE + "d1/earnings")).andExpect(status().isForbidden());
        verifyNoInteractions(earningsService);
    }

    @Test
    void upstreamFailureBecomesBadGateway() throws Exception {
        when(earningsService.getDriverEarnings(eq("d1"), any())).thenThrow(new UpstreamServiceException("ride down"));
        mvc.perform(get(BASE + "d1/earnings"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").value("ride down"));
    }

    private static Money inr(String value) {
        return Money.of(new BigDecimal(value), "INR");
    }

    private static String validPayoutJson(String amount) {
        return "{\"requestedAmount\":" + amount + ",\"accountHolderName\":\"Jane\",\"accountNumber\":\"1234567890\","
                + "\"ifscCode\":\"IFSC0001\",\"bankName\":\"Bank\"}";
    }

    @Test
    void payoutRequestReturns201() throws Exception {
        when(payoutService.requestPayout(eq("d1"), any(), eq("Bearer t"))).thenReturn(new DriverPayoutResponse(
                "p1", "d1", inr("500.00"), "PENDING", "****7890", "Bank", null, null, "2026-01-01T10:00", null));

        mvc.perform(post(BASE + "d1/payout-requests").header("Authorization", "Bearer t")
                        .contentType(MediaType.APPLICATION_JSON).content(validPayoutJson("500")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.accountNumber").value("****7890"));
    }

    @Test
    void payoutBelowMinimumOrMissingBankDetailsIsRejectedBeforeTheService() throws Exception {
        mvc.perform(post(BASE + "d1/payout-requests").contentType(MediaType.APPLICATION_JSON).content(validPayoutJson("5")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "d1/payout-requests").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestedAmount\":500,\"accountHolderName\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "d1/payout-requests").contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isBadRequest());
        verify(payoutService, never()).requestPayout(any(), any(), any());
    }

    @Test
    void payoutRequestTakesTheMoneyObjectAndRefusesABadCurrencyOrTooManyDecimals() throws Exception {
        when(payoutService.requestPayout(eq("d1"), any(), any())).thenReturn(new DriverPayoutResponse(
                "p1", "d1", inr("500.00"), "PENDING", "****7890", "Bank", null, null, "2026-01-01T10:00", null));

        mvc.perform(post(BASE + "d1/payout-requests").contentType(MediaType.APPLICATION_JSON)
                        .content(validPayoutJson("{\"code\":\"INR\",\"value\":500}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestedAmount.code").value("INR"))
                .andExpect(jsonPath("$.requestedAmount.value").value(500.00));
        mvc.perform(post(BASE + "d1/payout-requests").contentType(MediaType.APPLICATION_JSON)
                        .content(validPayoutJson("{\"code\":\"XYZ\",\"value\":500}")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "d1/payout-requests").contentType(MediaType.APPLICATION_JSON)
                        .content(validPayoutJson("{\"code\":\"INR\",\"value\":500.001}")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "d1/payout-requests").contentType(MediaType.APPLICATION_JSON)
                        .content(validPayoutJson("{\"code\":\"INR\",\"value\":5}")))
                .andExpect(status().isBadRequest());
        verify(payoutService, org.mockito.Mockito.times(1)).requestPayout(any(), any(), any());
    }

    @Test
    void payoutBusinessRuleViolationIs400() throws Exception {
        when(payoutService.requestPayout(eq("d1"), any(), any()))
                .thenThrow(new DriverEarningsServiceException("A payout request is already pending"));
        mvc.perform(post(BASE + "d1/payout-requests").contentType(MediaType.APPLICATION_JSON).content(validPayoutJson("500")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("A payout request is already pending"));
    }

    @Test
    void payoutHistoryIsReturned() throws Exception {
        when(payoutService.getPayoutHistory("d1")).thenReturn(List.of(new DriverPayoutResponse(
                "p1", "d1", inr("500.00"), "COMPLETED", "****7890", "Bank", "UTR1", null, "t", "t2")));
        mvc.perform(get(BASE + "d1/payout-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].utrNumber").value("UTR1"));
    }

    @Test
    void incentiveEndpointsDelegate() throws Exception {
        DriverIncentiveResponse inc = new DriverIncentiveResponse("i1", "d1", "TRIP_COUNT", "desc",
                inr("100.00"), "2026-01-05", "2026-01-11T10:00", "PENDING");
        when(incentiveService.calculateAndAwardIncentives("d1", "Bearer t")).thenReturn(List.of(inc));
        when(incentiveService.getDriverIncentives("d1")).thenReturn(List.of(inc));
        when(incentiveService.getWeeklyIncentives("d1", LocalDate.of(2026, 1, 5))).thenReturn(List.of(inc));

        mvc.perform(post(BASE + "d1/incentives/calculate").header("Authorization", "Bearer t"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].ruleName").value("TRIP_COUNT"));
        mvc.perform(get(BASE + "d1/incentives")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bonusAmount.value").value(100.00));
        mvc.perform(get(BASE + "d1/incentives/weekly").param("weekStart", "2026-01-05")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("i1"));
    }

    @Test
    void weeklyIncentivesWithoutDateIs400() throws Exception {
        mvc.perform(get(BASE + "d1/incentives/weekly")).andExpect(status().isBadRequest());
        verify(incentiveService, never()).getWeeklyIncentives(any(), any());
    }
}
