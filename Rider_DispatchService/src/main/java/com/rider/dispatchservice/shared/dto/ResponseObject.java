package com.rider.dispatchservice.shared.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Same response/error envelope shape used across the monolith and its extracted services. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResponseObject {
    private boolean status;
    private Object object;
    private String errorMsg;
    /** Machine-readable reason of a refusal the client acts on (for example SUBSCRIPTION_REQUIRED); absent otherwise. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String errorCode;
}
