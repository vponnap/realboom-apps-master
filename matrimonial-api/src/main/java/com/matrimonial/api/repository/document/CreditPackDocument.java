package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "credit_packs")
public class CreditPackDocument {
    @Id
    private String id;

    @NotBlank
    private String name;

    @NotNull
    private DomainEnums.CreditType creditType;

    @Positive
    private int creditAmount;

    @NotNull
    private BigDecimal price;

    @NotBlank
    private String currency;

    private boolean active;

    @NotNull
    private Instant createdAt;
}
