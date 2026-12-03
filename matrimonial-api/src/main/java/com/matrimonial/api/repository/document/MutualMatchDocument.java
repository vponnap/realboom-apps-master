package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "mutual_matches")
public class MutualMatchDocument {
    @Id
    private String id;

    @NotBlank
    private String profileAId;

    @NotBlank
    private String profileBId;

    private String originInterestId;

    @NotNull
    private DomainEnums.MutualMatchStatus status;

    @NotNull
    private Instant createdAt;

    private Instant unmatchedAt;

    private String unmatchedByProfileId;
}
