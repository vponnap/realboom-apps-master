package com.matrimonial.api.dto;

import com.matrimonial.api.domain.ComplaintCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A customer's complaint about their agent. */
public record FileComplaintRequest(@NotNull ComplaintCategory category, @NotBlank @Size(max = 2000) String message) {
}
