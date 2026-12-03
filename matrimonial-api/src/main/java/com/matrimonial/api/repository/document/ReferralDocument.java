package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "referrals")
public class ReferralDocument {
    @Id
    private String id;

    @NotBlank
    private String code;

    @Indexed
    private String referrerProfileId;

    @Indexed
    private String agentUserId;

    private Integer rewardCredits;

    @NotBlank
    private String referredUserId;

    @NotNull
    private Instant createdAt;
}
