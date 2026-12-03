package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class TypingIndicatorRequest {

    @NotBlank(message = "{validation.conversationId.notBlank}")
    private String conversationId;

    private boolean typing;
}
