package com.rider.pricingservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Ported from the monolith's shared.dto.ResponseObject — same response envelope. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResponseObject {
    private boolean status;
    private Object object;
    private String errorMsg;
}
