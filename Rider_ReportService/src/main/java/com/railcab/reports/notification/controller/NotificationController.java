package com.railcab.reports.notification.controller;

import com.railcab.reports.notification.model.Notification;
import com.railcab.reports.notification.repository.NotificationRepository;
import com.railcab.reports.notification.service.NotificationService;
import com.railcab.reports.notification.websocket.WebSocketAuthInterceptor;
import com.railcab.reports.security.ReportsPrincipal;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.web.RequestMapperUtil;
import com.railcab.reports.util.security.SecurityContextUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reports/notifications")
@Slf4j
public class NotificationController {

    private final NotificationRepository notificationRepository;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;

    public NotificationController(NotificationRepository notificationRepository,
                                  NotificationService notificationService,
                                  SimpMessagingTemplate messagingTemplate) {
        this.notificationRepository = notificationRepository;
        this.notificationService = notificationService;
        this.messagingTemplate = messagingTemplate;
    }

    @GetMapping
    public ResponseEntity<CommonResponseObject> getUserNotifications() {
        String username = SecurityContextUtil.currentUserIdOrThrow();
        log.info("UserId.......{}", username);
        List<Notification> notifications = notificationRepository.findUnreadByUserId(username);
        return ApiResponseHelper.ok(notifications);
    }


    @PostMapping("/mark-read")
    public ResponseEntity<CommonResponseObject> markAsRead(@RequestBody CommonRequestObject requestObject) {
        Notification config = RequestMapperUtil.map(requestObject, Notification.class);
        log.info("config.........{}", config);
        if (config.getId() == null) {
            return ApiResponseHelper.badRequest("Notification ID is missing");
        }
        Notification notification = notificationRepository.findById(config.getId()).orElse(null);
        if (notification == null || !SecurityContextUtil.currentUserIdOrThrow().equals(notification.getUserId())) {
            return ApiResponseHelper.badRequest("Notification not found");
        }
        notification.setRead(true);
        notificationRepository.update(notification);
        return ApiResponseHelper.ok("Notification marked as read");
    }

    @MessageMapping("/send")
    public void sendNotification(Notification notification, Principal principal) {
        broadcastToOwnOrganization(notification, principal);
    }

    @MessageMapping("/sendGlobal") // /app/sendGlobal
    public void sendGlobalNotification(Notification notification, Principal principal) {
        broadcastToOwnOrganization(notification, principal);
    }

    private void broadcastToOwnOrganization(Notification notification, Principal principal) {
        ReportsPrincipal user = WebSocketAuthInterceptor.principalOf(principal);
        if (user != null && user.hasTenant()) {
            notificationService.sendGlobalNotification(notification, user.tenantId());
        }
    }

    @GetMapping("/notify")
    public String notifyUser() {
        String userId = SecurityContextUtil.currentUserIdOrThrow();
        Map<String, String> payload = Map.of("message", "Hello!", "timestamp", Instant.now().toString());
        messagingTemplate.convertAndSendToUser(userId, "/queue/notifications", payload);
        return "Notification sent";
    }
}
