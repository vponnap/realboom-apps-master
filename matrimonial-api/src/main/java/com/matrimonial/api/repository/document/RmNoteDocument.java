package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
@Document(collection = "rm_notes")
public class RmNoteDocument {
    @Id
    private String id;

    @Indexed
    @NotBlank
    private String profileId;

    @NotBlank
    private String opsUserId;

    @NotBlank
    @Size(max = 2000)
    private String note;

    @NotNull
    private Instant createdAt;
}
