package com.rider.rideservice.controller;

import com.rider.rideservice.dto.AssignDriverRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.service.RideAssignmentService;
import com.rider.rideservice.service.RideCreationService;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.service.ScheduledRideService;
import com.rider.rideservice.serviceability.RideNotServiceableException;
import com.rider.rideservice.serviceability.ServiceabilityConstants;
import com.rider.rideservice.shared.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Booking refusals come back as 422 with errorCode in the envelope; assign-driver carries the pickup distance. */
class RideControllerServiceabilityTest {

    private static final String CREATE_BODY = """
            {"customerId":"c1","pickupLat":17.41,"pickupLng":78.51,"dropLat":17.45,"dropLng":78.55,"vehicleType":"AUTO"}
            """;
    private static final String SCHEDULE_BODY = """
            {"customerId":"c1","pickupLat":17.41,"pickupLng":78.51,"dropLat":17.45,"dropLng":78.55,
             "vehicleType":"AUTO","scheduledAt":"2099-01-01T10:00:00"}
            """;

    private RideCreationService creation;
    private RideAssignmentService assignment;
    private ScheduledRideService scheduled;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        creation = mock(RideCreationService.class);
        assignment = mock(RideAssignmentService.class);
        scheduled = mock(ScheduledRideService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new RideController(mock(RideService.class), creation, assignment,
                                mock(com.rider.rideservice.service.DriverTripService.class), mock(com.rider.rideservice.service.DirectCollectionService.class)),
                        new ScheduledRideController(scheduled))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private void refuseCreate(String code, String message) {
        when(creation.createRide(any())).thenThrow(new RideNotServiceableException(code, message));
    }

    @Test
    void notServiceable_is422WithErrorCode() throws Exception {
        refuseCreate(ServiceabilityConstants.RIDE_NOT_SERVICEABLE, ServiceabilityConstants.MESSAGE_NOT_SERVICEABLE);

        mvc.perform(post("/api/v1/ride/rides").contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.object").doesNotExist())
                .andExpect(jsonPath("$.errorMsg").value(ServiceabilityConstants.MESSAGE_NOT_SERVICEABLE))
                .andExpect(jsonPath("$.errorCode").value(ServiceabilityConstants.RIDE_NOT_SERVICEABLE));
    }

    @Test
    void dropOutsideArea_is422WithErrorCode() throws Exception {
        refuseCreate(ServiceabilityConstants.RIDE_DROP_OUTSIDE_AREA, ServiceabilityConstants.MESSAGE_DROP_OUTSIDE_AREA);

        mvc.perform(post("/api/v1/ride/rides").contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value(ServiceabilityConstants.RIDE_DROP_OUTSIDE_AREA));
    }

    @Test
    void pickupRestricted_is422WithErrorCode() throws Exception {
        refuseCreate(ServiceabilityConstants.RIDE_PICKUP_RESTRICTED, ServiceabilityConstants.MESSAGE_PICKUP_RESTRICTED);

        mvc.perform(post("/api/v1/ride/rides").contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value(ServiceabilityConstants.RIDE_PICKUP_RESTRICTED));
    }

    @Test
    void areaNotServed_is422WithThePlaceToAskForServiceIn() throws Exception {
        when(scheduled.scheduleRide(any())).thenThrow(new RideNotServiceableException(
                ServiceabilityConstants.RIDE_AREA_NOT_SERVED, ServiceabilityConstants.MESSAGE_AREA_NOT_SERVED,
                new com.rider.rideservice.operator.AreaNotServed("loc-vjw", "BESTRIDE_RIDER_APP", "VJW")));

        mvc.perform(post("/api/v1/ride/rides/scheduled").contentType(MediaType.APPLICATION_JSON).content(SCHEDULE_BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value(ServiceabilityConstants.RIDE_AREA_NOT_SERVED))
                .andExpect(jsonPath("$.object.locationId").value("loc-vjw"))
                .andExpect(jsonPath("$.object.applicationCode").value("BESTRIDE_RIDER_APP"))
                .andExpect(jsonPath("$.object.cityCode").value("VJW"));
    }

    @Test
    void scheduledRefusal_is422WithErrorCode() throws Exception {
        when(scheduled.scheduleRide(any())).thenThrow(new RideNotServiceableException(
                ServiceabilityConstants.RIDE_NOT_SERVICEABLE, ServiceabilityConstants.MESSAGE_NOT_SERVICEABLE));

        mvc.perform(post("/api/v1/ride/rides/scheduled").contentType(MediaType.APPLICATION_JSON).content(SCHEDULE_BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value(ServiceabilityConstants.RIDE_NOT_SERVICEABLE));
    }

    @Test
    void createdRide_exposesCityAndLongPickupFee_andOmitsErrorCode() throws Exception {
        when(creation.createRide(any())).thenReturn(RideRequestEntity.builder().id("r1").status(RideStatus.SEARCHING)
                .cityCode("HYD").longPickupFee(new BigDecimal("12.50")).build());

        mvc.perform(post("/api/v1/ride/rides").contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.object.cityCode").value("HYD"))
                .andExpect(jsonPath("$.object.longPickupFee.value").value(12.5))
                .andExpect(jsonPath("$.errorCode").doesNotExist());
    }

    @Test
    void assignDriver_passesThePickupDistance() throws Exception {
        when(assignment.assign(any(), any())).thenReturn(RideRequestEntity.builder().id("r1")
                .status(RideStatus.DRIVER_ASSIGNED).driverId("drv-1").build());

        mvc.perform(post("/api/v1/ride/rides/r1/assign-driver").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"drv-1\",\"pickupDistanceKm\":6.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.driverId").value("drv-1"));

        verify(assignment).assign("r1", new AssignDriverRequest("drv-1", 6.5));
    }

    @Test
    void assignDriver_withoutADistance_stillWorks() throws Exception {
        when(assignment.assign(any(), any())).thenReturn(RideRequestEntity.builder().id("r1").build());

        mvc.perform(post("/api/v1/ride/rides/r1/assign-driver").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"drv-1\"}"))
                .andExpect(status().isOk());

        verify(assignment).assign("r1", new AssignDriverRequest("drv-1", null));
    }

    @Test
    void assignDriver_negativeDistance_is400() throws Exception {
        mvc.perform(post("/api/v1/ride/rides/r1/assign-driver").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"drv-1\",\"pickupDistanceKm\":-1}"))
                .andExpect(status().isBadRequest());
    }
}
