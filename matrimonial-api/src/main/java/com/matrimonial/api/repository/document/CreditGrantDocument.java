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
@Document(collection = "credit_grants")
public class CreditGrantDocument {
    @Id
    private String id;

    @NotBlank
    private String profileId;

    @NotNull
    private DomainEnums.CreditType creditType;

    private int creditAmount;

    @Indexed(unique = true)
    @NotBlank
    private String paymentTransactionId;

    @NotNull
    private Instant createdAt;
}
