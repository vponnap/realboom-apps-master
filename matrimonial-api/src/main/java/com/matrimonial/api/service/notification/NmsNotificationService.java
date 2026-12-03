package com.matrimonial.api.service.notification;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.DomainEnums.NotificationChannel;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.NotificationPreferenceRepository;
import com.matrimonial.api.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Delivers member and staff notifications through Rider_NMS, to the user's id: NMS keeps the in-app inbox, looks up the
 * device tokens clients registered with it, and applies its own channel configuration. The title and message are already
 * written in the recipient's language by the caller, so NMS's {@code MATRIMONY_NOTIFICATION} templates only frame them.
 * NMS has no per-message push data, so a tapped push does not carry profile / conversation ids.
 *
 * <p>A member can choose, per kind of event, to be told by push, email, SMS or not at all (see
 * {@code NotificationPreferenceService}). Email and SMS go to the member's own address; SMS only to a verified number, and when
 * the chosen channel has no usable address the member still gets the push rather than nothing.
 */
@Service
public class NmsNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NmsNotificationService.class);

    private final NmsClient nms;
    private final NotificationPreferenceRepository preferences;
    private final UserRepository users;

    public NmsNotificationService(NmsClient nms, NotificationPreferenceRepository preferences, UserRepository users) {
        this.nms = nms;
        this.preferences = preferences;
        this.users = users;
    }

    @Override
    public void sendPush(String userId, DomainEnums.NotificationType type, String title, String body, Map<String, String> data) {
        try {
            NotificationChannel chosen = NotificationRouting.channelFor(preferences.findByUserId(userId).orElse(null), type);
            if (chosen == NotificationChannel.NONE) {
                return;
            }
            Map<String, String> variables = Map.of("title", title == null ? "" : title, "message", body == null ? "" : body);
            nms.send(build(userId, chosen, variables));
        } catch (RuntimeException e) {
            log.warn("Unexpected failure sending notification to user {}: {}", userId, e.getMessage());
        }
    }

    private NmsClient.Message build(String userId, NotificationChannel chosen, Map<String, String> variables) {
        if (chosen == NotificationChannel.EMAIL) {
            String email = users.findById(userId).map(User::getEmail).filter(address -> address != null && !address.isBlank()).orElse(null);
            if (email != null) {
                return new NmsClient.Message(NotificationConstants.EVENT_NOTIFICATION, variables, List.of(userId), List.of(NotificationConstants.CHANNEL_IN_APP, NotificationConstants.CHANNEL_EMAIL), userId, email, null);
            }
        } else if (chosen == NotificationChannel.SMS) {
            String phone = users.findById(userId).filter(User::isPhoneVerified).map(User::getPhoneNumber)
                    .filter(number -> number != null && !number.isBlank()).orElse(null);
            if (phone != null) {
                return new NmsClient.Message(NotificationConstants.EVENT_NOTIFICATION, variables, List.of(userId), List.of(NotificationConstants.CHANNEL_IN_APP, NotificationConstants.CHANNEL_SMS), userId, null, phone);
            }
        }
        return new NmsClient.Message(NotificationConstants.EVENT_NOTIFICATION, variables, List.of(userId), NotificationConstants.DEFAULT_CHANNELS, userId);
    }
}
