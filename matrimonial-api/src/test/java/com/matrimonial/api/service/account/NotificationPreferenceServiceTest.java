package com.matrimonial.api.service.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.matrimonial.api.domain.DomainEnums.NotificationChannel;
import com.matrimonial.api.domain.NotificationPreference;
import com.matrimonial.api.dto.NotificationPreferenceRequest;
import com.matrimonial.api.repository.NotificationPreferenceRepository;

class NotificationPreferenceServiceTest {
    private final NotificationPreferenceRepository repository = mock(NotificationPreferenceRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-10-14T10:00:00Z"), ZoneOffset.UTC);
    private final NotificationPreferenceService service = new NotificationPreferenceService(repository, clock);

    @Test
    void aMemberWhoNeverChoseGetsPushForEverything() {
        when(repository.findByUserId("u1")).thenReturn(Optional.empty());

        var preferences = service.get("u1");

        assertThat(preferences.getNewInterestChannel()).isEqualTo(NotificationChannel.PUSH);
        assertThat(preferences.getNewMessageChannel()).isEqualTo(NotificationChannel.PUSH);
        assertThat(preferences.getUpdatedAt()).isNull();
    }

    @Test
    void theFirstChangeCreatesTheRowAndLaterChangesUpdateIt() {
        NotificationPreference[] saved = new NotificationPreference[1];
        when(repository.findByUserId("u1")).thenAnswer(call -> Optional.ofNullable(saved[0]));
        when(repository.save(any(NotificationPreference.class))).thenAnswer(call -> {
            saved[0] = call.getArgument(0);
            return saved[0];
        });

        service.update("u1", request(NotificationChannel.EMAIL, NotificationChannel.PUSH));
        var second = service.update("u1", request(NotificationChannel.SMS, NotificationChannel.NONE));

        assertThat(saved[0].getUserId()).isEqualTo("u1");
        assertThat(second.getNewInterestChannel()).isEqualTo(NotificationChannel.SMS);
        assertThat(second.getNewMessageChannel()).isEqualTo(NotificationChannel.NONE);
        assertThat(second.getUpdatedAt()).isEqualTo(Instant.parse("2026-10-14T10:00:00Z"));
        assertThat(service.get("u1").getNewInterestChannel()).isEqualTo(NotificationChannel.SMS);
    }

    private static NotificationPreferenceRequest request(NotificationChannel interest, NotificationChannel message) {
        return NotificationPreferenceRequest.builder().newInterestChannel(interest).interestAcceptedChannel(NotificationChannel.PUSH)
                .newMatchChannel(NotificationChannel.PUSH).newMessageChannel(message).build();
    }
}
