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
@Document(collection = "notification_preferences")
public class NotificationPreferenceDocument {
    @Id
    private String id;

    @Indexed(unique = true)
    @NotBlank
    private String userId;

    private DomainEnums.NotificationChannel newInterestChannel;
    private DomainEnums.NotificationChannel interestAcceptedChannel;
    private DomainEnums.NotificationChannel newMatchChannel;
    private DomainEnums.NotificationChannel newMessageChannel;

    @NotNull
    private Instant updatedAt;
}
