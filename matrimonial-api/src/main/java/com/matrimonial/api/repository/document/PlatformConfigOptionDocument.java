package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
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
@Document(collection = "platform_config_options")
public class PlatformConfigOptionDocument {
    @Id
    private String id;

    @Indexed
    @NotNull
    private DomainEnums.ConfigCategory category;

    @NotBlank
    @Size(max = 100)
    private String value;

    /** The option this one sits under (a state's country, a city's state); null for a list without a hierarchy. */
    @Size(max = 100)
    private String parentValue;

    private boolean active;

    private int displayOrder;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
