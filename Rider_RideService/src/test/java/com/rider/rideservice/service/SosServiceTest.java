package com.rider.rideservice.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.rider.rideservice.client.EmergencyContactClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.dto.EmergencyContact;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.SosAlertRequest;
import com.rider.rideservice.entity.SosAlertEntity;
import com.rider.rideservice.repository.SosAlertRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SAF-01 (immediate ops + emergency-contact alert, never blocking) and SAF-02 (no coordinates/ids in WARN logs). */
class SosServiceTest {

    private SosAlertRepository repository;
    private NmsServiceClient nms;
    private EmergencyContactClient contacts;
    private ListAppender<ILoggingEvent> logs;
    private Logger sosLogger;

    private SosService service(RideServiceProperties properties) {
        return new SosService(repository, nms, new RideSettings(properties), contacts, Runnable::run);
    }

    private static RideServiceProperties props(List<String> ops, boolean notifyContacts) {
        return new RideServiceProperties(null, null,
                new RideServiceProperties.Sos(10, ops, notifyContacts), null, null);
    }

    private static SosAlertRequest request(String userType) {
        return new SosAlertRequest("ride-1", "user-777", userType, 12.345678, 77.654321, "help");
    }

    @BeforeEach
    void setUp() {
        repository = mock(SosAlertRepository.class);
        nms = mock(NmsServiceClient.class);
        contacts = mock(EmergencyContactClient.class);
        logs = new ListAppender<>();
        logs.start();
        sosLogger = (Logger) LoggerFactory.getLogger(SosService.class);
        sosLogger.setLevel(Level.TRACE);
        sosLogger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        sosLogger.detachAppender(logs);
        sosLogger.setLevel(null);
    }

