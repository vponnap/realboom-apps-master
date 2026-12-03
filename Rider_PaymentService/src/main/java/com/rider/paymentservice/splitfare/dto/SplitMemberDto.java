package com.rider.paymentservice.splitfare.dto;

import com.railcab.phone.validation.ValidPhone;
import jakarta.validation.constraints.NotBlank;

public record SplitMemberDto(
        @NotBlank @ValidPhone String phoneNumber,
        String name
) {
}
