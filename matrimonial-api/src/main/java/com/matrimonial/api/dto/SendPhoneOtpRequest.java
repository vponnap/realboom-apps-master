package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import com.railcab.phone.validation.ValidPhone;
import lombok.Data;

@Data
public class SendPhoneOtpRequest {

    @NotBlank(message = "{validation.sendPhoneOtpRequest.phoneNumber.notBlank}")
    @ValidPhone(message = "{validation.sendPhoneOtpRequest.phoneNumber.invalid}")
    private String phoneNumber;
}