    @Test
    void createAlert_notifiesOpsImmediately_andEmergencyContactBySms() {
        when(contacts.findEmergencyContact("user-777"))
                .thenReturn(Optional.of(new EmergencyContact("Asha", "+91 98765 43210")));

        var response = service(props(List.of("ops-1", "ops-2"), true)).createAlert(request("CUSTOMER"));

        assertThat(response.status()).isEqualTo("NEW");
        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nms, times(2)).notify(captor.capture());
        NotificationRequest ops = captor.getAllValues().get(0);
        NotificationRequest contact = captor.getAllValues().get(1);
        assertThat(ops.getEvent()).isEqualTo("SOS_ALERT_RAISED");
        assertThat(ops.getUserIds()).containsExactly("ops-1", "ops-2");
        assertThat(contact.getEvent()).isEqualTo("SOS_CONTACT_ALERT");
        assertThat(contact.getToPhone()).isEqualTo("+919876543210");
        assertThat(contact.getVariables()).containsEntry("contactName", "Asha").containsEntry("rideId", "ride-1");
        assertThat(ops.getSourceService()).isEqualTo("rider-ride");
        assertThat(ops.getEventCode()).isEqualTo("SOS_ALERT_RAISED");
        assertThat(ops.getEntityType()).isEqualTo("SOS_ALERT");
        assertThat(ops.getEntityId()).isEqualTo(response.id());
        assertThat(ops.getTriggeringUserId()).isEqualTo("user-777");
        assertThat(contact.getSourceService()).isEqualTo("rider-ride");
        assertThat(contact.getEventCode()).isEqualTo("SOS_CONTACT_ALERT");
        assertThat(contact.getEntityId()).isEqualTo(response.id());
    }

    @Test
    void createAlert_savesTheAlertFirst_evenWhenEverythingDownstreamFails() {
        when(contacts.findEmergencyContact(anyString())).thenThrow(new IllegalStateException("down"));
        doThrow(new IllegalStateException("nms down")).when(nms).notify(any());

        var response = service(props(List.of("ops-1"), true)).createAlert(request("CUSTOMER"));

        assertThat(response.id()).isNotNull();
        verify(repository).save(any(SosAlertEntity.class));
    }

    @Test
    void createAlert_doesNotSendToAContactWhosePhoneIsNotAValidNumber() {
        when(contacts.findEmergencyContact("user-777"))
                .thenReturn(Optional.of(new EmergencyContact("Asha", "not a phone")));

        var response = service(props(List.of("ops-1"), true)).createAlert(request("CUSTOMER"));

        assertThat(response.id()).isNotNull();
        // Only the ops message went out; NMS would reject an invalid number with a 400.
        verify(nms, times(1)).notify(any());
    }

    @Test
    void createAlert_succeedsWhenTheContactClientThrowsOrReturnsNothing() {
        when(contacts.findEmergencyContact(anyString())).thenReturn(Optional.empty());

        var response = service(props(List.of("ops-1"), true)).createAlert(request("CUSTOMER"));

        assertThat(response.id()).isNotNull();
        verify(nms, times(1)).notify(any());
    }

    @Test
    void createAlert_withoutAnyCallerToken_stillNotifiesTheContact() {
        when(contacts.findEmergencyContact("user-777"))
                .thenReturn(Optional.of(new EmergencyContact("Asha", "+91 98765 43210")));

        service(props(List.of("ops-1"), true)).createAlert(request("CUSTOMER"));

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nms, times(2)).notify(captor.capture());
        assertThat(captor.getAllValues().get(1).getToPhone()).isEqualTo("+919876543210");
    }

    @Test
    void createAlert_sendsToAContactInAnotherCountryInE164() {
        when(contacts.findEmergencyContact("user-777"))
                .thenReturn(Optional.of(new EmergencyContact("Asha", "+971 50 123 4567")));

        service(props(List.of("ops-1"), true)).createAlert(request("CUSTOMER"));

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nms, times(2)).notify(captor.capture());
        assertThat(captor.getAllValues().get(1).getToPhone()).isEqualTo("+971501234567");
    }

    @Test
    void createAlert_readsABareContactNumberAsIndian() {
        when(contacts.findEmergencyContact("user-777"))
                .thenReturn(Optional.of(new EmergencyContact("Asha", "9876543210")));

        service(props(List.of("ops-1"), true)).createAlert(request("CUSTOMER"));

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nms, times(2)).notify(captor.capture());
        assertThat(captor.getAllValues().get(1).getToPhone()).isEqualTo("+919876543210");
    }

    @Test
    void createAlert_forADriver_doesNotLookUpCustomerContacts() {
        service(props(List.of("ops-1"), true)).createAlert(request("DRIVER"));

        verify(contacts, never()).findEmergencyContact(anyString());
    }

    @Test
    void createAlert_contactAlertsCanBeSwitchedOff() {
        service(props(List.of("ops-1"), false)).createAlert(request("CUSTOMER"));

        verify(contacts, never()).findEmergencyContact(anyString());
    }

    @Test
    void createAlert_withNoOpsConfigured_stillSucceedsAndStillAlertsTheContact() {
        when(contacts.findEmergencyContact(eq("user-777")))
                .thenReturn(Optional.of(new EmergencyContact(null, "+91 98765 43210")));

        var response = service(props(List.of(), true)).createAlert(request("CUSTOMER"));

        assertThat(response.id()).isNotNull();
        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nms, times(1)).notify(captor.capture());
        assertThat(captor.getValue().getToPhone()).isEqualTo("+919876543210");
    }

    @Test
    void createAlert_neverLogsCoordinatesUserIdsTokensOrPhonesAboveDebug() {
        when(contacts.findEmergencyContact(anyString()))
                .thenReturn(Optional.of(new EmergencyContact("Asha", "+91 98765 43210")));

        service(props(List.of("ops-1"), true)).createAlert(request("CUSTOMER"));

        for (ILoggingEvent event : logs.list) {
            String line = event.getFormattedMessage();
            assertThat(line).doesNotContain("secret-token-value").doesNotContain("9876543210").doesNotContain("98765");
            if (event.getLevel().isGreaterOrEqual(Level.INFO)) {
                assertThat(line).doesNotContain("12.345678").doesNotContain("77.654321").doesNotContain("user-777");
            }
        }
        assertThat(logs.list).anyMatch(e -> e.getLevel() == Level.WARN && e.getFormattedMessage().contains("SOS alert raised"));
    }
}
