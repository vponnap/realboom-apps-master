package com.rider.rideservice.shared.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Generic response envelope every non-GetRide endpoint in this service wraps its body in — see GlobalExceptionHandler for the error path. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResponseObject {
    @JsonPropertyDescription("true if the request succeeded, false on any handled error.")
    private boolean status;
    @JsonPropertyDescription("The actual response payload on success; null on error.")
    private Object object;
    @JsonPropertyDescription("Human-readable error message; null on success.")
    private String errorMsg;
    @JsonPropertyDescription("Machine-readable error code for errors the client handles specially (e.g. RIDE_NOT_SERVICEABLE); omitted otherwise.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String errorCode;
    @JsonPropertyDescription("Distance rules only (RIDE_NOT_AT_PICKUP, EARLY_DROP_CONFIRMATION_REQUIRED): how far the driver is from the point, in meters; omitted otherwise.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer distanceMeters;
    @JsonPropertyDescription("Distance rules only: the allowed radius of the ride's city, in meters; omitted otherwise.")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer radiusMeters;
}
