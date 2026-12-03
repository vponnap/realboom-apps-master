package com.rider.rideservice.controller;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.DriverTripService;
import com.rider.rideservice.service.RideAssignmentService;
import com.rider.rideservice.service.RideCreationService;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.shared.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A ride's fare split is shown in history to that ride's own driver only, never to the customer or another driver. */
class RideControllerHistorySplitTest {

    private RideService rideService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        rideService = mock(RideService.class);
        mvc = MockMvcBuilders.standaloneSetup(new RideController(rideService, mock(RideCreationService.class),
                        mock(RideAssignmentService.class), mock(DriverTripService.class), mock(com.rider.rideservice.service.DirectCollectionService.class)))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").driverId("drv-1")
                .status(RideStatus.CLOSED).finalFare(new BigDecimal("100.00"))
                .platformFee(new BigDecimal("15.00")).driverShare(new BigDecimal("85.00")).build();
        when(rideService.history(isNull(), eq("drv-1"), any())).thenReturn(new PageImpl<>(List.of(ride), PageRequest.of(0, 20), 1));
        when(rideService.history(eq("c1"), isNull(), any())).thenReturn(new PageImpl<>(List.of(ride), PageRequest.of(0, 20), 1));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void signIn(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void theRidesDriverSeesTheSplit() throws Exception {
        signIn(new AuthPrincipal("drv-1", "DRIVER"));
        mvc.perform(get("/api/v1/ride/rides/history").param("driverId", "drv-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.content[0].platformFee.value").value(15.00))
                .andExpect(jsonPath("$.object.content[0].driverShare.value").value(85.00));
    }

    @Test
    void theCustomerDoesNotSeeTheSplit() throws Exception {
        signIn(new AuthPrincipal("c1", "CUSTOMER"));
        mvc.perform(get("/api/v1/ride/rides/history").param("customerId", "c1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.content[0].id").value("r1"))
                .andExpect(jsonPath("$.object.content[0].platformFee").doesNotExist())
                .andExpect(jsonPath("$.object.content[0].driverShare").doesNotExist());
    }

    @Test
    void anotherDriverDoesNotSeeTheSplit() throws Exception {
        // A driver only ever reads their own history (RideHistoryScope): asking for drv-1's rides as drv-2 returns drv-2's
        // own (here empty) rides, so drv-1's ride and its split never reach drv-2.
        when(rideService.history(isNull(), eq("drv-2"), any())).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        signIn(new AuthPrincipal("drv-2", "DRIVER"));
        mvc.perform(get("/api/v1/ride/rides/history").param("driverId", "drv-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.content").isEmpty());
        verify(rideService, never()).history(isNull(), eq("drv-1"), any());
    }
}
