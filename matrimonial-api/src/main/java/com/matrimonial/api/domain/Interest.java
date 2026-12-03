package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Interest {
    private String id;

    @NotBlank
    private String senderProfileId;

    @NotBlank
    private String receiverProfileId;

    @NotNull
    private DomainEnums.InterestStatus status;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
