package com.rider.workflowservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Ported from Rider_PricingService's dto.ResponseObject — same response envelope. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResponseObject {
    private boolean status;
    private Object object;
    private String errorMsg;
}
