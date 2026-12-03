package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.ConsentPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** The code the customer read out, and what they consent to (empty means profile creation, publishing and contact through the agent). */
public record ConsentOtpVerifyRequest(@NotBlank @Size(max = 10) String code, Set<ConsentPurpose> purposes) {
}
