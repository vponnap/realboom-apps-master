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
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /rides/history: newest first, capped page size, and a driver/customer only ever lists their own rides. */
class RideControllerHistoryTest {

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
        RideRequestEntity row = (
                RideRequestEntity.builder().id("r2").customerId("c1").driverId("drv-1").status(RideStatus.CLOSED).build());
        when(rideService.history(any(), any(), any(Pageable.class))).thenAnswer(inv -> new PageImpl<>(
                List.of(row), inv.<Pageable>getArgument(2), 1));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void aDriverListsOnlyItsOwnRidesWhateverDriverIdItSends() throws Exception {
        signIn(new AuthPrincipal("drv-1", "DRIVER", "org-a"));
        mvc.perform(get("/api/v1/ride/rides/history").param("driverId", "drv-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.content[0].id").value("r2"));
        verify(rideService).history(isNull(), eq("drv-1"), any(Pageable.class));
    }

    @Test
    void aCustomerListsOnlyItsOwnRides() throws Exception {
        signIn(new AuthPrincipal("cust-1", "CUSTOMER", "org-a"));
        mvc.perform(get("/api/v1/ride/rides/history").param("customerId", "cust-2")).andExpect(status().isOk());
        verify(rideService).history(eq("cust-1"), isNull(), any(Pageable.class));
    }

    @Test
    void theServiceIdentityKeepsNamingTheFilters() throws Exception {
        signIn(new AuthPrincipal("internal-service", "SERVICE"));
        mvc.perform(get("/api/v1/ride/rides/history").param("customerId", "cust-9").param("driverId", "drv-9"))
                .andExpect(status().isOk());
        verify(rideService).history(eq("cust-9"), eq("drv-9"), any(Pageable.class));
    }

    @Test
    void pagesAreNewestFirstWithAStableTieBreaker() throws Exception {
        signIn(new AuthPrincipal("drv-1", "DRIVER"));
        mvc.perform(get("/api/v1/ride/rides/history").param("page", "2").param("size", "10")).andExpect(status().isOk());
        Pageable pageable = capturePageable();
        assertThat(pageable.getPageNumber()).isEqualTo(2);
        assertThat(pageable.getPageSize()).isEqualTo(10);
        assertThat(pageable.getSort()).containsExactly(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }

    @Test
    void pageSizeIsCappedAndBoundsAreClamped() throws Exception {
        signIn(new AuthPrincipal("drv-1", "DRIVER"));
        mvc.perform(get("/api/v1/ride/rides/history").param("page", "-3").param("size", "5000")).andExpect(status().isOk());
        Pageable pageable = capturePageable();
        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getPageSize()).isEqualTo(RideHistoryConstants.MAX_PAGE_SIZE);
    }

    @Test
    void zeroSizeIsRaisedToOneAndDefaultIsTwenty() {
        assertThat(RideHistoryScope.pageable(0, 0).getPageSize()).isEqualTo(1);
        assertThat(RideHistoryScope.pageable(0, 20).getPageSize()).isEqualTo(20);
        assertThat(RideHistoryScope.of(null, "c", "d")).isEqualTo(new RideHistoryScope("c", "d"));
    }

    private Pageable capturePageable() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(rideService).history(any(), any(), captor.capture());
        return captor.getValue();
    }
}
