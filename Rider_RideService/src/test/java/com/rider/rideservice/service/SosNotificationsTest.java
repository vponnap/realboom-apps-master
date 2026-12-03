package com.rider.rideservice.service;

import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.SosAlertEntity;
import com.rider.rideservice.repository.SosAlertRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Event-to-call-site mapping and origin metadata of the SOS notifications. */
class SosNotificationsTest {

    private static SosAlertEntity alert() {
        return SosAlertEntity.builder().id("a1").rideId("ride-1").userId("user-1").status("NEW")
                .lat(1.5).lng(2.5).build();
    }

    @Test
    void escalation_usesTheEscalatedEventWithOrigin() {
        NotificationRequest request = SosNotifications.forEscalation(alert(), List.of("ops-1"));

        assertThat(request.getEvent()).isEqualTo("SOS_ALERT_ESCALATED");
        assertThat(request.getEventCode()).isEqualTo("SOS_ALERT_ESCALATED");
        assertThat(request.getSourceService()).isEqualTo("rider-ride");
        assertThat(request.getEntityType()).isEqualTo("SOS_ALERT");
        assertThat(request.getEntityId()).isEqualTo("a1");
        assertThat(request.getTriggeringUserId()).isEqualTo("user-1");
        assertThat(request.getVariables()).containsOnlyKeys("alertId", "rideId", "userId", "lat", "lng");
    }

    @Test
    void scheduler_sendsTheEscalatedEvent() {
        SosAlertRepository repository = mock(SosAlertRepository.class);
        NmsServiceClient nms = mock(NmsServiceClient.class);
        SosAlertEntity alert = alert();
        when(repository.findByStatusAndCreatedAtBefore(any(), any(LocalDateTime.class))).thenReturn(List.of(alert));
        when(repository.save(any(SosAlertEntity.class))).thenAnswer(i -> i.getArgument(0));
        RideServiceProperties props = new RideServiceProperties(null, null,
                new RideServiceProperties.Sos(10, List.of("ops-1"), true), null, null);

        new SosEscalationScheduler(repository, new RideSettings(props), nms).escalateUnresolvedAlerts();

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nms).notify(captor.capture());
        assertThat(captor.getValue().getEvent()).isEqualTo("SOS_ALERT_ESCALATED");
    }
}
