package com.rider.rideservice.controller;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.CashCollectionChannel;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.RideAssignmentService;
import com.rider.rideservice.service.RideCreationService;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.shared.exception.GlobalExceptionHandler;
import com.rider.rideservice.shared.exception.RideConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RideControllerConfirmCashTest {

    private static final AuthPrincipal DRIVER = new AuthPrincipal("drv-1", "DRIVER");

    private RideService rideService;
    private com.rider.rideservice.service.RideSplitService split;
    private com.rider.rideservice.client.DispatchServiceClient dispatch;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        rideService = mock(RideService.class);
        split = mock(com.rider.rideservice.service.RideSplitService.class);
        dispatch = mock(com.rider.rideservice.client.DispatchServiceClient.class);
        com.rider.rideservice.service.DirectCollectionService directCollections =
                new com.rider.rideservice.service.DirectCollectionService(rideService, split, dispatch);
        mvc = MockMvcBuilders.standaloneSetup(new RideController(rideService, mock(RideCreationService.class), mock(RideAssignmentService.class),
                mock(com.rider.rideservice.service.DriverTripService.class), directCollections))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(DRIVER, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ok_returnsEnvelopeWithRide() throws Exception {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").driverId("drv-1")
                .status(RideStatus.CLOSED).build();
        when(rideService.confirmCash("r1", DRIVER, CashCollectionChannel.CASH)).thenReturn(ride);
        mvc.perform(post("/api/v1/ride/rides/r1/confirm-cash"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object.id").value("r1"));
    }

    @Test
    void collectedViaFromTheBodyIsPassedOn_andAnEmptyBodyOrNullMeansCash() throws Exception {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").driverId("drv-1")
                .status(RideStatus.CLOSED).build();
        when(rideService.confirmCash(eq("r1"), eq(DRIVER), any())).thenReturn(ride);

        mvc.perform(post("/api/v1/ride/rides/r1/confirm-cash").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collectedVia\":\"UPI\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/ride/rides/r1/confirm-cash").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collectedVia\":\"CASH\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/ride/rides/r1/confirm-cash").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        verify(rideService).confirmCash("r1", DRIVER, CashCollectionChannel.UPI);
        verify(rideService, times(2)).confirmCash("r1", DRIVER, CashCollectionChannel.CASH);
    }

    @Test
    void anUnknownCollectedViaIs400_andNothingIsRecorded() throws Exception {
        for (String value : new String[] {"CARD", "upi", ""}) {
            mvc.perform(post("/api/v1/ride/rides/r1/confirm-cash").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"collectedVia\":\"" + value + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(false));
        }
        verify(rideService, never()).confirmCash(any(), any(), any());
    }

    @Test
    void nonDriver_is403() throws Exception {
        when(rideService.confirmCash("r1", DRIVER, CashCollectionChannel.CASH)).thenThrow(new AccessDeniedException("nope"));
        mvc.perform(post("/api/v1/ride/rides/r1/confirm-cash")).andExpect(status().isForbidden());
    }

    @Test
    void confirmCollection_passesTheChannelOn_andFixesTheSplit() throws Exception {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").driverId("drv-1")
                .status(RideStatus.CLOSED).paymentMethod("UPI").build();
        when(rideService.confirmCash("r1", DRIVER, CashCollectionChannel.UPI)).thenReturn(ride);

        mvc.perform(post("/api/v1/ride/rides/r1/confirm-collection").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"UPI\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.id").value("r1"));

        verify(rideService).confirmCash("r1", DRIVER, CashCollectionChannel.UPI);
        verify(split).splitOf(ride);
    }

    @Test
    void confirmCollection_withoutAValidChannelIs400() throws Exception {
        for (String body : new String[] {"{}", "{\"channel\":\"CARD\"}", "{\"channel\":\"\"}"}) {
            mvc.perform(post("/api/v1/ride/rides/r1/confirm-collection").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verify(rideService, never()).confirmCash(any(), any(), any());
    }

    @Test
    void getRide_showsTheDriversUpiIdToTheRidesCustomerWhilePaymentIsPending() throws Exception {
        AuthPrincipal customer = new AuthPrincipal("c1", "CUSTOMER");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(customer, null, List.of()));
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").driverId("drv-1").tenantId("t1")
                .status(RideStatus.PAYMENT_PENDING).paymentMethod("UPI").build();
        when(rideService.getRide("r1")).thenReturn(ride);
        when(rideService.lookupDriverSummary("drv-1")).thenReturn(new com.rider.rideservice.client.dto.DriverSummary(
                "drv-1", "Ravi", null, null, null, null, null, null));
        when(dispatch.getDriverUpiId("drv-1", "t1")).thenReturn(java.util.Optional.of("ravi@okbank"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/ride/rides/r1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverSummary.upiId").value("ravi@okbank"));
    }

    @Test
    void getRide_neverShowsTheUpiIdToTheDriver() throws Exception {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").driverId("drv-1")
                .status(RideStatus.PAYMENT_PENDING).paymentMethod("UPI").build();
        when(rideService.getRide("r1")).thenReturn(ride);
        when(rideService.lookupDriverSummary("drv-1")).thenReturn(new com.rider.rideservice.client.dto.DriverSummary(
                "drv-1", "Ravi", null, null, null, null, null, null));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/ride/rides/r1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverSummary.upiId").value(org.hamcrest.Matchers.nullValue()));
        verify(dispatch, never()).getDriverUpiId(any(), any());
    }

    @Test
    void conflict_is409() throws Exception {
        when(rideService.confirmCash("r1", DRIVER, CashCollectionChannel.UPI))
                .thenThrow(new RideConflictException("under review"));
        mvc.perform(post("/api/v1/ride/rides/r1/confirm-cash").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collectedVia\":\"UPI\"}"))
                .andExpect(status().isConflict());
    }
}
