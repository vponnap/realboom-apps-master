package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.NotificationPreference;
import org.springframework.stereotype.Component;

@Component
class NotificationPreferenceEntityMapper {

    NotificationPreferenceEntity toEntity(NotificationPreference preference) {
        if (preference == null) return null;
        return NotificationPreferenceEntity.builder()
                .id(preference.getId())
                .userId(preference.getUserId())
                .newInterestChannel(preference.getNewInterestChannel())
                .interestAcceptedChannel(preference.getInterestAcceptedChannel())
                .newMatchChannel(preference.getNewMatchChannel())
                .newMessageChannel(preference.getNewMessageChannel())
                .updatedAt(preference.getUpdatedAt())
                .build();
    }

    NotificationPreference toDomain(NotificationPreferenceEntity entity) {
        if (entity == null) return null;
        return NotificationPreference.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .newInterestChannel(entity.getNewInterestChannel())
                .interestAcceptedChannel(entity.getInterestAcceptedChannel())
                .newMatchChannel(entity.getNewMatchChannel())
                .newMessageChannel(entity.getNewMessageChannel())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
