package com.matrimonial.api.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReviewDecisionRequest {

    @Size(max = 1000, message = "Notes must not exceed 1000 characters")
    private String notes;
}
