package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AddRmNoteRequest {

    @NotBlank(message = "note is required")
    @Size(max = 2000, message = "note must not exceed 2000 characters")
    private String note;
}
