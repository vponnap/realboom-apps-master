package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "platform_config_options")
public class PlatformConfigOptionEntity {

    @Id
    private String id;

    @NotNull
    @Enumerated(EnumType.STRING)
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

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
