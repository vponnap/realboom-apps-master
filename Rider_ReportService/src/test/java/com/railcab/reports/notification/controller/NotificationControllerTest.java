package com.railcab.reports.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.notification.model.Notification;
import com.railcab.reports.notification.repository.NotificationRepository;
import com.railcab.reports.notification.service.NotificationService;
import com.railcab.reports.security.ReportsPrincipal;
import com.railcab.reports.testsupport.TestAuth;

class NotificationControllerTest {

    private NotificationRepository repository;
    private NotificationService service;
    private SimpMessagingTemplate messaging;
    private NotificationController controller;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationRepository.class);
        service = mock(NotificationService.class);
        messaging = mock(SimpMessagingTemplate.class);
        controller = new NotificationController(repository, service, messaging);
        TestAuth.login("u1", "t1");
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    private static CommonRequestObject request(Object body) {
        return CommonRequestObject.buildRequest(true, null, body);
    }

    @Test
    void unreadNotificationsBelongToTheSignedInUser() {
        when(repository.findUnreadByUserId("u1")).thenReturn(List.of(new Notification()));

        assertThat(controller.getUserNotifications().getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(repository).findUnreadByUserId("u1");
        TestAuth.clear();
        assertThatThrownBy(controller::getUserNotifications).isInstanceOf(RuntimeException.class);
    }

    @Test
    void onlyTheOwnerCanMarkANotificationAsRead() {
        Notification mine = new Notification();
        mine.setId("n1");
        mine.setUserId("u1");
        Notification theirs = new Notification();
        theirs.setId("n2");
        theirs.setUserId("someone-else");
        when(repository.findById("n1")).thenReturn(Optional.of(mine));
        when(repository.findById("n2")).thenReturn(Optional.of(theirs));
        when(repository.findById("n3")).thenReturn(Optional.empty());

        assertThat(controller.markAsRead(request(Map.of("id", "n1"))).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(mine.isRead()).isTrue();
        verify(repository).update(mine);

        assertThat(controller.markAsRead(request(Map.of("id", "n2"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(theirs.isRead()).isFalse();
        assertThat(controller.markAsRead(request(Map.of("id", "n3"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.markAsRead(request(Map.of("title", "x"))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void broadcastsAreScopedToTheSendersOrganization() {
        Notification note = new Notification();
        ReportsPrincipal member = new ReportsPrincipal("u1", null, List.of(), "t1", false);
        ReportsPrincipal tenantless = new ReportsPrincipal("u2", null, List.of(), null, false);

        controller.sendNotification(note, new UsernamePasswordAuthenticationToken(member, null));
        controller.sendGlobalNotification(note, new UsernamePasswordAuthenticationToken(member, null));
        verify(service, org.mockito.Mockito.times(2)).sendGlobalNotification(note, "t1");

        controller.sendNotification(note, new UsernamePasswordAuthenticationToken(tenantless, null));
        controller.sendGlobalNotification(note, null);
        verify(service, never()).sendGlobalNotification(any(), eq("t2"));
        verify(service, org.mockito.Mockito.times(2)).sendGlobalNotification(any(), anyString());
    }

    @Test
    void testNotificationIsPushedToTheCallersQueue() {
        assertThat(controller.notifyUser()).isEqualTo("Notification sent");

        verify(messaging).convertAndSendToUser(eq("u1"), eq("/queue/notifications"), any(Map.class));
    }
}
