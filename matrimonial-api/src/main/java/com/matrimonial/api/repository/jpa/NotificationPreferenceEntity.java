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
@Table(name = "notification_preferences")
public class NotificationPreferenceEntity {

    @Id
    private String id;

    @NotBlank
    private String userId;

    @Enumerated(EnumType.STRING)
    private DomainEnums.NotificationChannel newInterestChannel;

    @Enumerated(EnumType.STRING)
    private DomainEnums.NotificationChannel interestAcceptedChannel;

    @Enumerated(EnumType.STRING)
    private DomainEnums.NotificationChannel newMatchChannel;

    @Enumerated(EnumType.STRING)
    private DomainEnums.NotificationChannel newMessageChannel;

    @NotNull
    private Instant updatedAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
