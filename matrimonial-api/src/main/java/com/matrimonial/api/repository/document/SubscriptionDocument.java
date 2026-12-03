package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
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
@Document(collection = "subscriptions")
public class SubscriptionDocument {
    @Id
    private String id;

    @Indexed
    @NotBlank
    private String profileId;

    @NotBlank
    private String planId;

    @NotBlank
    private String paymentTransactionId;

    @NotNull
    private Instant startedAt;

    @NotNull
    private Instant expiresAt;

    @NotNull
    private DomainEnums.SubscriptionStatus status;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
