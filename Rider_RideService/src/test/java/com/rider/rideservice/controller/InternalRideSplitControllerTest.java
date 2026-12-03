package com.rider.rideservice.controller;

import com.rider.rideservice.service.RideFareSplit;
import com.rider.rideservice.service.RideSplitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The split Payment reads; the service-token check on /api/v1/internal/** is covered by ServiceOnlyPathsSecurityTest. */
class InternalRideSplitControllerTest {

    private RideSplitService splits;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        splits = mock(RideSplitService.class);
        mvc = MockMvcBuilders.standaloneSetup(new InternalRideSplitController(splits, () -> "INR")).build();
    }

    @Test
    void aFinishedRideAnswersItsSplitAndPlan() throws Exception {
        when(splits.splitOf("r1")).thenReturn(Optional.of(new RideFareSplit(new BigDecimal("100.00"),
                new BigDecimal("15.00"), new BigDecimal("85.00"), "plan-1", 2)));

        mvc.perform(get("/api/v1/internal/rides/r1/split"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rideId").value("r1"))
                .andExpect(jsonPath("$.fare.code").value("INR"))
                .andExpect(jsonPath("$.fare.value").value(100.00))
                .andExpect(jsonPath("$.platformFee.value").value(15.00))
                .andExpect(jsonPath("$.driverShare.value").value(85.00))
                .andExpect(jsonPath("$.planId").value("plan-1"))
                .andExpect(jsonPath("$.planVersion").value(2));
    }

    @Test
    void anUnknownUnfinishedOrForeignRideIs404() throws Exception {
        when(splits.splitOf("r2")).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/internal/rides/r2/split")).andExpect(status().isNotFound());
    }

    @Test
    void aRideWhoseSplitCannotBeDecidedYetIs409NeverAGuessedFee() throws Exception {
        when(splits.splitOf("r3")).thenThrow(new com.rider.rideservice.service.RideSplitUnavailableException(
                com.rider.rideservice.service.RideSplitUnavailableException.Reason.NO_PLAN, "No commission plan in force for ride r3"));

        mvc.perform(get("/api/v1/internal/rides/r3/split")).andExpect(status().isConflict());
    }
}
