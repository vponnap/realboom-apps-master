package com.rider.customerservice.rating.customerrating.adapter.in;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.customerservice.rating.customerrating.application.CustomerRatingService;
import com.rider.customerservice.rating.customerrating.application.CustomerRatingView;
import com.rider.customerservice.rating.customerrating.application.SubmitCustomerRatingCommand;
import com.rider.customerservice.security.AuthPrincipal;
import com.rider.customerservice.shared.exception.ConflictException;
import com.rider.customerservice.shared.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/v1/customer/rides/{rideId}/customer-rating: validation, identity from the token, status mapping. */
class CustomerRatingControllerTest {

    private static final String PATH = "/api/v1/customer/rides/r1/customer-rating";

    private CustomerRatingService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(CustomerRatingService.class);
        mvc = MockMvcBuilders.standaloneSetup(new CustomerRatingController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("drv-1", "DRIVER", "org-a"), null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static String body(Object rating, String comment) {
        return "{\"rating\":" + rating + (comment == null ? "" : ",\"comment\":\"" + comment + "\"") + "}";
    }

    @Test
    void created_returnsTheBareRating_withTheCallerAndOrganizationFromTheToken() throws Exception {
        when(service.submit(any())).thenReturn(new CustomerRatingView("id-1", "r1", "cust-1", "drv-1", 5, "great",
                Instant.parse("2026-11-08T10:00:00Z")));

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).header("Authorization", "Bearer t")
                        .content(body(5, "great")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("id-1"))
                .andExpect(jsonPath("$.rideId").value("r1"))
                .andExpect(jsonPath("$.customerId").value("cust-1"))
                .andExpect(jsonPath("$.driverId").value("drv-1"))
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.comment").value("great"))
                .andExpect(jsonPath("$.createdAt").value("2026-11-08T10:00:00Z"));

        ArgumentCaptor<SubmitCustomerRatingCommand> sent = ArgumentCaptor.forClass(SubmitCustomerRatingCommand.class);
        verify(service).submit(sent.capture());
        assertThat(sent.getValue()).isEqualTo(new SubmitCustomerRatingCommand("r1", "drv-1", true, "org-a",
                "Bearer t", 5, "great"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "6", "null"})
    void ratingOutsideOneToFiveOrMissing_is400(String rating) throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(rating, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(service);
    }

    @Test
    void commentOver500Characters_is400() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(4, "x".repeat(501))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void notTheRidesDriver_is403() throws Exception {
        when(service.submit(any())).thenThrow(new AccessDeniedException("You can only rate the rider of a ride you drove."));
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(4, null)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("You can only rate the rider of a ride you drove."));
    }

    @Test
    void alreadyRated_is409WithTheMessage() throws Exception {
        when(service.submit(any())).thenThrow(new ConflictException("You have already rated this rider for this ride."));
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(4, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("You have already rated this rider for this ride."));
    }

    @Test
    void rideServiceDown_is503() throws Exception {
        when(service.submit(any())).thenThrow(new DownstreamUnavailableException("ride-service",
                DownstreamUnavailableException.Reason.FAILED, null));
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(4, null)))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void noAuthenticatedCaller_is403AndTheServiceIsNotCalled() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(4, null)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
}
