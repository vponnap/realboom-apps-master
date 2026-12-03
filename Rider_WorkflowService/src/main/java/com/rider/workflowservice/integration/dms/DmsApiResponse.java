package com.rider.workflowservice.integration.dms;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Rider_DMS's CommonResponseObject envelope -- only the fields this service reads. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DmsApiResponse<T>(boolean success, String message, T responseObject) {
}
