package com.matrimonial.api.service.account;

import com.matrimonial.api.domain.DomainEnums.NotificationChannel;
import com.matrimonial.api.domain.NotificationPreference;
import com.matrimonial.api.dto.NotificationPreferenceRequest;
import com.matrimonial.api.dto.NotificationPreferenceResponse;
import com.matrimonial.api.repository.NotificationPreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * How a member wants to hear about each kind of event (push, email, SMS or not at all). A member who never changed anything has no
 * row, which means every event goes out as a push; a row is created the first time a default is changed.
 */
@Service
@RequiredArgsConstructor
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository repository;
    private final Clock clock;

    public NotificationPreferenceResponse get(String userId) {
        return repository.findByUserId(userId).map(NotificationPreferenceService::toResponse).orElseGet(NotificationPreferenceService::defaults);
    }

    public NotificationPreferenceResponse update(String userId, NotificationPreferenceRequest request) {
        NotificationPreference preference = repository.findByUserId(userId)
                .orElseGet(() -> NotificationPreference.builder().userId(userId).build());
        preference.setNewInterestChannel(request.getNewInterestChannel());
        preference.setInterestAcceptedChannel(request.getInterestAcceptedChannel());
        preference.setNewMatchChannel(request.getNewMatchChannel());
        preference.setNewMessageChannel(request.getNewMessageChannel());
        preference.setUpdatedAt(clock.instant());
        return toResponse(repository.save(preference));
    }

    private static NotificationPreferenceResponse defaults() {
        return NotificationPreferenceResponse.builder()
                .newInterestChannel(NotificationChannel.PUSH)
                .interestAcceptedChannel(NotificationChannel.PUSH)
                .newMatchChannel(NotificationChannel.PUSH)
                .newMessageChannel(NotificationChannel.PUSH)
                .build();
    }

    private static NotificationPreferenceResponse toResponse(NotificationPreference preference) {
        return NotificationPreferenceResponse.builder()
                .newInterestChannel(preference.getNewInterestChannel())
                .interestAcceptedChannel(preference.getInterestAcceptedChannel())
                .newMatchChannel(preference.getNewMatchChannel())
                .newMessageChannel(preference.getNewMessageChannel())
                .updatedAt(preference.getUpdatedAt())
                .build();
    }
}
