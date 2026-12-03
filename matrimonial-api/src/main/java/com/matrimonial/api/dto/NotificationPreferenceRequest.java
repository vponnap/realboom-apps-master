package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPreferenceRequest {

    @NotNull(message = "{validation.notificationPreferenceRequest.newInterestChannel.notNull}")
    private DomainEnums.NotificationChannel newInterestChannel;

    @NotNull(message = "{validation.notificationPreferenceRequest.interestAcceptedChannel.notNull}")
    private DomainEnums.NotificationChannel interestAcceptedChannel;

    @NotNull(message = "{validation.notificationPreferenceRequest.newMatchChannel.notNull}")
    private DomainEnums.NotificationChannel newMatchChannel;

    @NotNull(message = "{validation.notificationPreferenceRequest.newMessageChannel.notNull}")
    private DomainEnums.NotificationChannel newMessageChannel;
}
