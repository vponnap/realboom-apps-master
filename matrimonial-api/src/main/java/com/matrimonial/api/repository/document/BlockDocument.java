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
@Document(collection = "blocks")
public class BlockDocument {
    @Id
    private String id;

    @Indexed
    @NotBlank
    private String blockerProfileId;

    @Indexed
    @NotBlank
    private String blockedProfileId;

    @NotNull
    private Instant createdAt;
}
