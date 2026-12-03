package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SendInterestRequest {

    @NotBlank(message = "{validation.receiverProfileId.notBlank}")
    private String receiverProfileId;
}
