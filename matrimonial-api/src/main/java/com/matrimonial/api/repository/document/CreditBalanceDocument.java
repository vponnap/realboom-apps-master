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
@Document(collection = "credit_balances")
public class CreditBalanceDocument {
    @Id
    private String id;

    @Indexed
    @NotBlank
    private String profileId;

    @NotNull
    private DomainEnums.CreditType creditType;

    private int balance;

    @NotNull
    private Instant updatedAt;
}
