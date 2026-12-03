package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "search_activities")
@CompoundIndex(name = "profile_searched_at", def = "{'profileId': 1, 'searchedAt': 1}")
public class SearchActivityDocument {
    @Id
    private String id;
    @NotBlank
    private String profileId;
    @NotNull
    private Instant searchedAt;
}
