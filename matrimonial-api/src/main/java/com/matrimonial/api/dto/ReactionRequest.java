package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Body of PUT /api/v1/matrimony/messages/{messageId}/reaction. */
@Data
public class ReactionRequest {

    /** Exactly one emoji (a flag, a skin-toned or joined emoji counts as one); MessagingService checks it. */
    @NotBlank
    @Size(max = 32)
    private String emoji;
}
