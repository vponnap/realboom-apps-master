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
@Document(collection = "payment_transactions")
public class PaymentTransactionDocument {
    @Id
    private String id;

    @Indexed
    @NotBlank
    private String profileId;

    @NotNull
    private DomainEnums.PaymentTransactionType type;

    @NotBlank
    private String referenceId;

    @NotNull
    private BigDecimal amount;

    @NotBlank
    private String currency;

    @NotNull
    private DomainEnums.PaymentStatus status;

    @NotNull
    private DomainEnums.PaymentGatewayType gatewayType;

    private String gatewayReference;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
