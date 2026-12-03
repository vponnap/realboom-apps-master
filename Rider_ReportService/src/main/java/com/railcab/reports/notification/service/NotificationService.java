package com.railcab.reports.notification.service;

import com.railcab.reports.notification.model.Notification;
import com.railcab.reports.notification.repository.NotificationRepository;
import com.railcab.reports.notification.websocket.WebSocketAuthInterceptor;
import com.railcab.reports.util.security.SecurityContextUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {
	private final NotificationRepository notificationRepository;
	private final SimpMessagingTemplate messagingTemplate;

	public void sendNotification(String title, String message, String module, String type) {
		String userId = SecurityContextUtil.currentUserIdOrNull();
		if (userId == null || userId.isBlank()) {
			log.warn("Notification skipped: authenticated user is unavailable");
			return;
		}
		Notification notification = Notification.builder().userId(userId).title(title).message(message).module(module)
				.type(type).read(false).createdAt(Instant.now()).build();
		log.info("Notification Recieved!....{}", notification);
		log.info("Sending notification to user: {}", userId);
		notificationRepository.create(notification);
		messagingTemplate.convertAndSendToUser(userId, "/queue/notifications", notification);
	}
//        notificationService.sendNotification(
//                "Report Generated",
//                "Sales Report is ready",
//                "REPORTS",
//                "SUCCESS"
//                );

//    public NotificationService(SimpMessagingTemplate messagingTemplate) {
//        this.messagingTemplate = messagingTemplate;
//    }

	/** Broadcasts to the users of one organization only (topic {@code /topic/notifications/<tenantId>}). */
	public void sendGlobalNotification(Notification notification, String tenantId) {
		if (tenantId == null || tenantId.isBlank()) {
			log.warn("Global notification skipped: organization is unavailable");
			return;
		}
		messagingTemplate.convertAndSend(WebSocketAuthInterceptor.TENANT_TOPIC_PREFIX + tenantId, notification);
	}

	// Send notification to a specific user (if you want user-specific
	// notifications)
	public void sendUserNotification(Notification notification) {
		String userId = SecurityContextUtil.currentUserIdOrNull();
		if (userId == null || userId.isBlank()) {
			log.warn("User notification skipped: authenticated user is unavailable");
			return;
		}
		messagingTemplate.convertAndSendToUser(userId, "/queue/notifications", notification);
	}

	public void sendSystemNotification(String userId, String title, String message, String module, String type) {

		if (userId == null) {
			log.warn("Notification skipped: userId is null");
			return;
		}

		Notification notification = Notification.builder().userId(userId).title(title).message(message).module(module)
				.type(type).read(false).createdAt(Instant.now()).build();

// Save in Mongo
		notificationRepository.create(notification);

// Push via WebSocket
		messagingTemplate.convertAndSendToUser(userId, "/queue/notifications", notification);

		log.info("Notification sent to user: {}", userId);
	}

}
