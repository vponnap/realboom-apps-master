package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPreferenceResponse {
    private DomainEnums.NotificationChannel newInterestChannel;
    private DomainEnums.NotificationChannel interestAcceptedChannel;
    private DomainEnums.NotificationChannel newMatchChannel;
    private DomainEnums.NotificationChannel newMessageChannel;
    private Instant updatedAt;
}
