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

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "refunds")
public class RefundDocument {
    @Id
    private String id;

    @Indexed(unique = true)
    @NotBlank
    private String paymentTransactionId;

    @Indexed
    @NotBlank
    private String profileId;

    @NotNull
    private BigDecimal amount;

    @NotBlank
    private String currency;

    @NotNull
    private DomainEnums.RefundStatus status;

    @NotBlank
    private String issuedByUserId;

    @NotBlank
    private String reason;

    private String gatewayReference;

    private String entitlementOutcome;

    private String failureReason;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
