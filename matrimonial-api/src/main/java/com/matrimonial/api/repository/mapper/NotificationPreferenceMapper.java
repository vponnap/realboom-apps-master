package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.NotificationPreference;
import com.matrimonial.api.repository.document.NotificationPreferenceDocument;
import org.springframework.stereotype.Component;

@Component
public class NotificationPreferenceMapper {

    public NotificationPreferenceDocument toDocument(NotificationPreference preference) {
        if (preference == null) return null;
        return NotificationPreferenceDocument.builder()
                .id(preference.getId())
                .userId(preference.getUserId())
                .newInterestChannel(preference.getNewInterestChannel())
                .interestAcceptedChannel(preference.getInterestAcceptedChannel())
                .newMatchChannel(preference.getNewMatchChannel())
                .newMessageChannel(preference.getNewMessageChannel())
                .updatedAt(preference.getUpdatedAt())
                .build();
    }

    public NotificationPreference toDomain(NotificationPreferenceDocument document) {
        if (document == null) return null;
        return NotificationPreference.builder()
                .id(document.getId())
                .userId(document.getUserId())
                .newInterestChannel(document.getNewInterestChannel())
                .interestAcceptedChannel(document.getInterestAcceptedChannel())
                .newMatchChannel(document.getNewMatchChannel())
                .newMessageChannel(document.getNewMessageChannel())
                .updatedAt(document.getUpdatedAt())
                .build();
    }
}
